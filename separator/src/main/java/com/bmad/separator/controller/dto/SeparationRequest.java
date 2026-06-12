package com.bmad.separator.controller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Request para iniciar processo de separação.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SeparationRequest {

    /** Prefixo único do lote. */
    @NotBlank(message = "prefix e obrigatorio")
    private String prefix;
}

