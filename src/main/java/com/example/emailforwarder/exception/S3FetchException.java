package com.example.emailforwarder.exception;

/**
 * Exception thrown when S3 object retrieval fails.
 * Indicates issues like access denied, object not found, or network failures.
 */
public class S3FetchException extends EmailProcessingException {

    public S3FetchException(String message, String bucket, String key) {
        super(message, bucket, key);
    }

    public S3FetchException(String message, String bucket, String key, Throwable cause) {
        super(message, bucket, key, cause);
    }
}
