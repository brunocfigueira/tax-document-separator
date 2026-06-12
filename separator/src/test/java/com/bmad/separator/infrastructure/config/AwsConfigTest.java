package com.bmad.separator.infrastructure.config;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.s3.S3Client;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class AwsConfigTest {

    @Test
    void shouldCreateS3Client() {
        AwsConfig config = new AwsConfig();

        S3Client client = config.s3Client(
                "http://localhost:4566",
                "us-east-1",
                "test",
                "test",
                10,
                1000,
                1000,
                1000
        );

        assertNotNull(client);
        client.close();
    }
}

