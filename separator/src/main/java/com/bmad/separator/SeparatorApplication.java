package com.bmad.separator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Aplicação Spring Boot para separação e inferência de documentos fiscais.
 *
 * Dois-fase: fase 1 (separação/classificação) assíncrona via SQS;
 * fase 2 (inferência NFS-e) agendada via scheduler.
 */
@SpringBootApplication
@EnableCaching
@EnableScheduling
public class SeparatorApplication {

    /**
     * Entry point da aplicação.
     *
     * @param args argumentos de linha de comando
     */
    public static void main(String[] args) {
        SpringApplication.run(SeparatorApplication.class, args);
    }
}
