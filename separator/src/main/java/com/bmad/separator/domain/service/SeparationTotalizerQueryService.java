package com.bmad.separator.domain.service;

import com.bmad.separator.domain.model.SeparationTotalizer;
import com.bmad.separator.controller.dto.SeparationTotalizerResponse;
import com.bmad.separator.domain.repository.SeparationTotalizerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * Serviço de consulta de totalizadores por prefixo (API read-only).
 *
 * Pagina resultados ordenados por data de criação (descente).
 */
@Service
@RequiredArgsConstructor
public class SeparationTotalizerQueryService {

    private final SeparationTotalizerRepository repository;

    /**
     * Lista totalizadores para prefixo (paginado).
     *
     * @param prefix identificador do lote
     * @param page número da página (0-indexed)
     * @param size tamanho da página
     * @return página de SeparationTotalizerResponse ordenada por createdAt desc
     */
    public Page<SeparationTotalizerResponse> listByPrefix(String prefix, int page, int size) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return repository.findByPrefix(prefix, pageRequest).map(this::toResponse);
    }

    private SeparationTotalizerResponse toResponse(SeparationTotalizer totalizer) {
        return new SeparationTotalizerResponse(
                totalizer.getPrefix(),
                totalizer.getXmlType(),
                totalizer.getTotal(),
                totalizer.getCreatedAt(),
                totalizer.getUpdatedAt()
        );
    }
}


