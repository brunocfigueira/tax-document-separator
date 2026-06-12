package com.bmad.separator.domain.service;

import com.bmad.separator.domain.model.NfseInferenceResult;
import com.bmad.separator.domain.model.NfseLayoutDefinition;
import com.bmad.separator.domain.model.SeparationStatus;
import com.bmad.separator.domain.processing.LayoutScoreResult;
import com.bmad.separator.domain.processing.TagScorerEngine;
import com.bmad.separator.domain.repository.NfseInferenceConfigRepository;
import com.bmad.separator.domain.repository.NfseInferenceResultRepository;
import com.bmad.separator.infrastructure.config.NfseInferenceProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;

/**
 * Scheduler de inferência NFS-e (fase 2).
 *
 * Ciclo: busca prefixos em análise → para cada um, processa XLOs UNKNOWNs com scoring de layout →
 * reclassifica como NFSE se score >= threshold, senão mantém UNKNOWN.
 * Executa concorrentemente com pool adaptativo e timeout de stuck detection.
 */
@Service
public class NfseInferenceService {

    private static final Logger log = LoggerFactory.getLogger(NfseInferenceService.class);
    private static final String LOG_PREFIX = "[NFSE-INFERENCE]";
    private static final String NFSE_TARGET_FOLDER = "/files/xml/nfse/";

    private final NfseInferenceResultRepository resultRepository;
    private final NfseInferenceConfigRepository configRepository;
    private final NfseInferenceCatalogService catalogService;
    private final TagScorerEngine scorerEngine;
    private final S3Service s3Service;
    private final StatusService statusService;
    private final TotalizerService totalizerService;
    private final NfseInferenceProperties properties;
    private final ExecutorService virtualThreadExecutor;
    private final Semaphore semaphore;

    @Autowired
    public NfseInferenceService(
            NfseInferenceResultRepository resultRepository,
            NfseInferenceConfigRepository configRepository,
            NfseInferenceCatalogService catalogService,
            TagScorerEngine scorerEngine,
            S3Service s3Service,
            StatusService statusService,
            TotalizerService totalizerService,
            NfseInferenceProperties properties,
            ExecutorService virtualThreadExecutor,
            @Value("${app.inference.max-concurrency:32}") int maxConcurrency
    ) {
        this.resultRepository = resultRepository;
        this.configRepository = configRepository;
        this.catalogService = catalogService;
        this.scorerEngine = scorerEngine;
        this.s3Service = s3Service;
        this.statusService = statusService;
        this.totalizerService = totalizerService;
        this.properties = properties;
        this.virtualThreadExecutor = virtualThreadExecutor;
        this.semaphore = new Semaphore(maxConcurrency);
    }

    /**
     * Scheduler de ciclo de inferência (executado em intervalos fixos).
     *
     * Fluxo: busca prefixos em status A → carrega config + layouts → processa cada prefixo paginado.
     * Sem-op se nenhum prefixo em análise ou config desabilitada.
     */
    @Scheduled(fixedDelayString = "${app.inference.scheduler-delay-ms}")
    public void processInferenceCycle() {
        log.info("{} Inicio do processo de inferancia NFSe", LOG_PREFIX);

        List<SeparationStatus> analysisPrefixes = statusService.findPrefixesInAnalysis();
        if (analysisPrefixes.isEmpty()) {
            return;
        }

        var configOpt = configRepository.findFirstByEnabledTrue();
        if (configOpt.isEmpty()) {
            log.warn("{} Configuração desabilitada ou não encontrada", LOG_PREFIX);
            return;
        }
        double threshold = configOpt.get().getConfidenceThreshold();
        List<NfseLayoutDefinition> layouts = catalogService.findEnabledLayouts();

        for (SeparationStatus sep : analysisPrefixes) {
            processPrefix(sep, threshold, layouts);
        }

        log.info("{} Fim do processo de inferancia NFSe", LOG_PREFIX);
    }

    /**
     * Processa prefixo em análise: detecta timeout, pagina candidatos, processa lote.
     *
     * Ao terminar últimos candidatos (página vazia), marca como D (done) com duração total.
     *
     * @param sep status de separação em análise
     * @param threshold score mínimo para considerar NFSE
     * @param layouts lista de layouts para scoring
     */
    private void processPrefix(SeparationStatus sep, double threshold, List<NfseLayoutDefinition> layouts) {
        String prefix = sep.getPrefix();

        if (isStuck(sep)) {
            log.warn("{} prefix={} timeout após {} min", LOG_PREFIX, prefix, properties.getStuckTimeoutMinutes());
            statusService.markError(prefix, LOG_PREFIX + " timeout", sep.getTotalFiles(), sep.getTimeSpent());
            return;
        }

        Page<NfseInferenceResult> page = resultRepository.findByPrefixAndFinalTypeIsNull(
                prefix, PageRequest.of(0, properties.getPageSize()));

        if (page.isEmpty()) {
            Instant inferenceStartedAt = sep.getInferenceStartedAt() != null ? sep.getInferenceStartedAt() : sep.getCreatedAt();
            long inferenceElapsedMs = Duration.between(inferenceStartedAt, Instant.now()).toMillis();
            long nfseCount = resultRepository.countByPrefixAndFinalType(prefix, "nfse");
            if (nfseCount > 0) {
                totalizerService.adjustForInference(prefix, nfseCount);
            }
            log.info("{} prefix={} inferência concluída nfseInferidos={}", LOG_PREFIX, prefix, nfseCount);
            statusService.markDone(prefix, sep.getTotalFiles(), sep.getTimeSpent() + inferenceElapsedMs);
            return;
        }

        processBatchConcurrent(prefix, page.getContent(), threshold, layouts);
        statusService.touchAnalysis(prefix);
        log.debug("{} prefix={} batch={} processado", LOG_PREFIX, prefix, page.getNumberOfElements());
    }

