package com.bmad.separator.domain.repository;

import com.bmad.separator.domain.model.NfseInferenceConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Repositório de configuração global da fase 2 (inferência de NFS-e).
 *
 * Singleton: busca a única configuração ativa (enabled=true) para threshold de confiança e flags.
 */
public interface NfseInferenceConfigRepository extends JpaRepository<NfseInferenceConfig, Long> {
    /**
     * Retorna a configuração global ativa.
     *
     * @return configuração opcional (empty se nenhuma está habilitada)
     */
    Optional<NfseInferenceConfig> findFirstByEnabledTrue();
}
