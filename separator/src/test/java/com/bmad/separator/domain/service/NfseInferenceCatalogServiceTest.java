package com.bmad.separator.domain.service;

import com.bmad.separator.domain.model.NfseLayoutDefinition;
import com.bmad.separator.domain.repository.NfseLayoutDefinitionRepository;
import com.bmad.separator.infrastructure.config.CacheConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NfseInferenceCatalogServiceTest {

    private NfseLayoutDefinitionRepository repository;
    private NfseInferenceCatalogService service;

    @BeforeEach
    void setUp() {
        repository = mock(NfseLayoutDefinitionRepository.class);
        service = new NfseInferenceCatalogService(repository);
    }

    // AC-03-05 (comportamento de negócio): delega para repository.findByEnabledTrue()
    @Test
    void shouldDelegateToRepositoryFindByEnabledTrue() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setId(1L);
        layout.setName("ABRASF");
        when(repository.findByEnabledTrue()).thenReturn(List.of(layout));

        List<NfseLayoutDefinition> result = service.findEnabledLayouts();

        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals("ABRASF", result.get(0).getName());
        verify(repository, times(1)).findByEnabledTrue();
    }

    @Test
    void shouldReturnEmptyListWhenNoEnabledLayouts() {
        when(repository.findByEnabledTrue()).thenReturn(List.of());

        List<NfseLayoutDefinition> result = service.findEnabledLayouts();

        assertNotNull(result);
        assertEquals(0, result.size());
    }

    @Test
    void shouldNotThrowOnEvictCache() {
        // evictCache is a no-op without Spring proxy — verify no exception
        service.evictCache();
    }

    // AC-03-05: caching behavior — repositório chamado times(1) mesmo em múltiplas chamadas
    // Requer Spring AOP proxy; testado aqui via contexto lightweight sem @SpringBootTest
    @Test
    void shouldCallRepositoryOnlyOnceWhenCacheEnabled() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setId(1L);
        layout.setName("ABRASF");
        when(repository.findByEnabledTrue()).thenReturn(List.of(layout));

        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(CacheTestConfig.class);
            ctx.getBeanFactory().registerSingleton("nfseLayoutDefinitionRepository", repository);
            ctx.refresh();

            NfseInferenceCatalogService cachedService = ctx.getBean(NfseInferenceCatalogService.class);

            cachedService.findEnabledLayouts();
            cachedService.findEnabledLayouts();
            cachedService.findEnabledLayouts();

            verify(repository, times(1)).findByEnabledTrue();
        }
    }

    @Test
    void shouldCallRepositoryAgainAfterEvict() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setId(1L);
        layout.setName("ABRASF");
        when(repository.findByEnabledTrue()).thenReturn(List.of(layout));

        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(CacheTestConfig.class);
            ctx.getBeanFactory().registerSingleton("nfseLayoutDefinitionRepository", repository);
            ctx.refresh();

            NfseInferenceCatalogService cachedService = ctx.getBean(NfseInferenceCatalogService.class);

            cachedService.findEnabledLayouts();
            cachedService.evictCache();
            cachedService.findEnabledLayouts();

            verify(repository, times(2)).findByEnabledTrue();
        }
    }

    @Configuration
    @EnableCaching
    static class CacheTestConfig {

        @Bean
        public NfseInferenceCatalogService nfseInferenceCatalogService(NfseLayoutDefinitionRepository repo) {
            return new NfseInferenceCatalogService(repo);
        }

        @Bean
        public ConcurrentMapCacheManager cacheManager() {
            return new ConcurrentMapCacheManager(CacheConfig.NFSE_LAYOUTS_CACHE);
        }
    }
}
