package com.bmad.separator.controller.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Request para atualizar threshold de confiança.
 */
@Getter
@Setter
@NoArgsConstructor
public class NfseInferenceConfigUpdateRequest {

    /** Novo threshold (0–1). */
    @NotNull
    @DecimalMin(value = "0.0")
    @DecimalMax(value = "1.0")
    private Double confidenceThreshold;
}
