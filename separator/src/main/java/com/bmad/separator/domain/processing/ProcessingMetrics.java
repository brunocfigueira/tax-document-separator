package com.bmad.separator.domain.processing;

/**
 * Agregador de métricas de processamento durante fase 1 (separação).
 *
 * Rastreia contadores (sucesso, falha), totais de tempo (por etapa), e número de ajustes adaptativos.
 * Fornece médias por arquivo para tomadas de decisão de auto-scaling e logging de performance.
 */
public class ProcessingMetrics {
    private long processedOk;
    private long processedFailed;
    private long readMsTotal;
    private long encodingMsTotal;
    private long classifyMsTotal;
    private long uploadMsTotal;
    private long totalMsTotal;
    private long adaptiveAdjustments;

    /**
     * Registra sucesso de um arquivo com métricas de tempo por etapa.
     *
     * @param stageMetrics tempos de read, encoding, classify, upload
     */
    public void registerSuccess(StageMetrics stageMetrics) {
        processedOk++;
        readMsTotal += stageMetrics.readMs();
        encodingMsTotal += stageMetrics.encodingMs();
        classifyMsTotal += stageMetrics.classifyMs();
        uploadMsTotal += stageMetrics.uploadMs();
        totalMsTotal += stageMetrics.totalMs();
    }

    /**
     * Registra falha no processamento.
     */
    public void registerFailure() {
        processedFailed++;
    }

    /**
     * Retorna quantidade de arquivos processados com sucesso.
     */
    public long processedOk() {
        return processedOk;
    }

    /**
     * Retorna quantidade de arquivos que falharam.
     */
    public long processedFailed() {
        return processedFailed;
    }

    /**
     * Retorna quantidade de ajustes adaptativos de pool realizados.
     */
    public long adaptiveAdjustments() {
        return adaptiveAdjustments;
    }

    /**
     * Incrementa contador de ajustes (chamado pelo PoolController).
     */
    public void incrementAdaptiveAdjustments() {
        adaptiveAdjustments++;
    }

    /**
     * Calcula taxa de erro (falhados / total).
     *
     * @return taxa entre 0 e 1
     */
    public double errorRate() {
        long total = processedOk + processedFailed;
        if (total == 0) {
            return 0.0;
        }
        return (double) processedFailed / (double) total;
    }

    /**
     * Retorna tempo médio total (leitura + encoding + classify + upload) por arquivo.
     *
     * @return milissegundos médios (0 se nenhum sucesso)
     */
    public long avgTotalMsRaw() {
        return processedOk == 0 ? 0 : totalMsTotal / processedOk;
    }

    /**
     * Retorna tempo médio de leitura S3 por arquivo.
     */
    public long avgReadMs() {
        return processedOk == 0 ? 0 : readMsTotal / processedOk;
    }

    /**
     * Retorna tempo médio de detecção/conversão de encoding por arquivo.
     */
    public long avgEncodingMs() {
        return processedOk == 0 ? 0 : encodingMsTotal / processedOk;
    }

    /**
     * Retorna tempo médio de classificação XML por arquivo.
     */
    public long avgClassifyMs() {
        return processedOk == 0 ? 0 : classifyMsTotal / processedOk;
    }

    /**
     * Retorna tempo médio de upload S3 por arquivo.
     */
    public long avgUploadMs() {
        return processedOk == 0 ? 0 : uploadMsTotal / processedOk;
    }

    /**
     * Retorna tempo médio total por arquivo (alias para avgTotalMsRaw).
     */
    public long avgTotalMs() {
        return processedOk == 0 ? 0 : totalMsTotal / processedOk;
    }
}
