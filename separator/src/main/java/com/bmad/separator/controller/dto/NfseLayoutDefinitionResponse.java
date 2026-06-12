package com.bmad.separator.controller.dto;

import java.time.Instant;
import java.util.List;

/**
 * Response de layout NFS-e (read-only, com ID e timestamps).
 */
public record NfseLayoutDefinitionResponse(
        /** ID único. */
        Long id,
        /** Nome do layout. */
        String name,
        /** Padrões de namespace. */
        List<String> namespacePatterns,
        /** Tags raiz. */
        List<String> rootTags,
        /** Tags de alta especificidade. */
        List<String> highSpecificityTags,
        /** Tags de média especificidade. */
        List<String> mediumSpecificityTags,
        /** Tags contextuais. */
        List<String> contextualTags,
        /** Threshold do layout ou null. */
        Double layoutThreshold,
        /** Se layout está habilitado. */
        boolean enabled,
        /** Timestamp de criação. */
        Instant createdAt,
        /** Timestamp de última atualização. */
        Instant updatedAt
) {
}
