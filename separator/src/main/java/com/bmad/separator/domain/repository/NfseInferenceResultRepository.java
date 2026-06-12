package com.bmad.separator.domain.repository;

import com.bmad.separator.domain.model.NfseInferenceResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 * Repositório de resultados de inferência NFS-e (fase 2).
 *
 * Rastreia qual layout foi selecionado, qual score alcançado, qual tipo final atribuído para cada arquivo.
 */
public interface NfseInferenceResultRepository extends JpaRepository<NfseInferenceResult, Long> {
    /**
     * Lista arquivos UNKNOWN que não foram reclassificados (finalType = null).
     *
     * @param prefix identificador do lote
     * @param pageable página e tamanho
     * @return página de resultados não resolvidos
     */
    Page<NfseInferenceResult> findByPrefixAndFinalTypeIsNull(String prefix, Pageable pageable);

    /**
     * Conta arquivos UNKNOWN não resolvidos para um prefixo.
     *
     * @param prefix identificador do lote
     * @return quantidade de UNKNOWN permanentes
     */
    long countByPrefixAndFinalTypeIsNull(String prefix);

    /**
     * Conta arquivos reclassificados para um tipo específico.
     *
     * @param prefix identificador do lote
     * @param finalType tipo final (ex: "nfse")
     * @return quantidade de arquivos com este tipo
     */
    long countByPrefixAndFinalType(String prefix, String finalType);

    /**
     * Deleta todos os resultados de inferência para um prefixo (limpeza).
     *
     * @param prefix identificador do lote
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM NfseInferenceResult r WHERE r.prefix = :prefix")
    @Transactional
    void deleteByPrefix(@Param("prefix") String prefix);
}
