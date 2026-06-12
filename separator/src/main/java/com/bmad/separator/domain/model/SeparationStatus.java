package com.bmad.separator.domain.model;

import com.bmad.separator.domain.enums.ProcessingStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Registro de status do processo de separação de documentos por prefixo.
 *
 * Representa a linha do tempo completa: criação → fase 1 (Running) → fase 2 (Analysis) → conclusão (Done) ou erro (Error).
 * Campos de tempo permitem cálculo de duração total e análise de desempenho.
 */
@Entity
@Table(name = "separation_status", indexes = {
        @Index(name = "idx_separation_status_prefix", columnList = "prefix", unique = true)
})
@Getter
@Setter
@NoArgsConstructor
public class SeparationStatus {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Prefixo único (identificador do cliente/lote de documentos). */
    @Column(nullable = false, length = 100)
    private String prefix;
    /** Estado atual: R (rodando fase 1), A (rodando fase 2), D (sucesso), E (erro). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 1)
    private ProcessingStatus status;
    /** Mensagem descritiva do status atual ou detalhes de erro. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;
    /** Quantidade total de arquivos processados na fase 1. */
    @Column(name = "total_files", nullable = false)
    private long totalFiles;
    /** Tempo decorrido em milissegundos (duração fase 1 + fase 2 se concluída). */
    @Column(name = "time_spent", nullable = false)
    private long timeSpent;
    /** Instante de criação do registro (início da fase 1). */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    /** Instante da última atualização. */
    @Column(name = "updated_at")
    private Instant updatedAt;
    /** Instante de início da fase 2 (inferência NFS-e); usado para calcular duração real da fase 2. */
    @Column(name = "inference_started_at")
    private Instant inferenceStartedAt;

}


