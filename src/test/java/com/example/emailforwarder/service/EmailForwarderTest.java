package com.example.emailforwarder.service;

import com.example.emailforwarder.exception.SESDeliveryException;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.services.ses.SesClient;
import software.amazon.awssdk.services.ses.model.SendRawEmailRequest;
import software.amazon.awssdk.services.ses.model.SendRawEmailResponse;
import software.amazon.awssdk.services.ses.model.SesException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailForwarderTest {

    @Mock
    private SesClient sesClient;

    private EmailForwarder emailForwarder;

    @BeforeEach
    void setUp() {
        emailForwarder = new EmailForwarder(sesClient);
    }

    @Test
    void forwardEmail_shouldSendRawEmail_withCorrectHeaders() {
        String originalEmail = "Subject: Original Subject\r\n" +
                "From: sender@original.com\r\n" +
                "To: receiver@original.com\r\n" +
                "\r\n" +
                "Body content";

        InputStream emailStream = new ByteArrayInputStream(originalEmail.getBytes(StandardCharsets.UTF_8));
        String targetAddress = "target@example.com";
        String verifiedSender = "auth@example.com";
        String bucket = "test-bucket";
        String key = "test-key";

        SendRawEmailResponse mockResponse = SendRawEmailResponse.builder()
                .messageId("test-message-id-123")
                .build();

        when(sesClient.sendRawEmail(any(SendRawEmailRequest.class))).thenReturn(mockResponse);

        emailForwarder.forwardEmail(emailStream, targetAddress, verifiedSender, bucket, key);

        ArgumentCaptor<SendRawEmailRequest> captor = ArgumentCaptor.forClass(SendRawEmailRequest.class);
        verify(sesClient).sendRawEmail(captor.capture());

        SendRawEmailRequest request = captor.getValue();
        String sentContent = request.rawMessage().data().asUtf8String();

        assertTrue(sentContent.contains("Subject: Fwd: Original Subject"));
        assertTrue(sentContent.contains("From: auth@example.com"));
        assertTrue(sentContent.contains("To: target@example.com"));
        assertTrue(sentContent.contains("Reply-To: sender@original.com"));
    }

    @Test
    void forwardEmail_shouldHandleEmailWithNoSubject() {
        String originalEmail = "From: sender@original.com\r\n" +
                "To: receiver@original.com\r\n" +
                "\r\n" +
                "Body content";

        InputStream emailStream = new ByteArrayInputStream(originalEmail.getBytes(StandardCharsets.UTF_8));
        String targetAddress = "target@example.com";
        String verifiedSender = "auth@example.com";
        String bucket = "test-bucket";
        String key = "test-key";

        SendRawEmailResponse mockResponse = SendRawEmailResponse.builder()
                .messageId("test-message-id-456")
                .build();

        when(sesClient.sendRawEmail(any(SendRawEmailRequest.class))).thenReturn(mockResponse);

        emailForwarder.forwardEmail(emailStream, targetAddress, verifiedSender, bucket, key);

        ArgumentCaptor<SendRawEmailRequest> captor = ArgumentCaptor.forClass(SendRawEmailRequest.class);
        verify(sesClient).sendRawEmail(captor.capture());

        SendRawEmailRequest request = captor.getValue();
        String sentContent = request.rawMessage().data().asUtf8String();

        assertTrue(sentContent.contains("Subject: Fwd: (No Subject)"));
    }

    @Test
    void forwardEmail_shouldThrowSESDeliveryException_whenSESFails() {
        String originalEmail = "Subject: Test\r\n" +
                "From: sender@original.com\r\n" +
                "\r\n" +
                "Body";

        InputStream emailStream = new ByteArrayInputStream(originalEmail.getBytes(StandardCharsets.UTF_8));
        String targetAddress = "target@example.com";
        String verifiedSender = "auth@example.com";
        String bucket = "test-bucket";
        String key = "test-key";

        SesException sesException = (SesException) SesException.builder()
                .message("MessageRejected")
                .awsErrorDetails(AwsErrorDetails.builder()
                        .errorCode("MessageRejected")
                        .errorMessage("Email address is not verified")
                        .build())
                .build();

        when(sesClient.sendRawEmail(any(SendRawEmailRequest.class))).thenThrow(sesException);

        SESDeliveryException exception = assertThrows(SESDeliveryException.class, () ->
                emailForwarder.forwardEmail(emailStream, targetAddress, verifiedSender, bucket, key)
        );

        assertEquals(bucket, exception.getBucket());
        assertEquals(key, exception.getKey());
        assertTrue(exception.getMessage().contains("Email address is not verified"));
    }

    @Test
    void forwardEmail_shouldHandleMalformedEmail() {
        String malformedEmail = "This is not a valid MIME email";

        InputStream emailStream = new ByteArrayInputStream(malformedEmail.getBytes(StandardCharsets.UTF_8));
        String targetAddress = "target@example.com";
        String verifiedSender = "auth@example.com";
        String bucket = "test-bucket";
        String key = "test-key";

        SESDeliveryException exception = assertThrows(SESDeliveryException.class, () ->
                emailForwarder.forwardEmail(emailStream, targetAddress, verifiedSender, bucket, key)
        );

        assertEquals(bucket, exception.getBucket());
        assertEquals(key, exception.getKey());
        assertTrue(exception.getMessage().contains("MIME message"));
    }
}
