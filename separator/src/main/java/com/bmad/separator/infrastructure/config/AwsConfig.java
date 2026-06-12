package com.bmad.separator.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;
import java.time.Duration;

/**
 * Configuração de cliente S3 com credenciais estáticas e timeouts ajustáveis.
 *
 * Suporta S3 compatível (MinIO) via endpointOverride; HTTP com pool e timeouts configuráveis.
 */
@Configuration
public class AwsConfig {

    /**
     * Bean de S3Client com credenciais e timeouts.
     *
     * @return S3Client configurado
     */
    @Bean
    public S3Client s3Client(
            @Value("${app.aws.endpoint}") String endpoint,
            @Value("${app.aws.region}") String region,
            @Value("${app.aws.access-key}") String accessKey,
            @Value("${app.aws.secret-key}") String secretKey,
            @Value("${app.aws.http.max-connections:200}") int maxConnections,
            @Value("${app.aws.http.connection-timeout-ms:5000}") long connectionTimeoutMs,
            @Value("${app.aws.http.socket-timeout-ms:30000}") long socketTimeoutMs,
            @Value("${app.aws.http.connection-acquisition-timeout-ms:30000}") long connectionAcquisitionTimeoutMs
    ) {
        return S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(
                        StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey))
                )
                .httpClientBuilder(ApacheHttpClient.builder()
                        .maxConnections(maxConnections)
                        .connectionTimeout(Duration.ofMillis(connectionTimeoutMs))
                        .socketTimeout(Duration.ofMillis(socketTimeoutMs))
                        .connectionAcquisitionTimeout(Duration.ofMillis(connectionAcquisitionTimeoutMs)))
                .forcePathStyle(true)
                .build();
    }
}

