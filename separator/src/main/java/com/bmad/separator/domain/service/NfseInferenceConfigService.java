package com.bmad.separator.domain.service;

import com.bmad.separator.controller.dto.NfseInferenceConfigResponse;
import com.bmad.separator.domain.model.NfseInferenceConfig;
import com.bmad.separator.domain.repository.NfseInferenceConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Gerenciador de configuração global da fase 2 (threshold de confiança).
 *
 * Singleton: lê/atualiza única configuração ativa.
 */
@Service
@RequiredArgsConstructor
public class NfseInferenceConfigService {

    private final NfseInferenceConfigRepository repository;

    /**
     * Retorna configuração ativa de inferência.
     *
     * @return NfseInferenceConfigResponse com threshold e status
     * @throws IllegalStateException se nenhuma config habilitada
     */
    public NfseInferenceConfigResponse getConfig() {
        NfseInferenceConfig config = repository.findFirstByEnabledTrue()
                .orElseThrow(() -> new IllegalStateException("Configuração de inferência não encontrada"));
        return toResponse(config);
    }

    /**
     * Atualiza threshold de confiança mínima para classificação NFSE.
     *
     * @param confidenceThreshold novo threshold (0–1)
     * @return NfseInferenceConfigResponse atualizada
     * @throws IllegalStateException se nenhuma config habilitada
     */
    @Transactional
    public NfseInferenceConfigResponse update(double confidenceThreshold) {
        NfseInferenceConfig config = repository.findFirstByEnabledTrue()
                .orElseThrow(() -> new IllegalStateException("Configuração de inferência não encontrada"));
        config.setConfidenceThreshold(confidenceThreshold);
        config.setUpdatedAt(Instant.now());
        return toResponse(repository.saveAndFlush(config));
    }

    private NfseInferenceConfigResponse toResponse(NfseInferenceConfig c) {
        return new NfseInferenceConfigResponse(c.getConfidenceThreshold(), c.isEnabled(), c.getUpdatedAt());
    }
}
