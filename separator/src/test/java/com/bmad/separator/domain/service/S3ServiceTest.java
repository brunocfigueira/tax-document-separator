package com.bmad.separator.domain.service;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.util.List;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

class S3ServiceTest {

    @Test
    void shouldRetryAndSucceedOnReadTimeout() {
        S3Client s3Client = mock(S3Client.class);
        S3Service service = new S3Service(s3Client, "xml-bucket", 3, 1);

        byte[] expected = "<xml/>".getBytes(StandardCharsets.UTF_8);
        ResponseBytes<GetObjectResponse> responseBytes = ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), expected);

        when(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenThrow(SdkClientException.builder().message("Read timed out").build())
                .thenReturn(responseBytes);

        byte[] actual = service.readObjectBytes("TEST002/files/file.xml");

        assertArrayEquals(expected, actual);
        verify(s3Client, times(2)).getObjectAsBytes(any(GetObjectRequest.class));
    }

    @Test
    void shouldFailAfterMaxRetryAttemptsOnUpload() {
        S3Client s3Client = mock(S3Client.class);
        S3Service service = new S3Service(s3Client, "xml-bucket", 2, 1);

        doThrow(SdkClientException.builder().message("Read timed out").build())
                .when(s3Client)
                .putObject(any(PutObjectRequest.class), any(RequestBody.class));

        assertThrows(
                SdkClientException.class,
                () -> service.upload("TEST002/files/xml/nfse/file.xml", "<xml/>".getBytes(StandardCharsets.UTF_8))
        );
        verify(s3Client, times(2)).putObject(any(PutObjectRequest.class), any(RequestBody.class));
    }

    @Test
    void shouldListAndDeleteObjectsByPrefix() {
        S3Client s3Client = mock(S3Client.class);
        S3Service service = new S3Service(s3Client, "xml-bucket", 1, 1);

        S3Object folder = S3Object.builder().key("P1/files/").build();
        S3Object file = S3Object.builder().key("P1/files/a.xml").build();
        ListObjectsV2Response response = ListObjectsV2Response.builder()
                .contents(List.of(folder, file))
                .build();
        when(s3Client.listObjectsV2(any(ListObjectsV2Request.class))).thenReturn(response);

        List<S3Object> objects = service.listAllObjects("P1/files/");
        service.deleteAllObjects("P1/files/");

        assertArrayEquals(new String[]{"P1/files/", "P1/files/a.xml"},
                objects.stream().map(S3Object::key).toArray(String[]::new));
        verify(s3Client, times(2)).listObjectsV2(any(ListObjectsV2Request.class));
        verify(s3Client, times(1)).deleteObjects(any(DeleteObjectsRequest.class));
    }

    @Test
    void shouldThrowIllegalStateWhenInterruptedDuringRetrySleep() {
        S3Client s3Client = mock(S3Client.class);
        S3Service service = new S3Service(s3Client, "xml-bucket", 2, 1000);

        when(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenThrow(SdkClientException.builder().message("Read timed out").build());

        Thread.currentThread().interrupt();
        assertThrows(IllegalStateException.class, () -> service.readObjectBytes("P1/files/a.xml"));
        Thread.interrupted();
        verify(s3Client, times(1)).getObjectAsBytes(any(GetObjectRequest.class));
    }

    @Test
    void shouldUploadSuccessfullyWithoutRetry() {
        S3Client s3Client = mock(S3Client.class);
        S3Service service = new S3Service(s3Client, "xml-bucket", 2, 1);

        service.upload("P1/files/xml/nfse/a.xml", "<xml/>".getBytes(StandardCharsets.UTF_8));

        verify(s3Client, times(1)).putObject(
                argThat((PutObjectRequest req) -> "xml-bucket".equals(req.bucket()) && "P1/files/xml/nfse/a.xml".equals(req.key())),
                any(RequestBody.class)
        );
    }

    @Test
    void shouldDeleteAcrossPages() {
        S3Client s3Client = mock(S3Client.class);
        S3Service service = new S3Service(s3Client, "xml-bucket", 1, 1);

        ListObjectsV2Response first = ListObjectsV2Response.builder()
                .contents(List.of(S3Object.builder().key("P1/files/a.xml").build()))
                .nextContinuationToken("tok")
                .build();
        ListObjectsV2Response second = ListObjectsV2Response.builder()
                .contents(List.of())
                .nextContinuationToken(null)
                .build();
        when(s3Client.listObjectsV2(any(ListObjectsV2Request.class))).thenReturn(first, second);

        service.deleteAllObjects("P1/files/");

        verify(s3Client, times(2)).listObjectsV2(any(ListObjectsV2Request.class));
        verify(s3Client, times(1)).deleteObjects(any(DeleteObjectsRequest.class));
    }
}

