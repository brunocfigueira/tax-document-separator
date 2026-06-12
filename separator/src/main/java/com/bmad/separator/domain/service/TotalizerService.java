package com.bmad.separator.domain.service;

import com.bmad.separator.domain.model.SeparationTotalizer;
import com.bmad.separator.domain.enums.DocumentType;
import com.bmad.separator.domain.repository.SeparationTotalizerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

/**
 * Gerenciador de totalizadores (contadores por tipo de documento).
 *
 * Registra contagens após fase 1; ajusta contagem de UNKNOWN → NFSE após fase 2.
 */
@Service
@RequiredArgsConstructor
public class TotalizerService {

    private final SeparationTotalizerRepository repository;

    /**
     * Upsert em lote: cria/atualiza totalizador para cada tipo.
     *
     * @param prefix identificador do lote
     * @param totalsByType mapa de tipo → quantidade
     */
    @Transactional
    public void upsertTotals(String prefix, Map<DocumentType, Long> totalsByType) {
        totalsByType.forEach((documentType, total) -> upsert(prefix, documentType.xmlType(), total));
    }

    /**
     * Cria ou atualiza totalizador para (prefix, xmlType).
     *
     * @param prefix identificador do lote
     * @param xmlType tipo de documento ("nfe", "nfse", "unknown", etc.)
     * @param total quantidade a registrar
     */
    private void upsert(String prefix, String xmlType, long total) {
        SeparationTotalizer existing = repository.findByPrefixAndXmlType(prefix, xmlType).orElse(null);
        if (existing == null) {
            SeparationTotalizer created = new SeparationTotalizer();
            created.setPrefix(prefix);
            created.setXmlType(xmlType);
            created.setTotal(total);
            created.setCreatedAt(Instant.now());
            created.setUpdatedAt(null);
            repository.saveAndFlush(created);
            return;
        }

        existing.setTotal(total);
        existing.setUpdatedAt(Instant.now());
        repository.saveAndFlush(existing);
    }

    /**
     * Ajusta contadores após fase 2: incrementa NFSE, decrementa UNKNOWN.
     *
     * Chamado quando NfseInferenceService reclassifica X UNKNOWNs como NFSE.
     *
     * @param prefix identificador do lote
     * @param nfseCount quantidade de UNKNOWN reclassificados como NFSE
     */
    @Transactional
    public void adjustForInference(String prefix, long nfseCount) {
        long currentNfse = repository.findByPrefixAndXmlType(prefix, "nfse")
                .map(SeparationTotalizer::getTotal).orElse(0L);
        upsert(prefix, "nfse", currentNfse + nfseCount);

        long currentUnknown = repository.findByPrefixAndXmlType(prefix, "unknown")
                .map(SeparationTotalizer::getTotal).orElse(0L);
        upsert(prefix, "unknown", Math.max(0L, currentUnknown - nfseCount));
    }

    /**
     * Deleta todos os totalizadores para um prefixo (limpeza).
     *
     * @param prefix identificador do lote
     */
    @Transactional
    public void deleteByPrefix(String prefix) {
        repository.deleteByPrefix(prefix);
    }
}


