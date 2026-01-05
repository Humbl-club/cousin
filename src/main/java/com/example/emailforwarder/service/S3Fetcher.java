package com.example.emailforwarder.service;

import com.example.emailforwarder.exception.EmailTooLargeException;
import com.example.emailforwarder.exception.S3FetchException;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;

/**
 * Service responsible for fetching email content from Amazon S3.
 * Validates email size and handles S3-specific errors.
 */
public class S3Fetcher {

    private final S3Client s3Client;
    private final long maxEmailSizeBytes;
    private static final Logger logger = LoggerFactory.getLogger(S3Fetcher.class);

    /**
     * Creates an S3Fetcher with the specified client and size limit.
     *
     * @param s3Client AWS S3 client
     * @param maxEmailSizeBytes maximum allowed email size in bytes
     */
    public S3Fetcher(S3Client s3Client, long maxEmailSizeBytes) {
        this.s3Client = s3Client;
        this.maxEmailSizeBytes = maxEmailSizeBytes;
    }

    /**
     * Fetches email content from S3 and validates size constraints.
     *
     * @param bucket S3 bucket name
     * @param key S3 object key
     * @return InputStream containing the email content
     * @throws S3FetchException if S3 operation fails
     * @throws EmailTooLargeException if email exceeds size limit
     */
    public InputStream fetchEmailContent(String bucket, String key) {
        logger.info("Fetching email from Bucket: {}, Key: {}", bucket, key);

        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .build();

            ResponseInputStream<GetObjectResponse> response = s3Client.getObject(request);
            GetObjectResponse metadata = response.response();

            // Validate email size
            Long contentLength = metadata.contentLength();
            if (contentLength != null && contentLength > maxEmailSizeBytes) {
                response.close(); // Close stream before throwing
                logger.error("Email size {} bytes exceeds limit of {} bytes for Bucket: {}, Key: {}",
                        contentLength, maxEmailSizeBytes, bucket, key);
                throw new EmailTooLargeException(
                        "Email exceeds maximum size limit",
                        bucket,
                        key,
                        contentLength,
                        maxEmailSizeBytes
                );
            }

            logger.debug("Successfully fetched email, size: {} bytes", contentLength);
            return response;

        } catch (S3Exception e) {
            logger.error("S3 operation failed for Bucket: {}, Key: {}, Error: {}",
                    bucket, key, e.awsErrorDetails().errorMessage(), e);
            throw new S3FetchException(
                    "Failed to fetch email from S3: " + e.awsErrorDetails().errorMessage(),
                    bucket,
                    key,
                    e
            );
        } catch (Exception e) {
            logger.error("Unexpected error fetching email from Bucket: {}, Key: {}",
                    bucket, key, e);
            throw new S3FetchException(
                    "Unexpected error fetching email from S3",
                    bucket,
                    key,
                    e
            );
        }
    }
}
