package com.bmad.separator.domain.processing;

/**
 * Configuração de pool de workers com ajuste adaptativo de latência.
 *
 * Define limites e comportamento de auto-scaling: minWorkers ≤ maxWorkers, filesPerWorker fixo,
 * e intervalo de verificação com latência-alvo para manter throughput estável.
 *
 * @param minWorkers quantidade mínima de workers simultâneos
 * @param maxWorkers quantidade máxima de workers simultâneos
 * @param filesPerWorker arquivos atribuídos por worker antes de nova avaliação
 * @param adjustIntervalMs intervalo em ms entre verificações de ajuste de pool
 * @param latencyTargetMs latência máxima desejada em ms por arquivo
 */
public record AdaptivePoolConfig(
        int minWorkers,
        int maxWorkers,
        int filesPerWorker,
        long adjustIntervalMs,
        long latencyTargetMs
) {
    /**
     * Factory method que cria instância com validação e normalização de limites.
     *
     * @return nova instância com valores garantidos: min≥1, max≥min, etc.
     */
    public static AdaptivePoolConfig of(
            int minWorkers,
            int maxWorkers,
            int filesPerWorker,
            long adjustIntervalMs,
            long latencyTargetMs
    ) {
        int boundedMinWorkers = Math.max(1, minWorkers);
        int boundedMaxWorkers = Math.max(boundedMinWorkers, maxWorkers);
        return new AdaptivePoolConfig(
                boundedMinWorkers,
                boundedMaxWorkers,
                Math.max(1, filesPerWorker),
                Math.max(1_000L, adjustIntervalMs),
                Math.max(1L, latencyTargetMs)
        );
    }

    /**
     * Retorna nova configuração aplicando limites específicos de volume tier.
     *
     * @param tierMaxWorkers máximo de workers para este tier
     * @param tierFilesPerWorker arquivos por worker para este tier
     * @return configuração ajustada sem violar minWorkers
     */
    public AdaptivePoolConfig withTierLimits(int tierMaxWorkers, int tierFilesPerWorker) {
        int boundedTierMaxWorkers = Math.max(minWorkers, tierMaxWorkers);
        return new AdaptivePoolConfig(
                minWorkers,
                Math.min(maxWorkers, boundedTierMaxWorkers),
                Math.max(1, tierFilesPerWorker),
                adjustIntervalMs,
                latencyTargetMs
        );
    }
}
