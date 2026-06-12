package com.bmad.separator.domain.repository;

import com.bmad.separator.domain.model.SeparationTotalizer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Repositório de totalizadores (contagens por tipo de documento por prefixo).
 *
 * Acesso: buscar agregados, paginar resultados para API, deletar ao limpar lote.
 */
public interface SeparationTotalizerRepository extends JpaRepository<SeparationTotalizer, Long> {
    /**
     * Busca um totalizador específico (prefixo + tipo).
     *
     * @param prefix identificador do lote
     * @param xmlType tipo de documento (ex: "nfe", "nfse")
     * @return totalizador opcional
     */
    Optional<SeparationTotalizer> findByPrefixAndXmlType(String prefix, String xmlType);

    /**
     * Lista todos os totalizadores para um prefixo (paginado para API).
     *
     * @param prefix identificador do lote
     * @param pageable página e tamanho
     * @return página de totalizadores
     */
    Page<SeparationTotalizer> findByPrefix(String prefix, Pageable pageable);

    /**
     * Deleta todos os totalizadores para um prefixo (limpeza).
     *
     * @param prefix identificador do lote
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM SeparationTotalizer s WHERE s.prefix = :prefix")
    @Transactional
    void deleteByPrefix(@Param("prefix") String prefix);
}


