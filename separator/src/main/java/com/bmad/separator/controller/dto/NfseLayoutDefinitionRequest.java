package com.bmad.separator.controller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Request para criar/atualizar layout NFS-e.
 */
@Getter
@Setter
@NoArgsConstructor
public class NfseLayoutDefinitionRequest {

    /** Nome do layout. */
    @NotBlank
    private String name;

    /** Padrões de namespace. */
    private List<String> namespacePatterns = List.of();
    /** Tags raiz. */
    private List<String> rootTags = List.of();
    /** Tags de alta especificidade. */
    private List<String> highSpecificityTags = List.of();
    /** Tags de média especificidade. */
    private List<String> mediumSpecificityTags = List.of();
    /** Tags contextuais. */
    private List<String> contextualTags = List.of();
    /** Threshold específico do layout (ou null para usar global). */
    private Double layoutThreshold;
}
