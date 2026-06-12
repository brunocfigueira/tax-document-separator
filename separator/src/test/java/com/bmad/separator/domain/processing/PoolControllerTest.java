package com.bmad.separator.domain.processing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PoolControllerTest {

    @Test
    void shouldScaleUpWhenHealthyForTwoTicks() throws Exception {
        AdaptivePoolConfig config = AdaptivePoolConfig.of(1, 4, 100, 1000, 250);
        PoolController controller = new PoolController(config, 200);
        ProcessingMetrics metrics = new ProcessingMetrics();

        forceAdjustmentWindow(controller);
        controller.maybeAdjust(150, 100, 0.0, new HealthSample(20.0, 30.0), metrics);
        forceAdjustmentWindow(controller);
        controller.maybeAdjust(100, 100, 0.0, new HealthSample(20.0, 30.0), metrics);

        assertEquals(3, controller.targetWorkers());
        assertEquals(1, metrics.adaptiveAdjustments());
    }

    @Test
    void shouldScaleDownWhenDegradedForTwoTicks() throws Exception {
        AdaptivePoolConfig config = AdaptivePoolConfig.of(1, 4, 100, 1000, 250);
        PoolController controller = new PoolController(config, 400);
        ProcessingMetrics metrics = new ProcessingMetrics();

        forceAdjustmentWindow(controller);
        controller.maybeAdjust(400, 999, 0.5, new HealthSample(95.0, 90.0), metrics);
        forceAdjustmentWindow(controller);
        controller.maybeAdjust(400, 999, 0.5, new HealthSample(95.0, 90.0), metrics);

        assertEquals(3, controller.targetWorkers());
        assertEquals(1, metrics.adaptiveAdjustments());
    }

    @Test
    void shouldNotAdjustBeforeInterval() {
        AdaptivePoolConfig config = AdaptivePoolConfig.of(1, 4, 100, 60_000, 250);
        PoolController controller = new PoolController(config, 200);
        ProcessingMetrics metrics = new ProcessingMetrics();

        int initial = controller.targetWorkers();
        controller.maybeAdjust(100, 100, 0.0, new HealthSample(10.0, 10.0), metrics);

        assertEquals(initial, controller.targetWorkers());
        assertEquals(0, metrics.adaptiveAdjustments());
    }

    @Test
    void shouldResetDegradedTicksWhenBacklogImprovesEvenWithCpuPressure() throws Exception {
        AdaptivePoolConfig config = AdaptivePoolConfig.of(1, 4, 100, 1000, 250);
        PoolController controller = new PoolController(config, 300);
        ProcessingMetrics metrics = new ProcessingMetrics();

        forceAdjustmentWindow(controller);
        controller.maybeAdjust(250, 120, 0.0, new HealthSample(95.0, 10.0), metrics);
        forceAdjustmentWindow(controller);
        controller.maybeAdjust(200, 120, 0.0, new HealthSample(95.0, 10.0), metrics);

        assertEquals(3, controller.targetWorkers());
        assertEquals(0, metrics.adaptiveAdjustments());
    }

    private void forceAdjustmentWindow(PoolController controller) throws Exception {
        var field = PoolController.class.getDeclaredField("lastAdjustmentAt");
        field.setAccessible(true);
        field.setLong(controller, 0L);
    }
}

