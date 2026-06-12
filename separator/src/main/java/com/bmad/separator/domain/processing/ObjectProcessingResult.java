package com.bmad.separator.domain.processing;

import com.bmad.separator.domain.enums.DocumentType;

/**
 * Resultado do processamento de um arquivo individual durante a fase 1.
 *
 * Sucesso: type ≠ null, error = null. Falha: error ≠ null (type e metrics podem ser null).
 *
 * @param key caminho S3 do arquivo processado
 * @param type tipo de documento classificado (null se erro)
 * @param error mensagem de erro (null se sucesso)
 * @param metrics métricas de tempo das etapas de processamento (null se erro)
 */
public record ObjectProcessingResult(String key, DocumentType type, String error, StageMetrics metrics) {
    /**
     * Indica se este resultado representa uma falha no processamento.
     *
     * @return true se error ≠ null
     */
    public boolean hasError() {
        return error != null;
    }
}
