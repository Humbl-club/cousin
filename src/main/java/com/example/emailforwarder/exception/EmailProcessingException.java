package com.example.emailforwarder.exception;

/**
 * Base exception for email processing errors.
 * Provides context about failures during email forwarding operations.
 */
public class EmailProcessingException extends RuntimeException {

    private final String bucket;
    private final String key;

    public EmailProcessingException(String message, String bucket, String key) {
        super(message);
        this.bucket = bucket;
        this.key = key;
    }

    public EmailProcessingException(String message, String bucket, String key, Throwable cause) {
        super(message, cause);
        this.bucket = bucket;
        this.key = key;
    }

    public String getBucket() {
        return bucket;
    }

    public String getKey() {
        return key;
    }
}
