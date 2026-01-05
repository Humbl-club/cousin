package com.example.emailforwarder.exception;

/**
 * Exception thrown when email size exceeds SES limits (10MB for raw emails).
 */
public class EmailTooLargeException extends EmailProcessingException {

    private final long emailSize;
    private final long maxSize;

    public EmailTooLargeException(String message, String bucket, String key, long emailSize, long maxSize) {
        super(message, bucket, key);
        this.emailSize = emailSize;
        this.maxSize = maxSize;
    }

    public long getEmailSize() {
        return emailSize;
    }

    public long getMaxSize() {
        return maxSize;
    }
}
