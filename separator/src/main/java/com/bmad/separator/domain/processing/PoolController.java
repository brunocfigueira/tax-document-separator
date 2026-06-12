package com.bmad.separator.domain.processing;

/**
 * Controlador de ajuste dinâmico de pool de workers durante fase 1.
 *
 * Monitora latência, taxa de erro, backlog e saúde do sistema a cada intervalo.
 * Aumenta workers se tudo está saudável; reduz se latência, erro ou sistema degradado.
 * Implementa "hysteresis": precisa de 2 ticks antes de ajustar para evitar oscilações.
 */
public class PoolController {
    private final AdaptivePoolConfig config;
    private int targetWorkers;
    private int lastPending;
    private int healthyTicks;
    private int degradedTicks;
    private long lastAdjustmentAt;

    /**
     * Cria controlador inicializando targetWorkers com base no volume total.
     *
     * @param config configuração adaptativa (min/max workers, filesPerWorker, thresholds)
     * @param totalFiles quantidade de arquivos a processar (usado para inicial estimate)
     */
    public PoolController(AdaptivePoolConfig config, int totalFiles) {
        this.config = config;
        this.targetWorkers = clamp(
                config.minWorkers(),
                config.maxWorkers(),
                (int) Math.ceil((double) totalFiles / (double) config.filesPerWorker())
        );
        this.lastPending = totalFiles;
        this.lastAdjustmentAt = System.currentTimeMillis();
    }

    /**
     * Retorna quantidade atual de workers que devem estar em voo.
     *
     * @return workers alvo
     */
    public int targetWorkers() {
        return targetWorkers;
    }

    /**
     * Avalia saúde do sistema e ajusta workers se intervalo expirado.
     *
     * Regra: se CPU<70% E memória<80% E latência≤alvo E erro<2%, incrementa (com hysteresis de 2 ticks).
     * Senão: backlog piorou OU latência>alvo OU erro>2%, decrementa.
     * Decremento imediato se saúde crítica (CPU ou memória).
     *
     * @param pending arquivos ainda na fila
     * @param avgLatencyMs latência média por arquivo em ms
     * @param errorRate taxa de falha (0–1)
     * @param healthSample amostra de CPU/memória
     * @param metrics coletor de métricas (para registrar ajustes)
     */
    public void maybeAdjust(int pending, long avgLatencyMs, double errorRate, HealthSample healthSample, ProcessingMetrics metrics) {
        long now = System.currentTimeMillis();
        if ((now - lastAdjustmentAt) < config.adjustIntervalMs()) {
            return;
        }
        lastAdjustmentAt = now;

        boolean backlogImproved = pending < lastPending;
        lastPending = pending;
        boolean cpuOk = healthSample.cpuOk(70.0);
        boolean memoryOk = healthSample.memoryOk(80.0);
        boolean latencyOk = avgLatencyMs <= config.latencyTargetMs();
        boolean errorOk = errorRate <= 0.02;

        if (cpuOk && memoryOk && latencyOk && errorOk && pending > 0) {
            healthyTicks++;
            degradedTicks = 0;
            if (healthyTicks >= 2 && targetWorkers < config.maxWorkers()) {
                targetWorkers++;
                healthyTicks = 0;
                metrics.incrementAdaptiveAdjustments();
            }
            return;
        }

        healthyTicks = 0;
        if (!backlogImproved || !latencyOk || !errorOk) {
            degradedTicks++;
        } else {
            degradedTicks = 0;
        }
        if (degradedTicks >= 2 && targetWorkers > config.minWorkers()) {
            targetWorkers--;
            degradedTicks = 0;
            metrics.incrementAdaptiveAdjustments();
        }
    }

    /**
     * Limita valor entre min (inclusive) e max (inclusive).
     */
    private static int clamp(int min, int max, int value) {
        return Math.max(min, Math.min(max, value));
    }
}
