package com.bmad.separator.domain.processing;

/**
 * Amostra instantânea de saúde do sistema (CPU e memória).
 *
 * Valores negativos indicam que a métrica não foi coletada ou está indisponível.
 *
 * @param cpuPercent percentual de utilização de CPU (0–100) ou negativo se indisponível
 * @param memoryPercent percentual de utilização de memória (0–100) ou negativo se indisponível
 */
public record HealthSample(double cpuPercent, double memoryPercent) {
    /**
     * Indica se CPU está abaixo do limiar de alerta.
     *
     * @param threshold percentual máximo aceitável
     * @return true se CPU indisponível (negativa) ou abaixo do limiar
     */
    public boolean cpuOk(double threshold) {
        return cpuPercent < 0 || cpuPercent < threshold;
    }

    /**
     * Indica se memória está abaixo do limiar de alerta.
     *
     * @param threshold percentual máximo aceitável
     * @return true se memória indisponível (negativa) ou abaixo do limiar
     */
    public boolean memoryOk(double threshold) {
        return memoryPercent < 0 || memoryPercent < threshold;
    }
}
