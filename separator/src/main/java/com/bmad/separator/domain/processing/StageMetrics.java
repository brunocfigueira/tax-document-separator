package com.bmad.separator.domain.processing;

/**
 * Métricas de tempo por etapa de processamento de um arquivo individual.
 *
 * @param readMs tempo em ms para leitura do arquivo do S3
 * @param encodingMs tempo em ms para detecção e conversão de encoding
 * @param classifyMs tempo em ms para classificação XML
 * @param uploadMs tempo em ms para upload do arquivo classificado
 * @param totalMs tempo total em ms de processamento (read + encoding + classify + upload)
 */
public record StageMetrics(long readMs, long encodingMs, long classifyMs, long uploadMs, long totalMs) {
}
