package com.bmad.separator.domain.service;

import com.bmad.separator.controller.dto.NfseLayoutDefinitionRequest;
import com.bmad.separator.controller.dto.NfseLayoutDefinitionResponse;
import com.bmad.separator.controller.dto.NfseLayoutToggleResponse;
import com.bmad.separator.domain.model.NfseLayoutDefinition;
import com.bmad.separator.domain.repository.NfseLayoutDefinitionRepository;
import com.bmad.separator.infrastructure.config.CacheConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Gerenciador de catálogo de layouts NFS-e com cache.
 *
 * Leitura: layouts ativos cached (invalidado em mudanças).
 * Escrita: create/update/toggle com controle de ativação.
 */
@Service
public class NfseInferenceCatalogService {

    private final NfseLayoutDefinitionRepository repository;

    @Autowired
    public NfseInferenceCatalogService(NfseLayoutDefinitionRepository repository) {
        this.repository = repository;
    }

    /**
     * Retorna layouts habilitados (com cache Caffeine).
     *
     * @return lista de layouts ativos para inferência
     */
    @Cacheable(CacheConfig.NFSE_LAYOUTS_CACHE)
    public List<NfseLayoutDefinition> findEnabledLayouts() {
        return repository.findByEnabledTrue();
    }

    @CacheEvict(value = CacheConfig.NFSE_LAYOUTS_CACHE, allEntries = true)
    public void evictCache() {
        // triggered by @CacheEvict — clears nfseLayouts cache on layout changes
    }

    public List<NfseLayoutDefinitionResponse> findAll() {
        return repository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public NfseLayoutDefinitionResponse create(NfseLayoutDefinitionRequest request) {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        mapRequest(layout, request);
        layout.setEnabled(true);
        layout.setCreatedAt(Instant.now());
        return toResponse(repository.save(layout));
    }

    @Transactional
    public Optional<NfseLayoutDefinitionResponse> update(Long id, NfseLayoutDefinitionRequest request) {
        return repository.findById(id).map(layout -> {
            mapRequest(layout, request);
            layout.setUpdatedAt(Instant.now());
            return toResponse(repository.save(layout));
        });
    }

    @Transactional
    public Optional<NfseLayoutToggleResponse> toggle(Long id) {
        return repository.findById(id).map(layout -> {
            layout.setEnabled(!layout.isEnabled());
            layout.setUpdatedAt(Instant.now());
            repository.save(layout);
            return new NfseLayoutToggleResponse(layout.getId(), layout.getName(), layout.isEnabled());
        });
    }

    private void mapRequest(NfseLayoutDefinition layout, NfseLayoutDefinitionRequest request) {
        layout.setName(request.getName());
        layout.setNamespacePatterns(request.getNamespacePatterns());
        layout.setRootTags(request.getRootTags());
        layout.setHighSpecificityTags(request.getHighSpecificityTags());
        layout.setMediumSpecificityTags(request.getMediumSpecificityTags());
        layout.setContextualTags(request.getContextualTags());
        layout.setLayoutThreshold(request.getLayoutThreshold());
    }

    private NfseLayoutDefinitionResponse toResponse(NfseLayoutDefinition layout) {
        return new NfseLayoutDefinitionResponse(
                layout.getId(),
                layout.getName(),
                layout.getNamespacePatterns(),
                layout.getRootTags(),
                layout.getHighSpecificityTags(),
                layout.getMediumSpecificityTags(),
                layout.getContextualTags(),
                layout.getLayoutThreshold(),
                layout.isEnabled(),
                layout.getCreatedAt(),
                layout.getUpdatedAt()
        );
    }
}
