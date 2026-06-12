package com.bmad.separator.domain.processing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VolumeCalibrationServiceTest {

    private final VolumeCalibrationService service = new VolumeCalibrationService();

    @Test
    void shouldReturnBaseConfigWhenDynamicDisabled() {
        AdaptivePoolConfig base = AdaptivePoolConfig.of(2, 12, 2000, 5000, 250);
        DynamicVolumeConfig dynamic = DynamicVolumeConfig.of(false, 10000, 50000, 4, 8, 12, 3000, 2000, 1000);

        AdaptivePoolConfig resolved = service.resolveAdaptiveConfig(base, dynamic, 60_000);

        assertEquals(base, resolved);
        assertEquals(VolumeTier.HIGH, service.resolveTier(dynamic, 1000));
    }

    @Test
    void shouldResolveLowMediumAndHighTiers() {
        DynamicVolumeConfig dynamic = DynamicVolumeConfig.of(true, 10000, 50000, 4, 8, 12, 3000, 2000, 1000);

        assertEquals(VolumeTier.LOW, service.resolveTier(dynamic, 10_000));
        assertEquals(VolumeTier.MEDIUM, service.resolveTier(dynamic, 20_000));
        assertEquals(VolumeTier.HIGH, service.resolveTier(dynamic, 50_001));
    }

    @Test
    void shouldApplyTierLimitsToBaseConfig() {
        AdaptivePoolConfig base = AdaptivePoolConfig.of(2, 12, 2000, 5000, 250);
        DynamicVolumeConfig dynamic = DynamicVolumeConfig.of(true, 10000, 50000, 4, 8, 12, 3000, 2000, 1000);

        AdaptivePoolConfig low = service.resolveAdaptiveConfig(base, dynamic, 5_000);
        AdaptivePoolConfig medium = service.resolveAdaptiveConfig(base, dynamic, 20_000);
        AdaptivePoolConfig high = service.resolveAdaptiveConfig(base, dynamic, 100_000);

        assertEquals(4, low.maxWorkers());
        assertEquals(3000, low.filesPerWorker());
        assertEquals(8, medium.maxWorkers());
        assertEquals(2000, medium.filesPerWorker());
        assertEquals(12, high.maxWorkers());
        assertEquals(1000, high.filesPerWorker());
    }
}

