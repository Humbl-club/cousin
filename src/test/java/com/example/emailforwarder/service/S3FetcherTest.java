package com.example.emailforwarder.service;

import com.example.emailforwarder.exception.EmailTooLargeException;
import com.example.emailforwarder.exception.S3FetchException;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class S3FetcherTest {

    @Mock
    private S3Client s3Client;

    private S3Fetcher s3Fetcher;
    private static final long MAX_EMAIL_SIZE = 10 * 1024 * 1024; // 10MB

    @BeforeEach
    void setUp() {
        s3Fetcher = new S3Fetcher(s3Client, MAX_EMAIL_SIZE);
    }

    @Test
    void fetchEmailContent_shouldReturnInputStream_whenObjectExists() {
        String bucket = "test-bucket";
        String key = "test-key";

        GetObjectResponse objectResponse = GetObjectResponse.builder()
                .contentLength(1024L)
                .build();

        ResponseInputStream<GetObjectResponse> mockResponse = new ResponseInputStream<>(
                objectResponse,
                InputStream.nullInputStream()
        );

        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(mockResponse);

        InputStream result = s3Fetcher.fetchEmailContent(bucket, key);

        assertNotNull(result);
        verify(s3Client).getObject(any(GetObjectRequest.class));
    }

    @Test
    void fetchEmailContent_shouldThrowEmailTooLargeException_whenEmailExceedsLimit() {
        String bucket = "test-bucket";
        String key = "test-key";
        long oversizedEmail = MAX_EMAIL_SIZE + 1;

        GetObjectResponse objectResponse = GetObjectResponse.builder()
                .contentLength(oversizedEmail)
                .build();

        ResponseInputStream<GetObjectResponse> mockResponse = new ResponseInputStream<>(
                objectResponse,
                InputStream.nullInputStream()
        );

        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(mockResponse);

        EmailTooLargeException exception = assertThrows(EmailTooLargeException.class, () ->
                s3Fetcher.fetchEmailContent(bucket, key)
        );

        assertEquals(bucket, exception.getBucket());
        assertEquals(key, exception.getKey());
        assertEquals(oversizedEmail, exception.getEmailSize());
        assertEquals(MAX_EMAIL_SIZE, exception.getMaxSize());
    }

    @Test
    void fetchEmailContent_shouldThrowS3FetchException_whenS3ThrowsException() {
        String bucket = "test-bucket";
        String key = "test-key";

        S3Exception s3Exception = (S3Exception) S3Exception.builder()
                .message("Access Denied")
                .awsErrorDetails(AwsErrorDetails.builder()
                        .errorCode("AccessDenied")
                        .errorMessage("Access Denied")
                        .build())
                .build();

        when(s3Client.getObject(any(GetObjectRequest.class))).thenThrow(s3Exception);

        S3FetchException exception = assertThrows(S3FetchException.class, () ->
                s3Fetcher.fetchEmailContent(bucket, key)
        );

        assertEquals(bucket, exception.getBucket());
        assertEquals(key, exception.getKey());
        assertTrue(exception.getMessage().contains("Access Denied"));
    }

    @Test
    void fetchEmailContent_shouldHandleNullContentLength() {
        String bucket = "test-bucket";
        String key = "test-key";

        GetObjectResponse objectResponse = GetObjectResponse.builder()
                .contentLength(null)
                .build();

        ResponseInputStream<GetObjectResponse> mockResponse = new ResponseInputStream<>(
                objectResponse,
                InputStream.nullInputStream()
        );

        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(mockResponse);

        InputStream result = s3Fetcher.fetchEmailContent(bucket, key);

        assertNotNull(result);
        verify(s3Client).getObject(any(GetObjectRequest.class));
    }

    @Test
    void fetchEmailContent_shouldAcceptEmailAtExactLimit() {
        String bucket = "test-bucket";
        String key = "test-key";

        GetObjectResponse objectResponse = GetObjectResponse.builder()
                .contentLength(MAX_EMAIL_SIZE)
                .build();

        ResponseInputStream<GetObjectResponse> mockResponse = new ResponseInputStream<>(
                objectResponse,
                InputStream.nullInputStream()
        );

        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(mockResponse);

        InputStream result = s3Fetcher.fetchEmailContent(bucket, key);

        assertNotNull(result);
        verify(s3Client).getObject(any(GetObjectRequest.class));
    }
}
