package com.bmad.separator.domain.processing;

import com.bmad.separator.domain.model.NfseLayoutDefinition;

/**
 * Resultado da avaliação de relevância de um layout NFS-e contra um XML candidato.
 *
 * @param layout definição de layout NFS-e candidato
 * @param score pontuação de relevância (0–1), maior = melhor aderência ao XML
 */
public record LayoutScoreResult(NfseLayoutDefinition layout, double score) {}
