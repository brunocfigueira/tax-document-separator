package com.bmad.separator.domain.repository;

import com.bmad.separator.domain.model.SeparationStatus;
import com.bmad.separator.domain.enums.ProcessingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Repositório de estados de separação (fase 1 e 2).
 *
 * Operações: criar registro ao iniciar, consultar status, atualizar, deletar ao limpeza.
 */
public interface SeparationStatusRepository extends JpaRepository<SeparationStatus, Long> {
    /**
     * Retorna o registro de status principal para um prefixo.
     *
     * @param prefix identificador único
     * @return SeparationStatus opcional (empty se não existe)
     */
    Optional<SeparationStatus> findFirstByPrefix(String prefix);

    /**
     * Verifica se existe registro com status específico para este prefixo.
     *
     * @param prefix identificador
     * @param status status buscado (R, A, D, E)
     * @return true se existe
     */
    boolean existsByPrefixAndStatus(String prefix, ProcessingStatus status);

    /**
     * Lista todos os registros com um status específico (ex: todos os em andamento).
     *
     * @param status status desejado
     * @return lista de SeparationStatus
     */
    List<SeparationStatus> findByStatus(ProcessingStatus status);

    /**
     * Deleta registro de status e histórico para um prefixo (limpeza).
     *
     * @param prefix identificador
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM SeparationStatus s WHERE s.prefix = :prefix")
    @Transactional
    void deleteByPrefix(@Param("prefix") String prefix);
}


