package com.bmad.separator.domain.processing;

/**
 * Configuração de redimensionamento dinâmico de pool baseado no volume total de arquivos.
 *
 * Define três tiers de volume (LOW, MEDIUM, HIGH) com limites e parâmetros específicos para cada.
 * Se desabilitada, o pool usa apenas a configuração base (AdaptivePoolConfig).
 *
 * @param enabled se o redimensionamento dinâmico está ativo
 * @param lowThreshold máximo de arquivos para tier LOW
 * @param mediumThreshold máximo de arquivos para tier MEDIUM; acima disso é HIGH
 * @param lowMaxWorkers workers máximos no tier LOW
 * @param mediumMaxWorkers workers máximos no tier MEDIUM
 * @param highMaxWorkers workers máximos no tier HIGH
 * @param lowFilesPerWorker arquivos por worker no tier LOW
 * @param mediumFilesPerWorker arquivos por worker no tier MEDIUM
 * @param highFilesPerWorker arquivos por worker no tier HIGH
 */
public record DynamicVolumeConfig(
        boolean enabled,
        long lowThreshold,
        long mediumThreshold,
        int lowMaxWorkers,
        int mediumMaxWorkers,
        int highMaxWorkers,
        int lowFilesPerWorker,
        int mediumFilesPerWorker,
        int highFilesPerWorker
) {
    /**
     * Factory method que cria instância com validação e normalização de limites.
     *
     * Garante: lowThreshold ≥ 1, mediumThreshold > lowThreshold, todos os workers/files ≥ 1.
     *
     * @return nova instância com valores normalizados
     */
    public static DynamicVolumeConfig of(
            boolean enabled,
            long lowThreshold,
            long mediumThreshold,
            int lowMaxWorkers,
            int mediumMaxWorkers,
            int highMaxWorkers,
            int lowFilesPerWorker,
            int mediumFilesPerWorker,
            int highFilesPerWorker
    ) {
        long boundedLowThreshold = Math.max(1L, lowThreshold);
        long boundedMediumThreshold = Math.max(boundedLowThreshold + 1L, mediumThreshold);
        return new DynamicVolumeConfig(
                enabled,
                boundedLowThreshold,
                boundedMediumThreshold,
                Math.max(1, lowMaxWorkers),
                Math.max(1, mediumMaxWorkers),
                Math.max(1, highMaxWorkers),
                Math.max(1, lowFilesPerWorker),
                Math.max(1, mediumFilesPerWorker),
                Math.max(1, highFilesPerWorker)
        );
    }
}
