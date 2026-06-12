package com.bmad.separator.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Configuração global da fase 2 (inferência de tipo NFS-e).
 *
 * Singleton: um único registro controla o comportamento da inferência para toda a aplicação.
 */
@Entity
@Table(name = "nfse_inference_config")
@Getter
@Setter
@NoArgsConstructor
public class NfseInferenceConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Pontuação mínima aceitável (0–1) para que um layout seja considerado "match" para um XML UNKNOWN. */
    @Column(name = "confidence_threshold", nullable = false)
    private double confidenceThreshold;

    /** Se false, scheduler de inferência não processa XMLs UNKNOWN. */
    @Column(nullable = false)
    private boolean enabled = true;

    /** Instante da última atualização de configuração. */
    @Column(name = "updated_at")
    private Instant updatedAt;
}
