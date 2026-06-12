package com.bmad.separator.domain.processing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProcessingMetricsTest {

    @Test
    void shouldTrackAveragesAndErrorRate() {
        ProcessingMetrics metrics = new ProcessingMetrics();

        metrics.registerSuccess(new StageMetrics(10, 20, 30, 40, 100));
        metrics.registerSuccess(new StageMetrics(20, 30, 40, 50, 200));
        metrics.registerFailure();
        metrics.incrementAdaptiveAdjustments();

        assertEquals(2, metrics.processedOk());
        assertEquals(1, metrics.processedFailed());
        assertEquals(1, metrics.adaptiveAdjustments());
        assertEquals(15, metrics.avgReadMs());
        assertEquals(25, metrics.avgEncodingMs());
        assertEquals(35, metrics.avgClassifyMs());
        assertEquals(45, metrics.avgUploadMs());
        assertEquals(150, metrics.avgTotalMs());
        assertEquals(150, metrics.avgTotalMsRaw());
        assertEquals(1.0 / 3.0, metrics.errorRate(), 0.0001);
    }

    @Test
    void shouldReturnZeroAveragesWhenNoSuccess() {
        ProcessingMetrics metrics = new ProcessingMetrics();
        assertEquals(0.0, metrics.errorRate(), 0.0001);
        metrics.registerFailure();

        assertEquals(0, metrics.avgReadMs());
        assertEquals(0, metrics.avgEncodingMs());
        assertEquals(0, metrics.avgClassifyMs());
        assertEquals(0, metrics.avgUploadMs());
        assertEquals(0, metrics.avgTotalMs());
        assertEquals(0, metrics.avgTotalMsRaw());
        assertEquals(1.0, metrics.errorRate(), 0.0001);
    }
}

