package com.bmad.separator.domain.service;

import com.bmad.separator.controller.dto.SeparationStatusResponse;
import com.bmad.separator.domain.enums.ProcessingStatus;
import com.bmad.separator.domain.model.NfseInferenceResult;
import com.bmad.separator.domain.model.SeparationStatus;
import com.bmad.separator.domain.repository.NfseInferenceResultRepository;
import com.bmad.separator.domain.repository.SeparationStatusRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Gerenciador de estados de separação (transitions R → A/D/E).
 *
 * Responsável por: criar registro ao iniciar, transicionar entre fases,
 * seedar candidatos de inferência (fase 2), registrar conclusão/erro.
 */
@Service
@RequiredArgsConstructor
public class StatusService {

    public static final String MSG_RUNNING_GLOBAL = "Um processo de separação já foi iniciado, aguarde a finalização";
    private static final String MSG_RUNNING = "Processo de separação em andamento";
    private static final String MSG_DONE = "Processo de separação finalizado";
    private static final String MSG_ANALYSIS = "Analise NFS-e em andamento";

    private final SeparationStatusRepository repository;
    private final NfseInferenceResultRepository inferenceResultRepository;

    /**
     * Valida se há processo em andamento; throw se sim.
     *
     * @param prefix identificador do lote
     * @throws IllegalStateException se status == R
     */
    public void validatePrefix(String prefix) {
        if (hasRunningProcess(prefix)) {
            throw new IllegalStateException(MSG_RUNNING_GLOBAL);
        }
    }

    /**
     * Verifica se existe processo em andamento (status R).
     *
     * @param prefix identificador do lote
     * @return true se status == R
     */
    public boolean hasRunningProcess(String prefix) {
        return repository.existsByPrefixAndStatus(prefix, ProcessingStatus.R);
    }

    /**
     * Cria registro inicial de status (R = running fase 1).
     *
     * Limpa dados prévios (resultados de inferência, status anterior) antes de criar novo.
     * Timestamp createdAt marca início da fase 1.
     *
     * @param prefix identificador do lote
     */
    @Transactional
    public void createRunning(String prefix) {
        inferenceResultRepository.deleteByPrefix(prefix);
        repository.deleteByPrefix(prefix);
        SeparationStatus status = new SeparationStatus();
        status.setCreatedAt(Instant.now());
        status.setUpdatedAt(null);
        status.setPrefix(prefix);
        status.setStatus(ProcessingStatus.R);
        status.setMessage(MSG_RUNNING);
        status.setTotalFiles(0);
        status.setTimeSpent(0);
        repository.saveAndFlush(status);
    }

    /**
     * Marca processo como concluído (status D).
     *
     * @param prefix identificador do lote
     * @param totalFiles quantidade final de arquivos processados
     * @param timeSpent duração total em ms (fase 1 apenas)
     */
    @Transactional
    public void markDone(String prefix, long totalFiles, long timeSpent) {
        SeparationStatus status = repository.findFirstByPrefix(prefix)
                .orElseThrow(() -> new IllegalStateException("Status principal não encontrado para prefix"));
        status.setStatus(ProcessingStatus.D);
        status.setMessage(MSG_DONE);
        status.setTotalFiles(totalFiles);
        status.setTimeSpent(timeSpent);
        status.setUpdatedAt(Instant.now());
        repository.saveAndFlush(status);
    }

    /**
     * Marca processo como erro (status E).
     *
     * @param prefix identificador do lote
     * @param errors mensagem de erro(s) detalhada
     * @param totalFiles quantidade de arquivos antes do erro
     * @param timeSpent tempo decorrido até o erro
     */
    @Transactional
    public void markError(String prefix, String errors, long totalFiles, long timeSpent) {
        SeparationStatus status = repository.findFirstByPrefix(prefix)
                .orElseThrow(() -> new IllegalStateException("Status principal não encontrado para prefix"));
        status.setStatus(ProcessingStatus.E);
        status.setMessage("Ocorreu o(s) seguinte(s) erro(s):\n\r " + errors);
        status.setTotalFiles(totalFiles);
        status.setTimeSpent(timeSpent);
        status.setUpdatedAt(Instant.now());
        repository.saveAndFlush(status);
    }

    /**
     * Retorna estado atual de um prefixo (R/A/D/E ou null).
     *
     * @param prefix identificador do lote
     * @return ProcessingStatus ou null se não existe
     */
    public ProcessingStatus getMainStatus(String prefix) {
        return repository.findFirstByPrefix(prefix)
                .map(SeparationStatus::getStatus)
                .orElse(null);
    }

