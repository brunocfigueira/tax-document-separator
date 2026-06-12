package com.bmad.separator.domain.processing;

/**
 * Classificação de volume de arquivos para ajuste dinâmico de pool de workers.
 *
 * Baseado em limites configuráveis de quantidade total de arquivos a processar.
 */
public enum VolumeTier {
    /** Volume baixo (até lowThreshold) — menos workers, mais arquivos por worker. */
    LOW,
    /** Volume médio (entre lowThreshold e mediumThreshold) — workers moderados. */
    MEDIUM,
    /** Volume alto (acima de mediumThreshold) — máximo de workers, menos arquivos por worker. */
    HIGH
}
