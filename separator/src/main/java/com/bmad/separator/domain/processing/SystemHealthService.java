package com.bmad.separator.domain.processing;

import com.sun.management.OperatingSystemMXBean;
import org.springframework.stereotype.Component;

import java.lang.management.ManagementFactory;

/**
 * Leitor de métricas de saúde do sistema (CPU e memória).
 *
 * Tenta usar OperatingSystemMXBean; fallback para Runtime se indisponível.
 * Valores negativos indicam indisponibilidade (permitem que PoolController assuma tudo "ok").
 */
@Component
public class SystemHealthService {
    private final OperatingSystemMXBean osBean;

    /**
     * Inicializa leitor com acesso ao bean de SO (pode ser null em alguns ambientes).
     */
    public SystemHealthService() {
        this.osBean = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
    }

    /**
     * Coleta amostra instantânea de CPU (%) e memória (%) utilizadas.
     *
     * Tenta OperatingSystemMXBean primeiro; fallback para Runtime.getRuntime() se indisponível.
     * Retorna HealthSample com valores negativos se não conseguir coletar uma métrica.
     *
     * @return amostra com cpuPercent e memoryPercent (negativo = indisponível)
     */
    public HealthSample readSample() {
        double cpuPercent = -1.0;
        double memoryPercent = -1.0;

        if (osBean != null) {
            double cpuLoad = osBean.getProcessCpuLoad();
            if (cpuLoad >= 0) {
                cpuPercent = cpuLoad * 100.0;
            }
            long totalMemory = osBean.getTotalMemorySize();
            long freeMemory = osBean.getFreeMemorySize();
            if (totalMemory > 0) {
                memoryPercent = ((double) (totalMemory - freeMemory) / (double) totalMemory) * 100.0;
            }
        }

        if (memoryPercent < 0) {
            Runtime runtime = Runtime.getRuntime();
            long max = runtime.maxMemory();
            long used = runtime.totalMemory() - runtime.freeMemory();
            memoryPercent = max > 0 ? ((double) used / (double) max) * 100.0 : -1.0;
        }

        return new HealthSample(cpuPercent, memoryPercent);
    }
}
