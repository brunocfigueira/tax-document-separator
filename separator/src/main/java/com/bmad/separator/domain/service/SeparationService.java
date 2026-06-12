package com.bmad.separator.domain.service;

import com.bmad.separator.controller.dto.SeparationMessage;
import com.bmad.separator.domain.enums.DocumentType;
import com.bmad.separator.domain.enums.ProcessingStatus;
import com.bmad.separator.domain.processing.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.LongAdder;

/**
 * Serviço de separação de documentos fiscais (fase 1).
 *
 * Orquestra o fluxo: lista arquivos S3 → processa com pool adaptativo →
 * classifica (NFe, NFSE, CTE, etc.) → upload em pastas específicas →
 * registra totalizadores e status. Ajusta dinamicamente workers baseado em saúde do sistema.
 */
@Service
public class SeparationService {

    private static final Logger log = LoggerFactory.getLogger(SeparationService.class);
    private static final String SOURCE_FILES_FOLDER = "/files/";
    private static final String TARGET_XML_BASE_FOLDER = "/files/xml/";
    private static final String TARGET_TXT_BASE_FOLDER = "/files/txt/";
    private static final String TARGET_UNKNOWN_BASE_FOLDER = "/files/unknown/";

    private final S3Service s3Service;
    private final XmlClassifierService classifierService;
    private final FileContentDetectionService fileContentDetectionService;
    private final EncodingService encodingService;
    private final StatusService statusService;
    private final TotalizerService totalizerService;
    private final ExecutorService virtualThreadExecutor;
    private final Semaphore semaphore;
    private final int s3PageSize;
    private final AdaptivePoolConfig adaptivePoolConfig;
    private final DynamicVolumeConfig dynamicVolumeConfig;
    private final int metricsLogEvery;
    private final VolumeCalibrationService volumeCalibrationService;
    private final SystemHealthService systemHealthService;

    @Autowired
    public SeparationService(
            S3Service s3Service,
            XmlClassifierService classifierService,
            FileContentDetectionService fileContentDetectionService,
            EncodingService encodingService,
            StatusService statusService,
            TotalizerService totalizerService,
            ExecutorService virtualThreadExecutor,
            VolumeCalibrationService volumeCalibrationService,
            SystemHealthService systemHealthService,
            @Value("${app.processing.max-concurrency:64}") int maxConcurrency,
            @Value("${app.s3.list.page-size:1000}") int s3PageSize,
            @Value("${app.processing.min-workers:2}") int minWorkers,
            @Value("${app.processing.max-workers:${app.processing.per-prefix-concurrency:12}}") int maxWorkers,
            @Value("${app.processing.files-per-worker:2000}") int filesPerWorker,
            @Value("${app.processing.adjust-interval-ms:5000}") long adjustIntervalMs,
            @Value("${app.processing.latency-target-ms:250}") long latencyTargetMs,
            @Value("${app.processing.metrics-log-every:1000}") int metricsLogEvery,
            @Value("${app.processing.dynamic.enabled:true}") boolean dynamicEnabled,
            @Value("${app.processing.dynamic.low-threshold:10000}") long lowThreshold,
            @Value("${app.processing.dynamic.medium-threshold:50000}") long mediumThreshold,
            @Value("${app.processing.dynamic.low.max-workers:4}") int lowMaxWorkers,
            @Value("${app.processing.dynamic.medium.max-workers:8}") int mediumMaxWorkers,
            @Value("${app.processing.dynamic.high.max-workers:${app.processing.max-workers:${app.processing.per-prefix-concurrency:12}}}") int highMaxWorkers,
            @Value("${app.processing.dynamic.low.files-per-worker:3000}") int lowFilesPerWorker,
            @Value("${app.processing.dynamic.medium.files-per-worker:2000}") int mediumFilesPerWorker,
            @Value("${app.processing.dynamic.high.files-per-worker:1000}") int highFilesPerWorker
    ) {
        this.s3Service = s3Service;
        this.classifierService = classifierService;
        this.fileContentDetectionService = fileContentDetectionService;
        this.encodingService = encodingService;
        this.statusService = statusService;
        this.totalizerService = totalizerService;
        this.virtualThreadExecutor = virtualThreadExecutor;
        this.volumeCalibrationService = volumeCalibrationService;
        this.systemHealthService = systemHealthService;
        this.semaphore = new Semaphore(maxConcurrency);
        this.s3PageSize = Math.max(1, Math.min(1000, s3PageSize));
        this.adaptivePoolConfig = AdaptivePoolConfig.of(
                minWorkers,
                Math.min(maxConcurrency, maxWorkers),
                filesPerWorker,
                adjustIntervalMs,
                latencyTargetMs
        );
        this.dynamicVolumeConfig = DynamicVolumeConfig.of(
                dynamicEnabled,
                lowThreshold,
                mediumThreshold,
                lowMaxWorkers,
                mediumMaxWorkers,
                highMaxWorkers,
                lowFilesPerWorker,
                mediumFilesPerWorker,
                highFilesPerWorker
        );
        this.metricsLogEvery = Math.max(100, metricsLogEvery);
    }

