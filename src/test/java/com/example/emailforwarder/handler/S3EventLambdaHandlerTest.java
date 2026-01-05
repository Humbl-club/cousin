package com.example.emailforwarder.handler;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.events.S3Event;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification;
import com.example.emailforwarder.config.Configuration;
import com.example.emailforwarder.exception.EmailProcessingException;
import com.example.emailforwarder.exception.S3FetchException;
import com.example.emailforwarder.service.EmailForwarder;
import com.example.emailforwarder.service.S3Fetcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class S3EventLambdaHandlerTest {

    @Mock
    private S3Fetcher s3Fetcher;
    @Mock
    private EmailForwarder emailForwarder;
    @Mock
    private Configuration config;
    @Mock
    private Context context;

    private S3EventLambdaHandler handler;

    @BeforeEach
    void setUp() {
        handler = new S3EventLambdaHandler(s3Fetcher, emailForwarder, config);
    }

    @Test
    void handleRequest_shouldProcessS3Event() {
        S3EventNotification.S3Entity s3Entity = new S3EventNotification.S3Entity(
                "configId",
                new S3EventNotification.S3BucketEntity("test-bucket", null, "arn"),
                new S3EventNotification.S3ObjectEntity("test-key", 100L, "etag", "version"),
                "schema"
        );

        S3EventNotification.S3EventNotificationRecord record = new S3EventNotification.S3EventNotificationRecord(
                "region", "event", "source", "time", "ver",
                null, null, s3Entity, null
        );

        S3Event s3Event = new S3Event(Collections.singletonList(record));

        when(config.getTargetEmail()).thenReturn("target@example.com");
        when(config.getVerifiedSenderEmail()).thenReturn("sender@example.com");
        when(s3Fetcher.fetchEmailContent("test-bucket", "test-key")).thenReturn(InputStream.nullInputStream());

        String result = handler.handleRequest(s3Event, context);

        assertTrue(result.contains("Successfully processed"));
        verify(s3Fetcher).fetchEmailContent("test-bucket", "test-key");
        verify(emailForwarder).forwardEmail(
                any(InputStream.class),
                eq("target@example.com"),
                eq("sender@example.com"),
                eq("test-bucket"),
                eq("test-key")
        );
    }

    @Test
    void handleRequest_shouldProcessMultipleRecordsInParallel() {
        S3EventNotification.S3Entity s3Entity1 = new S3EventNotification.S3Entity(
                "configId1",
                new S3EventNotification.S3BucketEntity("bucket1", null, "arn1"),
                new S3EventNotification.S3ObjectEntity("key1", 100L, "etag1", "v1"),
                "schema"
        );

        S3EventNotification.S3Entity s3Entity2 = new S3EventNotification.S3Entity(
                "configId2",
                new S3EventNotification.S3BucketEntity("bucket2", null, "arn2"),
                new S3EventNotification.S3ObjectEntity("key2", 200L, "etag2", "v2"),
                "schema"
        );

        S3EventNotification.S3EventNotificationRecord record1 = new S3EventNotification.S3EventNotificationRecord(
                "region", "event", "source", "time", "ver",
                null, null, s3Entity1, null
        );

        S3EventNotification.S3EventNotificationRecord record2 = new S3EventNotification.S3EventNotificationRecord(
                "region", "event", "source", "time", "ver",
                null, null, s3Entity2, null
        );

        S3Event s3Event = new S3Event(Arrays.asList(record1, record2));

        when(config.getTargetEmail()).thenReturn("target@example.com");
        when(config.getVerifiedSenderEmail()).thenReturn("sender@example.com");
        when(s3Fetcher.fetchEmailContent(anyString(), anyString())).thenReturn(InputStream.nullInputStream());

        String result = handler.handleRequest(s3Event, context);

        assertTrue(result.contains("Successfully processed 2"));
        verify(s3Fetcher, times(2)).fetchEmailContent(anyString(), anyString());
        verify(emailForwarder, times(2)).forwardEmail(
                any(InputStream.class),
                anyString(),
                anyString(),
                anyString(),
                anyString()
        );
    }

    @Test
    void handleRequest_shouldThrowException_whenProcessingFails() {
        S3EventNotification.S3Entity s3Entity = new S3EventNotification.S3Entity(
                "configId",
                new S3EventNotification.S3BucketEntity("test-bucket", null, "arn"),
                new S3EventNotification.S3ObjectEntity("test-key", 100L, "etag", "version"),
                "schema"
        );

        S3EventNotification.S3EventNotificationRecord record = new S3EventNotification.S3EventNotificationRecord(
                "region", "event", "source", "time", "ver",
                null, null, s3Entity, null
        );

        S3Event s3Event = new S3Event(Collections.singletonList(record));

        when(config.getTargetEmail()).thenReturn("target@example.com");
        when(config.getVerifiedSenderEmail()).thenReturn("sender@example.com");
        when(s3Fetcher.fetchEmailContent("test-bucket", "test-key"))
                .thenThrow(new S3FetchException("S3 error", "test-bucket", "test-key"));

        assertThrows(EmailProcessingException.class, () ->
                handler.handleRequest(s3Event, context)
        );

        verify(s3Fetcher).fetchEmailContent("test-bucket", "test-key");
        verify(emailForwarder, never()).forwardEmail(any(), any(), any(), any(), any());
    }

    @Test
    void handleRequest_shouldHandlePartialFailures() {
        S3EventNotification.S3Entity s3Entity1 = new S3EventNotification.S3Entity(
                "configId1",
                new S3EventNotification.S3BucketEntity("bucket1", null, "arn1"),
                new S3EventNotification.S3ObjectEntity("key1", 100L, "etag1", "v1"),
                "schema"
        );

        S3EventNotification.S3Entity s3Entity2 = new S3EventNotification.S3Entity(
                "configId2",
                new S3EventNotification.S3BucketEntity("bucket2", null, "arn2"),
                new S3EventNotification.S3ObjectEntity("key2", 200L, "etag2", "v2"),
                "schema"
        );

        S3EventNotification.S3EventNotificationRecord record1 = new S3EventNotification.S3EventNotificationRecord(
                "region", "event", "source", "time", "ver",
                null, null, s3Entity1, null
        );

        S3EventNotification.S3EventNotificationRecord record2 = new S3EventNotification.S3EventNotificationRecord(
                "region", "event", "source", "time", "ver",
                null, null, s3Entity2, null
        );

        S3Event s3Event = new S3Event(Arrays.asList(record1, record2));

        when(config.getTargetEmail()).thenReturn("target@example.com");
        when(config.getVerifiedSenderEmail()).thenReturn("sender@example.com");

        // First record succeeds
        when(s3Fetcher.fetchEmailContent("bucket1", "key1")).thenReturn(InputStream.nullInputStream());

        // Second record fails
        when(s3Fetcher.fetchEmailContent("bucket2", "key2"))
                .thenThrow(new S3FetchException("Access denied", "bucket2", "key2"));

        assertThrows(EmailProcessingException.class, () ->
                handler.handleRequest(s3Event, context)
        );

        verify(s3Fetcher, times(2)).fetchEmailContent(anyString(), anyString());
    }

    @Test
    void handleRequest_shouldHandleURLEncodedKeys() {
        S3EventNotification.S3Entity s3Entity = new S3EventNotification.S3Entity(
                "configId",
                new S3EventNotification.S3BucketEntity("test-bucket", null, "arn"),
                new S3EventNotification.S3ObjectEntity("test%20key%2Bwith%20spaces", 100L, "etag", "version"),
                "schema"
        );

        S3EventNotification.S3EventNotificationRecord record = new S3EventNotification.S3EventNotificationRecord(
                "region", "event", "source", "time", "ver",
                null, null, s3Entity, null
        );

        S3Event s3Event = new S3Event(Collections.singletonList(record));

        when(config.getTargetEmail()).thenReturn("target@example.com");
        when(config.getVerifiedSenderEmail()).thenReturn("sender@example.com");
        when(s3Fetcher.fetchEmailContent(eq("test-bucket"), anyString())).thenReturn(InputStream.nullInputStream());

        handler.handleRequest(s3Event, context);

        // Verify that URL-decoded key is used
        verify(s3Fetcher).fetchEmailContent(eq("test-bucket"), contains("test key"));
    }
}
