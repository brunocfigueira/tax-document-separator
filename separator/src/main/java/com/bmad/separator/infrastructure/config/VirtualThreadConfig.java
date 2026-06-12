package com.bmad.separator.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Configuração de pool de virtual threads (Java 21).
 *
 * Cria ExecutorService que provê uma thread virtual por task (escalável, leve).
 */
@Configuration
public class VirtualThreadConfig {

    /**
     * Bean de executor com thread virtual por tarefa.
     *
     * @return ExecutorService que cria/recicla virtual threads
     */
    @Bean(destroyMethod = "close")
    public ExecutorService virtualThreadExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}