    /**
     * Processa todos os documentos de um prefixo (fase 1: separação e classificação).
     *
     * Fluxo: validar prefixo → marcar como R (running) → paginar listagem S3 →
     * processar arquivos com pool adaptativo → classificar → upload → registrar totalizadores →
     * transicionar para A (analysis) se há XMLs desconhecidos, senão D (done).
     *
     * Rejeita se status == R ou A (duplicação protegida pelo POST endpoint).
     * Erros de processamento marcam como E (error) com mensagem.
     * Métricas de desempenho loggadas ao final.
     *
     * @param message mensagem SQS com prefixo do lote
     */
    public void process(SeparationMessage message) {
        String prefix = message.getPrefix();
        ProcessingStatus status = statusService.getMainStatus(prefix);

        if (status == ProcessingStatus.R || status == ProcessingStatus.A) {
            log.info("[ABORT-PROCESSING] - {}", StatusService.MSG_RUNNING_GLOBAL);
            return;
        }

        Instant startedAt = Instant.now();
        statusService.validatePrefix(prefix);
        statusService.createRunning(prefix);

        ConcurrentLinkedQueue<String> errors = new ConcurrentLinkedQueue<>();
        ConcurrentLinkedQueue<String> unknownFileKeys = new ConcurrentLinkedQueue<>();
        Map<DocumentType, LongAdder> counters = initializeCounters();
        ProcessingMetrics metrics = new ProcessingMetrics();
        long totalFiles = 0;
        String continuationToken = null;
        boolean hasFiles = false;
        VolumeTier currentTier = VolumeTier.LOW;

        do {
            String sourceBasePath = prefix + SOURCE_FILES_FOLDER;
            S3Service.S3Page page = s3Service.listObjectsPage(sourceBasePath, continuationToken, s3PageSize);
            List<S3Object> sourceFiles = page.objects().stream()
                    .filter(object -> isEligibleSourceObject(object.key(), sourceBasePath))
                    .toList();

            if (!sourceFiles.isEmpty()) {
                hasFiles = true;
                totalFiles += sourceFiles.size();
                AdaptivePoolConfig effectiveConfig = volumeCalibrationService.resolveAdaptiveConfig(adaptivePoolConfig, dynamicVolumeConfig, totalFiles);
                VolumeTier tier = volumeCalibrationService.resolveTier(dynamicVolumeConfig, totalFiles);
                if (tier != currentTier) {
                    log.info(
                            "prefix={} recalibracao dinamica: volume={} tier={} maxWorkers={} filesPerWorker={}",
                            prefix,
                            totalFiles,
                            tier,
                            effectiveConfig.maxWorkers(),
                            effectiveConfig.filesPerWorker()
                    );
                    currentTier = tier;
                }
                processFilesAdaptive(prefix, sourceFiles, errors, counters, unknownFileKeys, metrics, effectiveConfig);
            }
            continuationToken = page.nextContinuationToken();
        } while (continuationToken != null);

        if (!hasFiles) {
            statusService.markNoFilesFound(prefix, elapsedMillis(startedAt));
            return;
        }

        try {
            totalizerService.upsertTotals(prefix, snapshotCounters(counters));
            if (errors.isEmpty()) {
                List<String> unknownKeys = List.copyOf(unknownFileKeys);
                if (unknownKeys.isEmpty()) {
                    statusService.markDone(prefix, totalFiles, elapsedMillis(startedAt));
                } else {
                    statusService.setAnalysis(prefix, unknownKeys, totalFiles, elapsedMillis(startedAt));
                }
            } else {
                statusService.markError(
                        prefix,
                        String.join("\n\r ", errors.stream().toList()),
                        totalFiles,
                        elapsedMillis(startedAt)
                );
            }
        } catch (RuntimeException e) {
            statusService.markError(
                    prefix,
                    "Falha ao persistir totalizadores/status: " + e.getMessage(),
                    totalFiles,
                    elapsedMillis(startedAt)
            );
            throw e;
        } finally {
            long totalElapsedMs = elapsedMillis(startedAt);
            long throughput = totalElapsedMs == 0 ? 0 : (metrics.processedOk() * 1000) / totalElapsedMs;
            log.info(
                    "prefix={} arquivosTotal={} processadosOk={} falhas={} throughput={} arq/s avgMs(read/encoding/classify/upload/total)={}/{}/{}/{}/{} ajustesPool={} tierFinal={}",
                    prefix,
                    totalFiles,
                    metrics.processedOk(),
                    metrics.processedFailed(),
                    throughput,
                    metrics.avgReadMs(),
                    metrics.avgEncodingMs(),
                    metrics.avgClassifyMs(),
                    metrics.avgUploadMs(),
                    metrics.avgTotalMs(),
                    metrics.adaptiveAdjustments(),
                    currentTier
            );
        }
    }

