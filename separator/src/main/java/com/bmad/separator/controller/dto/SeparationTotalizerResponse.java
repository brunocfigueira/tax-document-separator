package com.bmad.separator.controller.dto;

import java.time.Instant;

/**
 * Response de totalizador (contagem por tipo de documento).
 */
public record SeparationTotalizerResponse(
        /** Prefixo do lote. */
        String prefix,
        /** Tipo de documento. */
        String xmlType,
        /** Quantidade de arquivos deste tipo. */
        long total,
        /** Timestamp de criação. */
        Instant createdAt,
        /** Timestamp da última atualização. */
        Instant updatedAt
) {
}

