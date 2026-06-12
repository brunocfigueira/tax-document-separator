package com.bmad.separator.controller;

import com.bmad.separator.controller.dto.NfseLayoutDefinitionRequest;
import com.bmad.separator.controller.dto.NfseLayoutDefinitionResponse;
import com.bmad.separator.controller.dto.NfseLayoutToggleResponse;
import com.bmad.separator.domain.service.NfseInferenceCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * REST controller de catálogo de layouts NFS-e.
 *
 * Operações CRUD: listar, criar, atualizar, alternar ativação (com cache invalidation).
 */
@RestController
@RequestMapping("/api/v1/nfse-inference/layouts")
@Tag(name = "NFS-e Catalog", description = "Gestão do catálogo de layouts NFS-e")
@RequiredArgsConstructor
public class NfseLayoutCatalogController {

    private final NfseInferenceCatalogService catalogService;

    /**
     * Lista todos os layouts cadastrados.
     *
     * @return 200 com lista de layouts
     */
    @GetMapping
    @Operation(summary = "Lista todos os layouts NFS-e cadastrados")
    public ResponseEntity<List<NfseLayoutDefinitionResponse>> findAll() {
        return ResponseEntity.ok(catalogService.findAll());
    }

    /**
     * Cria novo layout NFS-e.
     *
     * @param request padrões de tags e namespaces
     * @return 201 Created com location header
     */
    @PostMapping
    @Operation(summary = "Cadastra novo layout NFS-e")
    public ResponseEntity<NfseLayoutDefinitionResponse> create(
            @Valid @RequestBody NfseLayoutDefinitionRequest request) {
        NfseLayoutDefinitionResponse response = catalogService.create(request);
        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    /**
     * Atualiza layout existente.
     *
     * @param id ID do layout
     * @param request novos padrões
     * @return 200 com layout atualizado, ou 404 se não encontrado
     */
    @PutMapping("/{id}")
    @Operation(summary = "Atualiza layout NFS-e existente")
    public ResponseEntity<NfseLayoutDefinitionResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody NfseLayoutDefinitionRequest request) {
        return catalogService.update(id, request)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Alterna estado enabled (ativado/desativado) e invalida cache.
     *
     * @param id ID do layout
     * @return 200 com novo estado, ou 404
     */
    @PatchMapping("/{id}/toggle")
    @Operation(summary = "Alterna estado enabled do layout NFS-e e invalida cache")
    public ResponseEntity<NfseLayoutToggleResponse> toggle(@PathVariable Long id) {
        return catalogService.toggle(id)
                .map(r -> {
                    catalogService.evictCache();
                    return ResponseEntity.ok(r);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
