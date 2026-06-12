package com.bmad.separator.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriedades de configuração da fase 2 (inferência NFS-e).
 *
 * Bindável de `app.inference.*` properties no application.yml.
 * Suporta: threshold, pageSize, timeout, scheduler delay, cache TTL.
 */
@ConfigurationProperties(prefix = "app.inference")
public class NfseInferenceProperties {

    /** Limiar mínimo de confiança (0–1) para aceitar NFSE. */
    private double confidenceThreshold = 0.70;
    /** Tamanho da página de candidatos processados por ciclo. */
    private int pageSize = 500;
    /** Timeout em minutos para detectar prefixo travado (sem progresso). */
    private int stuckTimeoutMinutes = 30;
    /** Delay em ms entre ciclos do scheduler de inferência. */
    private long schedulerDelayMs = 60000;
    /** Configuração de cache Caffeine. */
    private Cache cache = new Cache();

    public double getConfidenceThreshold() { return confidenceThreshold; }
    public void setConfidenceThreshold(double v) { this.confidenceThreshold = v; }

    public int getPageSize() { return pageSize; }
    public void setPageSize(int v) { this.pageSize = v; }

    public int getStuckTimeoutMinutes() { return stuckTimeoutMinutes; }
    public void setStuckTimeoutMinutes(int v) { this.stuckTimeoutMinutes = v; }

    public long getSchedulerDelayMs() { return schedulerDelayMs; }
    public void setSchedulerDelayMs(long v) { this.schedulerDelayMs = v; }

    public Cache getCache() { return cache; }
    public void setCache(Cache v) { this.cache = v; }

    public static class Cache {
        private int ttlMinutes = 5;

        public int getTtlMinutes() { return ttlMinutes; }
        public void setTtlMinutes(int v) { this.ttlMinutes = v; }
    }
}
