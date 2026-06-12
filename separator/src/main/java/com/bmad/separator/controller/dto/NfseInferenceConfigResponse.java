package com.bmad.separator.controller.dto;

import java.time.Instant;

/**
 * Response de configuração de inferência NFS-e.
 */
public record NfseInferenceConfigResponse(
        /** Threshold mínimo de confiança. */
        double confidenceThreshold,
        /** Se inferência está habilitada. */
        boolean enabled,
        /** Timestamp da última atualização. */
        Instant updatedAt
) {
}
