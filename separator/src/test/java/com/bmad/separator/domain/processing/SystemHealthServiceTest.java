package com.bmad.separator.domain.processing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SystemHealthServiceTest {

    @Test
    void shouldReadSampleWithValidRanges() {
        SystemHealthService service = new SystemHealthService();

        HealthSample sample = service.readSample();

        assertTrue(sample.cpuPercent() <= 100.0 || sample.cpuPercent() < 0.0);
        assertTrue(sample.memoryPercent() <= 100.0 || sample.memoryPercent() < 0.0);
    }

    @Test
    void shouldEvaluateCpuAndMemoryThresholds() {
        HealthSample healthy = new HealthSample(20.0, 30.0);
        HealthSample degraded = new HealthSample(90.0, 95.0);
        HealthSample unknown = new HealthSample(-1.0, -1.0);

        assertTrue(healthy.cpuOk(70.0));
        assertTrue(healthy.memoryOk(80.0));
        assertFalse(degraded.cpuOk(70.0));
        assertFalse(degraded.memoryOk(80.0));
        assertTrue(unknown.cpuOk(70.0));
        assertTrue(unknown.memoryOk(80.0));
    }

    @Test
    void shouldFallbackToRuntimeMemoryWhenOsBeanUnavailable() throws Exception {
        SystemHealthService service = new SystemHealthService();
        var field = SystemHealthService.class.getDeclaredField("osBean");
        field.setAccessible(true);
        field.set(service, null);

        HealthSample sample = service.readSample();

        assertTrue(sample.memoryPercent() >= 0.0);
    }
}

