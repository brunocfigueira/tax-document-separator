package com.bmad.separator.infrastructure.config;

import org.junit.jupiter.api.Test;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VirtualThreadConfigTest {

    @Test
    void shouldCreateVirtualThreadExecutor() throws Exception {
        VirtualThreadConfig config = new VirtualThreadConfig();
        ExecutorService executor = config.virtualThreadExecutor();
        try {
            Future<String> future = executor.submit(() -> Thread.currentThread().isVirtual() ? "virtual" : "platform");
            assertEquals("virtual", future.get());
        } finally {
            executor.close();
        }
    }
}

