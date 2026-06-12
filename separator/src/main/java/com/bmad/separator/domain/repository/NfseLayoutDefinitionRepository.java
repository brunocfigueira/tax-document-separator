package com.bmad.separator.domain.repository;

import com.bmad.separator.domain.model.NfseLayoutDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Repositório de definições de layouts NFS-e (catálogo de padrões de identificação).
 *
 * Acesso: carregar layouts ativos para inferência, validar nomes únicos.
 */
public interface NfseLayoutDefinitionRepository extends JpaRepository<NfseLayoutDefinition, Long> {
    /**
     * Retorna todos os layouts habilitados (usados para inferência).
     *
     * @return lista de layouts ativos
     */
    List<NfseLayoutDefinition> findByEnabledTrue();

    /**
     * Verifica se já existe layout com este nome (para evitar duplicação).
     *
     * @param name nome do layout
     * @return true se existe
     */
    boolean existsByName(String name);
}