    private void processFilesAdaptive(
            String prefix,
            List<S3Object> xmlFiles,
            ConcurrentLinkedQueue<String> errors,
            Map<DocumentType, LongAdder> counters,
            ConcurrentLinkedQueue<String> unknownFileKeys,
            ProcessingMetrics metrics,
            AdaptivePoolConfig effectiveConfig
    ) {
        PoolController poolController = new PoolController(effectiveConfig, xmlFiles.size());
        CompletionService<ObjectProcessingResult> completionService = new ExecutorCompletionService<>(virtualThreadExecutor);
        int submitted = 0;
        int inFlight = 0;
        int completed = 0;

        while (completed < xmlFiles.size()) {
            while (submitted < xmlFiles.size() && inFlight < poolController.targetWorkers()) {
                S3Object object = xmlFiles.get(submitted);
                completionService.submit(new FileTask(prefix, object.key()));
                submitted++;
                inFlight++;
            }

            if (inFlight == 0) {
                break;
            }

            Future<ObjectProcessingResult> future = takeNext(completionService);
            inFlight--;
            completed++;

            ObjectProcessingResult result = getFutureResult(future);
            if (result.hasError()) {
                errors.add("Falha no arquivo " + result.key() + ": " + result.error());
                metrics.registerFailure();
            } else {
                counters.get(result.type()).increment();
                metrics.registerSuccess(result.metrics());
                if (result.type() == DocumentType.UNKNOWN) {
                    String fileName = result.key().substring(result.key().lastIndexOf('/') + 1);
                    unknownFileKeys.add(prefix + TARGET_UNKNOWN_BASE_FOLDER + fileName);
                }
            }

            int pending = xmlFiles.size() - completed;
            poolController.maybeAdjust(
                    pending,
                    metrics.avgTotalMsRaw(),
                    metrics.errorRate(),
                    systemHealthService.readSample(),
                    metrics
            );
            if (completed % metricsLogEvery == 0) {
                log.info(
                        "prefix={} progresso={} de {} pendentes={} workers={} mediaTotalMs={} erroRate={}",
                        prefix,
                        completed,
                        xmlFiles.size(),
                        pending,
                        poolController.targetWorkers(),
                        metrics.avgTotalMs(),
                        String.format("%.3f", metrics.errorRate())
                );
            }
        }
    }

    private Future<ObjectProcessingResult> takeNext(CompletionService<ObjectProcessingResult> completionService) {
        try {
            return completionService.take();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Thread interrompida ao aguardar finalização de processamento", e);
        }
    }

    private ObjectProcessingResult getFutureResult(Future<ObjectProcessingResult> future) {
        try {
            return future.get();
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao coletar resultado de processamento concorrente", e);
        }
    }

