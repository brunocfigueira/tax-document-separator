package com.bmad.separator.domain.processing;

import org.springframework.stereotype.Component;

/**
 * Serviço de calibração de volume dinâmico para fase 1.
 *
 * Mapeia o número de arquivos descobertos a um tier (LOW/MEDIUM/HIGH) e aplica
 * limites de workers/files específicos do tier à configuração base.
 */
@Component
public class VolumeCalibrationService {
    /**
     * Resolve configuração efetiva de pool aplicando limites do tier de volume.
     *
     * @param baseConfig configuração base (minWorkers, maxWorkers, etc.)
     * @param dynamicConfig tiers e limites (LOW/MEDIUM/HIGH)
     * @param discoveredFiles quantidade total de arquivos descobertos até agora
     * @return configuração com limites do tier aplicados (ou base se dinâmica desabilitada)
     */
    public AdaptivePoolConfig resolveAdaptiveConfig(AdaptivePoolConfig baseConfig, DynamicVolumeConfig dynamicConfig, long discoveredFiles) {
        if (!dynamicConfig.enabled()) {
            return baseConfig;
        }
        VolumeTier tier = resolveTier(dynamicConfig, discoveredFiles);
        int tierMaxWorkers = switch (tier) {
            case LOW -> dynamicConfig.lowMaxWorkers();
            case MEDIUM -> dynamicConfig.mediumMaxWorkers();
            case HIGH -> dynamicConfig.highMaxWorkers();
        };
        int tierFilesPerWorker = switch (tier) {
            case LOW -> dynamicConfig.lowFilesPerWorker();
            case MEDIUM -> dynamicConfig.mediumFilesPerWorker();
            case HIGH -> dynamicConfig.highFilesPerWorker();
        };
        return baseConfig.withTierLimits(tierMaxWorkers, tierFilesPerWorker);
    }

    /**
     * Classifica volume descoberto em tier (LOW/MEDIUM/HIGH).
     *
     * @param dynamicConfig configuração de limites
     * @param discoveredFiles total descoberto até agora
     * @return tier correspondente (HIGH se dinâmica desabilitada)
     */
    public VolumeTier resolveTier(DynamicVolumeConfig dynamicConfig, long discoveredFiles) {
        if (!dynamicConfig.enabled()) {
            return VolumeTier.HIGH;
        }
        if (discoveredFiles <= dynamicConfig.lowThreshold()) {
            return VolumeTier.LOW;
        }
        if (discoveredFiles <= dynamicConfig.mediumThreshold()) {
            return VolumeTier.MEDIUM;
        }
        return VolumeTier.HIGH;
    }
}
