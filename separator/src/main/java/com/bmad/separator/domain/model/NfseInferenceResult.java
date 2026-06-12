package com.bmad.separator.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Resultado da inferência de tipo NFS-e para um arquivo UNKNOWN (fase 2).
 *
 * Cada registro documenta: qual arquivo foi processado, qual layout foi escolhido, qual o score alcançado,
 * e qual tipo final foi atribuído (ou permaneceu UNKNOWN se nenhum layout passou no threshold).
 */
@Entity
@Table(name = "nfse_inference_result", indexes = {
        @Index(name = "idx_nfse_inference_result_prefix", columnList = "prefix"),
        @Index(name = "idx_nfse_inference_result_final_type", columnList = "final_type")
})
@Getter
@Setter
@NoArgsConstructor
public class NfseInferenceResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Prefixo do lote. */
    @Column(nullable = false, length = 100)
    private String prefix;

    /** Caminho S3 do arquivo processado (ex: "PREFIX/files/unknown/file.xml"). */
    @Column(name = "file_key", nullable = false, columnDefinition = "TEXT")
    private String fileKey;

    /** Tipo original classificado na fase 1 (tipicamente "unknown"). */
    @Column(name = "original_type", nullable = false, length = 20)
    private String originalType;

    /** Tipo final após inferência; null se nenhum layout passou no threshold. */
    @Column(name = "final_type", length = 20)
    private String finalType;

    /** Score de similaridade com o layout escolhido (0–1); null se nenhum match. */
    @Column(name = "confidence_score")
    private Double confidenceScore;

    /** Referência ao layout NFS-e que melhor descreveu este arquivo. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "matched_layout_id")
    private NfseLayoutDefinition matchedLayout;

    /** Instante do processamento da inferência. */
    @Column(name = "processed_at")
    private Instant processedAt;

    /** Instante de criação. */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