    /**
     * Processa lote de candidatos concorrentemente com semáforo.
     *
     * Submete cada candidato para processamento em virtual thread; aguarda todos completarem.
     *
     * @param prefix identificador do lote
     * @param candidates lista de XMLs desconhecidos a processar
     * @param threshold score mínimo para reclassificação
     * @param layouts catálogo de layouts para scoring
     */
    private void processBatchConcurrent(String prefix, List<NfseInferenceResult> candidates,
                                        double threshold, List<NfseLayoutDefinition> layouts) {
        CompletionService<Void> cs = new ExecutorCompletionService<>(virtualThreadExecutor);
        int submitted = 0;
        for (NfseInferenceResult candidate : candidates) {
            cs.submit(() -> {
                boolean acquired = false;
                try {
                    semaphore.acquire();
                    acquired = true;
                    processCandidate(candidate, threshold, layouts);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    if (acquired) semaphore.release();
                }
                return null;
            });
            submitted++;
        }
        for (int i = 0; i < submitted; i++) {
            try {
                cs.take().get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("{} prefix={} erro inesperado no batch: {}", LOG_PREFIX, prefix, e.getMessage());
            }
        }
    }

    /**
     * Processa um arquivo candidato: scoring → reclassificação se score >= threshold.
     *
     * Filtra por extensão: não-XML → marca unknown.
     * XML: score contra layouts → se ≥ threshold, move para /nfse/ e marca final_type=nfse.
     * Erros: marca como unknown com score 0.
     *
     * @param candidate resultado de inferência (candidato UNKNOWN)
     * @param threshold score mínimo para aceitar NFSE
     * @param layouts catálogo de padrões NFS-e
     */
    private void processCandidate(NfseInferenceResult candidate, double threshold, List<NfseLayoutDefinition> layouts) {
        log.info("{} processando arquivo candidato", LOG_PREFIX);
        String fileName = extractFileName(candidate.getFileKey());
        if (!fileName.toLowerCase().endsWith(".xml")) {
            log.debug("{} arquivo ignorado por extensão não-xml: {}", LOG_PREFIX, fileName);
            candidate.setFinalType("unknown");
            candidate.setConfidenceScore(0.0);
            candidate.setMatchedLayout(null);
            candidate.setProcessedAt(Instant.now());
            resultRepository.save(candidate);
            return;
        }
        try {
            byte[] xmlBytes = s3Service.readObjectBytes(candidate.getFileKey());
            List<LayoutScoreResult> scores = scorerEngine.score(xmlBytes, layouts);

            double confidence = scores.isEmpty() ? 0.0 : scores.get(0).score();

            if (confidence >= threshold) {
                String targetKey = candidate.getPrefix() + NFSE_TARGET_FOLDER + fileName;
                s3Service.upload(targetKey, xmlBytes);
                s3Service.delete(candidate.getFileKey());
                candidate.setFinalType("nfse");
                candidate.setMatchedLayout(scores.get(0).layout());
            } else {
                candidate.setFinalType("unknown");
                candidate.setMatchedLayout(null);
            }
            candidate.setConfidenceScore(confidence);
            candidate.setProcessedAt(Instant.now());
            resultRepository.save(candidate);
        } catch (Exception e) {
            log.error("{} Erro ao processar fileKey={}: {}", LOG_PREFIX, candidate.getFileKey(), e.getMessage());
            candidate.setFinalType("unknown");
            candidate.setConfidenceScore(0.0);
            candidate.setMatchedLayout(null);
            candidate.setProcessedAt(Instant.now());
            resultRepository.save(candidate);
        }
    }

    /**
     * Verifica se prefixo está travado (sem progresso há timeout minutos).
     *
     * @param sep status de separação
     * @return true se updatedAt (ou createdAt) + timeout < agora
     */
    private boolean isStuck(SeparationStatus sep) {
        Instant since = sep.getUpdatedAt() != null ? sep.getUpdatedAt() : sep.getCreatedAt();
        return Duration.between(since, Instant.now()).toMinutes() >= properties.getStuckTimeoutMinutes();
    }

    private String extractFileName(String key) {
        return key.substring(key.lastIndexOf('/') + 1);
    }
}
