package com.bmad.separator.controller.dto;

import com.bmad.separator.domain.enums.ProcessingStatus;

import java.time.Instant;

/**
 * Response de status de separação (sem ID).
 */
public record SeparationStatusResponse(
        /** Prefixo do lote. */
        String prefix,
        /** Estado atual (R/A/D/E). */
        ProcessingStatus status,
        /** Mensagem descritiva. */
        String message,
        /** Quantidade de arquivos processados. */
        long totalFiles,
        /** Tempo decorrido em ms. */
        long timeSpent,
        /** Timestamp de criação. */
        Instant createdAt,
        /** Timestamp da última atualização. */
        Instant updatedAt,
        /** Timestamp de início da fase 2 (ou null). */
        Instant inferenceStartedAt
) {
}

