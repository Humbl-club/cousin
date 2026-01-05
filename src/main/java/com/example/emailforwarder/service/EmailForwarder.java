package com.example.emailforwarder.service;

import com.example.emailforwarder.exception.SESDeliveryException;
import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.ses.SesClient;
import software.amazon.awssdk.services.ses.model.RawMessage;
import software.amazon.awssdk.services.ses.model.SendRawEmailRequest;
import software.amazon.awssdk.services.ses.model.SendRawEmailResponse;
import software.amazon.awssdk.services.ses.model.SesException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Service responsible for forwarding emails via Amazon SES.
 * Handles MIME message processing and SES delivery with proper error handling.
 */
public class EmailForwarder {

    private final SesClient sesClient;
    private static final Logger logger = LoggerFactory.getLogger(EmailForwarder.class);

    // Static Session for better performance (reused across invocations)
    private static final Session MAIL_SESSION = Session.getInstance(new Properties());

    /**
     * Creates an EmailForwarder with the specified SES client.
     *
     * @param sesClient AWS SES client
     */
    public EmailForwarder(SesClient sesClient) {
        this.sesClient = sesClient;
    }

    /**
     * Forwards an email to the target address.
     * The original email is parsed, modified with forwarding headers, and sent via SES.
     *
     * @param originalEmailStream InputStream containing the original email in MIME format
     * @param targetAddress recipient email address
     * @param verifiedSender SES-verified sender email address
     * @param bucket S3 bucket name (for error context)
     * @param key S3 object key (for error context)
     * @throws SESDeliveryException if email delivery fails
     */
    public void forwardEmail(InputStream originalEmailStream, String targetAddress,
                            String verifiedSender, String bucket, String key) {
        long startTime = System.currentTimeMillis();

        try {
            logger.info("Processing email for forwarding [target and sender redacted]");

            // 1. Parse the original email
            MimeMessage originalMessage = new MimeMessage(MAIL_SESSION, originalEmailStream);

            // 2. Create the new message
            MimeMessage newMessage = new MimeMessage(MAIL_SESSION);

            // 3. Set Subject (Original Subject) - sanitized to prevent CRLF injection
            String originalSubject = originalMessage.getSubject();
            String sanitizedSubject = originalSubject != null
                ? originalSubject.replaceAll("[\r\n]", "")
                : "(No Subject)";
            String forwardedSubject = "Fwd: " + sanitizedSubject;
            newMessage.setSubject(forwardedSubject);

            // 4. Handle From/Reply-To
            // We must send FROM a verified SES identity.
            newMessage.setFrom(new InternetAddress(verifiedSender, true));

            // Set the original sender as Reply-To
            Address[] originalFrom = originalMessage.getFrom();
            if (originalFrom != null && originalFrom.length > 0) {
                newMessage.setReplyTo(originalFrom);
            }

            // 5. Set Recipient
            newMessage.addRecipient(Message.RecipientType.TO, new InternetAddress(targetAddress, true));

            // 6. Copy Content
            // setDataHandler preserves the entire MIME structure including attachments
            newMessage.setDataHandler(originalMessage.getDataHandler());

            // 7. Send via SES
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream(5 * 1024 * 1024);
            newMessage.writeTo(outputStream);
            byte[] messageBytes = outputStream.toByteArray();

            SdkBytes data = SdkBytes.fromByteArray(messageBytes);
            RawMessage rawMessage = RawMessage.builder().data(data).build();
            SendRawEmailRequest request = SendRawEmailRequest.builder()
                    .rawMessage(rawMessage)
                    .build();

            SendRawEmailResponse response = sesClient.sendRawEmail(request);
            long duration = System.currentTimeMillis() - startTime;

            logger.info("Email forwarded successfully. MessageId: {}, Duration: {}ms",
                    response.messageId(), duration);

            // CloudWatch EMF format for metrics
            logger.info("MONITORING|EmailForwarded|Count=1|Size={}|Duration={}|MessageId={}",
                    messageBytes.length, duration, response.messageId());

        } catch (MessagingException e) {
            logger.error("MIME message processing failed for Bucket: {}, Key: {}", bucket, key, e);
            throw new SESDeliveryException(
                    "Failed to process MIME message: " + e.getMessage(),
                    bucket,
                    key,
                    e
            );
        } catch (IOException e) {
            logger.error("I/O error during email forwarding for Bucket: {}, Key: {}", bucket, key, e);
            throw new SESDeliveryException(
                    "I/O error during email forwarding: " + e.getMessage(),
                    bucket,
                    key,
                    e
            );
        } catch (SesException e) {
            logger.error("SES delivery failed for Bucket: {}, Key: {}, Error: {}",
                    bucket, key, e.awsErrorDetails().errorMessage(), e);
            throw new SESDeliveryException(
                    "SES delivery failed: " + e.awsErrorDetails().errorMessage(),
                    bucket,
                    key,
                    e
            );
        } catch (Exception e) {
            logger.error("Unexpected error forwarding email for Bucket: {}, Key: {}", bucket, key, e);
            throw new SESDeliveryException(
                    "Unexpected error during email forwarding",
                    bucket,
                    key,
                    e
            );
        }
    }
}