    private ObjectProcessingResult processObject(String prefix, String key) throws IOException {
        String fileName = key.substring(key.lastIndexOf('/') + 1);
        long fileStart = System.nanoTime();

        long readStart = System.nanoTime();
        byte[] bytes = s3Service.readObjectBytes(key);
        long readMs = millisSince(readStart);

        long encodingMs;
        long classifyMs;
        String encodingName;
        DocumentType type;
        byte[] outputBytes;

        FileContentDetectionService.ContentType contentType = fileContentDetectionService.detectType(bytes);
        switch (contentType) {
            case XML -> {
                long encodingStart = System.nanoTime();
                EncodingService.EncodingResult result = encodingService.detectAndConvert(bytes);
                encodingMs = millisSince(encodingStart);
                encodingName = result.encoding();

                long classifyStart = System.nanoTime();
                type = classifierService.classify(result.utf8Bytes());
                classifyMs = millisSince(classifyStart);
                outputBytes = result.utf8Bytes();
            }
            case TEXT -> {
                encodingMs = 0L;
                classifyMs = 0L;
                encodingName = "N/A";
                type = DocumentType.EFD;
                outputBytes = bytes;
            }
            default -> {
                encodingMs = 0L;
                classifyMs = 0L;
                encodingName = "N/A";
                type = DocumentType.UNKNOWN;
                outputBytes = bytes;
            }
        }

        String targetKey = buildTargetKey(prefix, type, fileName);
        long uploadStart = System.nanoTime();
        s3Service.upload(targetKey, outputBytes);
        long uploadMs = millisSince(uploadStart);
        long totalMs = millisSince(fileStart);

        log.debug("prefix={} fileName={} tipo={} encoding={} resultado=OK", prefix, fileName, type, encodingName);
        return new ObjectProcessingResult(
                key,
                type,
                null,
                new StageMetrics(readMs, encodingMs, classifyMs, uploadMs, totalMs)
        );
    }

    private Map<DocumentType, LongAdder> initializeCounters() {
        Map<DocumentType, LongAdder> counters = new EnumMap<>(DocumentType.class);
        for (DocumentType type : DocumentType.values()) {
            counters.put(type, new LongAdder());
        }
        return counters;
    }

    private Map<DocumentType, Long> snapshotCounters(Map<DocumentType, LongAdder> counters) {
        Map<DocumentType, Long> snapshot = new EnumMap<>(DocumentType.class);
        counters.forEach((type, counter) -> snapshot.put(type, counter.sum()));
        return snapshot;
    }

    private long elapsedMillis(Instant startedAt) {
        return Duration.between(startedAt, Instant.now()).toMillis();
    }

    private long millisSince(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }

    private boolean isEligibleSourceObject(String key, String sourceBasePath) {
        if (!key.startsWith(sourceBasePath) || key.endsWith("/")) {
            return false;
        }
        String relativeKey = key.substring(sourceBasePath.length());
        if (relativeKey.isBlank() || relativeKey.contains("/")) {
            return false;
        }
        return true;
    }

    private String buildTargetKey(String prefix, DocumentType type, String fileName) {
        if (type == DocumentType.EFD) {
            return prefix + TARGET_TXT_BASE_FOLDER + type.folder() + "/" + fileName;
        }
        if (type == DocumentType.UNKNOWN) {
            return prefix + TARGET_UNKNOWN_BASE_FOLDER + fileName;
        }
        return prefix + TARGET_XML_BASE_FOLDER + type.folder() + "/" + fileName;
    }

    private final class FileTask implements Callable<ObjectProcessingResult> {
        private final String prefix;
        private final String key;

        private FileTask(String prefix, String key) {
            this.prefix = prefix;
            this.key = key;
        }

        @Override
        public ObjectProcessingResult call() {
            boolean acquired = false;
            try {
                semaphore.acquire();
                acquired = true;
                return processObject(prefix, key);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return new ObjectProcessingResult(key, null, "thread interrompida", null);
            } catch (Exception e) {
                return new ObjectProcessingResult(key, null, e.getMessage(), null);
            } finally {
                if (acquired) {
                    semaphore.release();
                }
            }
        }
    }
}
