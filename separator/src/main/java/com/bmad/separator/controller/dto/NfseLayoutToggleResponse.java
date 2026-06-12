package com.bmad.separator.controller.dto;

/**
 * Response de alteração de ativação de layout.
 */
public record NfseLayoutToggleResponse(
        /** ID do layout. */
        Long id,
        /** Nome do layout. */
        String name,
        /** Novo estado (ativado ou desativado). */
        boolean enabled
) {
}
