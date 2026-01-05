package com.example.emailforwarder.exception;

/**
 * Exception thrown when SES email delivery fails.
 * Includes throttling, invalid recipients, or SES service errors.
 */
public class SESDeliveryException extends EmailProcessingException {

    public SESDeliveryException(String message, String bucket, String key) {
        super(message, bucket, key);
    }

    public SESDeliveryException(String message, String bucket, String key, Throwable cause) {
        super(message, bucket, key, cause);
    }
}
