package com.bmad.separator.domain.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Cliente S3 com retry automático e paginação.
 *
 * Operações: listagem paginada, upload, leitura, exclusão em lote.
 * Retry com backoff exponencial para transientes (throttle, timeout).
 */
@Service
public class S3Service {
    private static final Logger log = LoggerFactory.getLogger(S3Service.class);

    private final S3Client s3Client;
    private final String bucket;
    private final int maxRetryAttempts;
    private final long retryBackoffMs;

    public S3Service(
            S3Client s3Client,
            @Value("${app.s3.bucket}") String bucket,
            @Value("${app.s3.retry.max-attempts:3}") int maxRetryAttempts,
            @Value("${app.s3.retry.backoff-ms:250}") long retryBackoffMs
    ) {
        this.s3Client = s3Client;
        this.bucket = bucket;
        this.maxRetryAttempts = Math.max(1, maxRetryAttempts);
        this.retryBackoffMs = Math.max(1L, retryBackoffMs);
    }

    /**
     * Lista todos os objetos com prefixo (pagina internamente até fim).
     *
     * @param prefix prefixo S3 (ex: "PREFIX/files/")
     * @return lista completa de objetos
     */
    public List<S3Object> listAllObjects(String prefix) {
        String continuationToken = null;
        List<S3Object> objects = new ArrayList<>();

        do {
            S3Page page = listObjectsPage(prefix, continuationToken, 1000);
            objects.addAll(page.objects());
            continuationToken = page.nextContinuationToken();
        } while (continuationToken != null);

        return objects;
    }

    /**
     * Lista objetos com prefixo (uma página).
     *
     * @param prefix prefixo S3
     * @param continuationToken token de página ou null
     * @param maxKeys máximo de chaves a retornar
     * @return S3Page com objetos + próximo token
     */
    public S3Page listObjectsPage(String prefix, String continuationToken, int maxKeys) {
        ListObjectsV2Request request = ListObjectsV2Request.builder()
                .bucket(bucket)
                .prefix(prefix)
                .maxKeys(maxKeys)
                .continuationToken(continuationToken)
                .build();

        ListObjectsV2Response response = executeWithRetry(
                "listObjectsV2",
                prefix,
                () -> s3Client.listObjectsV2(request)
        );
        return new S3Page(response.contents(), response.nextContinuationToken());
    }

    /**
     * Lê objeto inteiro como array de bytes (com retry).
     *
     * @param key caminho S3 do objeto
     * @return bytes do objeto
     */
    public byte[] readObjectBytes(String key) {
        return executeWithRetry(
                "getObjectAsBytes",
                key,
                () -> s3Client.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(key).build()).asByteArray()
        );
    }

    public void upload(String key, byte[] content) {
        executeWithRetry(
                "putObject",
                key,
                () -> s3Client.putObject(
                        PutObjectRequest.builder().bucket(bucket).key(key).contentType("application/xml").build(),
                        RequestBody.fromBytes(content)
                )
        );
    }

    public void delete(String key) {
        executeWithRetry(
                "deleteObject",
                key,
                () -> s3Client.deleteObject(
                        DeleteObjectRequest.builder().bucket(bucket).key(key).build()
                )
        );
    }

    public void deleteAllObjects(String prefix) {
        String continuationToken = null;
        do {
            S3Page page = listObjectsPage(prefix, continuationToken, 1000);
            List<ObjectIdentifier> objectIdentifiers = page.objects().stream()
                    .filter(object -> !object.key().endsWith("/"))
                    .map(object -> ObjectIdentifier.builder().key(object.key()).build())
                    .toList();

            if (!objectIdentifiers.isEmpty()) {
                DeleteObjectsRequest deleteRequest = DeleteObjectsRequest.builder()
                        .bucket(bucket)
                        .delete(Delete.builder().objects(objectIdentifiers).build())
                        .build();
                executeWithRetry("deleteObjects", prefix, () -> s3Client.deleteObjects(deleteRequest));
            }

            continuationToken = page.nextContinuationToken();
        } while (continuationToken != null);
    }

    public record S3Page(List<S3Object> objects, String nextContinuationToken) {
    }

    private <T> T executeWithRetry(String operation, String key, Supplier<T> action) {
        for (int attempt = 1; attempt <= maxRetryAttempts; attempt++) {
            try {
                return action.get();
            } catch (SdkClientException ex) {
                if (attempt == maxRetryAttempts) {
                    throw ex;
                }
                long sleepMs = retryBackoffMs * attempt;
                log.warn(
                        "S3 {} falhou para key={} (tentativa {}/{}). Nova tentativa em {} ms. Erro: {}",
                        operation,
                        key,
                        attempt,
                        maxRetryAttempts,
                        sleepMs,
                        ex.getMessage()
                );
                sleepBeforeRetry(sleepMs);
            }
        }
        throw new IllegalStateException("Fluxo de retry finalizado sem retorno e sem exceção");
    }

    private void sleepBeforeRetry(long sleepMs) {
        try {
            Thread.sleep(sleepMs);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Thread interrompida durante retry de operação S3", ex);
        }
    }
}