    /**
     * Retorna DTO de status completo para API (sem id).
     *
     * @param prefix identificador do lote
     * @return SeparationStatusResponse ou null
     */
    public SeparationStatusResponse getByPrefix(String prefix) {
        return repository.findFirstByPrefix(prefix)
                .map(status -> new SeparationStatusResponse(
                        status.getPrefix(),
                        status.getStatus(),
                        status.getMessage(),
                        status.getTotalFiles(),
                        status.getTimeSpent(),
                        status.getCreatedAt(),
                        status.getUpdatedAt(),
                        status.getInferenceStartedAt()
                ))
                .orElse(null);
    }

    /**
     * Marca como erro quando nenhum arquivo foi encontrado na pasta S3.
     *
     * @param prefix identificador do lote
     * @param timeSpent tempo decorrido até descoberta vazia
     */
    @Transactional
    public void markNoFilesFound(String prefix, long timeSpent) {
        SeparationStatus status = repository.findFirstByPrefix(prefix)
                .orElseThrow(() -> new IllegalStateException("Status principal não encontrado para prefix"));
        status.setStatus(ProcessingStatus.E);
        status.setMessage("Não foi possivel encontrar arquivos na pasta " + prefix + "/files");
        status.setTotalFiles(0);
        status.setTimeSpent(timeSpent);
        status.setUpdatedAt(Instant.now());
        repository.saveAndFlush(status);
    }

    /**
     * Deleta registro de status para um prefixo (parte de limpeza).
     *
     * @param prefix identificador do lote
     */
    @Transactional
    public void deleteByPrefix(String prefix) {
        repository.deleteByPrefix(prefix);
    }

    /**
     * Transiciona para fase 2 (status A = analysis/inferência).
     *
     * Registra instantão de inicio da fase 2 (inferenceStartedAt) para cálculo de duração.
     * Seed candidates: cria NfseInferenceResult para cada arquivo UNKNOWN.
     *
     * @param prefix identificador do lote
     * @param fileKeys caminhos S3 dos arquivos UNKNOWN a processar
     * @param totalFiles quantidade de arquivos na fase 1
     * @param timeSpent duração da fase 1 em ms
     */
    @Transactional
    public void setAnalysis(String prefix, List<String> fileKeys, long totalFiles, long timeSpent) {
        if (fileKeys.isEmpty()) {
            return;
        }
        SeparationStatus status = repository.findFirstByPrefix(prefix)
                .orElseThrow(() -> new IllegalStateException("Status não encontrado para prefix: " + prefix));
        Instant now = Instant.now();
        status.setStatus(ProcessingStatus.A);
        status.setMessage(MSG_ANALYSIS);
        status.setTotalFiles(totalFiles);
        status.setTimeSpent(timeSpent);
        status.setUpdatedAt(now);
        status.setInferenceStartedAt(now);
        repository.saveAndFlush(status);
        seedCandidates(prefix, fileKeys);
    }

    /**
     * Cria registro NfseInferenceResult para cada arquivo UNKNOWN (candidato à inferência).
     *
     * @param prefix identificador do lote
     * @param fileKeys caminhos S3 dos UNKNOWNs
     */
    @Transactional
    public void seedCandidates(String prefix, List<String> fileKeys) {
        List<NfseInferenceResult> candidates = fileKeys.stream()
                .map(key -> {
                    NfseInferenceResult r = new NfseInferenceResult();
                    r.setPrefix(prefix);
                    r.setFileKey(key);
                    r.setOriginalType("UNKNOWN");
                    r.setCreatedAt(Instant.now());
                    return r;
                })
                .toList();
        inferenceResultRepository.saveAll(candidates);
    }

    /**
     * Atualiza updatedAt para prefixo em análise (heartbeat do scheduler).
     *
     * @param prefix identificador do lote
     */
    @Transactional
    public void touchAnalysis(String prefix) {
        repository.findFirstByPrefix(prefix)
                .filter(s -> s.getStatus() == ProcessingStatus.A)
                .ifPresent(s -> {
                    s.setUpdatedAt(Instant.now());
                    repository.save(s);
                });
    }

    /**
     * Lista todos os prefixos em fase 2 (status A).
     *
     * @return lista de SeparationStatus em análise
     */
    public List<SeparationStatus> findPrefixesInAnalysis() {
        return repository.findByStatus(ProcessingStatus.A);
    }
}


