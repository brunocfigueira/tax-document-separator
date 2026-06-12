package com.bmad.separator.infrastructure.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Configuração de cache Caffeine para layouts NFS-e.
 *
 * TTL configurável; invalidado manualmente em mudanças de layout.
 */
@Configuration
@EnableConfigurationProperties(NfseInferenceProperties.class)
public class CacheConfig {

    /** Nome do cache para layouts NFS-e. */
    public static final String NFSE_LAYOUTS_CACHE = "nfseLayouts";

    /**
     * Bean de cache Caffeine para layouts com TTL.
     *
     * @param props propriedades de inferência
     * @return CaffeineCache com expire-after-write
     */
    @Bean
    public CaffeineCache nfseLayoutsCache(NfseInferenceProperties props) {
        return new CaffeineCache(
                NFSE_LAYOUTS_CACHE,
                Caffeine.newBuilder()
                        .expireAfterWrite(props.getCache().getTtlMinutes(), TimeUnit.MINUTES)
                        .build()
        );
    }

    /**
     * Bean de CacheManager com cache único de layouts.
     *
     * @param nfseLayoutsCache cache Caffeine
     * @return CacheManager com suporte a @Cacheable/@CacheEvict
     */
    @Bean
    public CacheManager cacheManager(CaffeineCache nfseLayoutsCache) {
        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(List.of(nfseLayoutsCache));
        return manager;
    }
}
