package com.example.emailforwarder.handler;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.S3Event;
import com.example.emailforwarder.config.Configuration;
import com.example.emailforwarder.exception.EmailProcessingException;
import com.example.emailforwarder.service.EmailForwarder;
import com.example.emailforwarder.service.S3Fetcher;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.retry.RetryPolicy;
import software.amazon.awssdk.core.retry.backoff.BackoffStrategy;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.ses.SesClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

/**
 * AWS Lambda handler for processing S3 events and forwarding emails via SES.
 * Supports parallel processing of multiple S3 events with comprehensive error handling and metrics.
 */
public class S3EventLambdaHandler implements RequestHandler<S3Event, String> {

    private static final Logger logger = LoggerFactory.getLogger(S3EventLambdaHandler.class);

    private static final String ENV_REGION = "AWS_REGION";
    private static final String ENV_SES_MAX_RETRIES = "SES_MAX_RETRIES";
    private static final int DEFAULT_SES_MAX_RETRIES = 3;

    // Static AWS clients (shared across Lambda invocations)
    private static final S3Client S3_CLIENT = buildS3Client();
    private static final SesClient SES_CLIENT = buildSesClient();

    private final S3Fetcher s3Fetcher;
    private final EmailForwarder emailForwarder;
    private final Configuration config;
    private final ExecutorService executorService;

    /**
     * Default constructor for Lambda runtime.
     * Uses static AWS clients to reduce cold start time.
     */
    public S3EventLambdaHandler() {
        this.config = new Configuration();
        this.s3Fetcher = new S3Fetcher(S3_CLIENT, config.getMaxEmailSizeBytes());
        this.emailForwarder = new EmailForwarder(SES_CLIENT);

        // Thread pool for parallel processing (max 10 concurrent operations)
        this.executorService = Executors.newFixedThreadPool(
                Math.min(10, Runtime.getRuntime().availableProcessors() * 2)
        );

        logger.info("S3EventLambdaHandler initialized successfully");
    }

    /**
     * Constructor for testing with dependency injection.
     *
     * @param s3Fetcher S3 fetcher service
     * @param emailForwarder email forwarding service
     * @param config configuration manager
     */
    public S3EventLambdaHandler(S3Fetcher s3Fetcher, EmailForwarder emailForwarder, Configuration config) {
        this.config = config;
        this.s3Fetcher = s3Fetcher;
        this.emailForwarder = emailForwarder;
        this.executorService = Executors.newFixedThreadPool(
                Math.min(10, Runtime.getRuntime().availableProcessors() * 2)
        );
    }

    /**
     * Builds a static S3 client with region configuration.
     * Called once during class loading to minimize cold start time.
     *
     * @return configured S3Client instance
     */
    private static S3Client buildS3Client() {
        S3Client.Builder builder = S3Client.builder()
                .overrideConfiguration(buildClientOverrideConfiguration());

        String region = getRegionFromEnv();
        if (region != null && !region.isEmpty()) {
            builder.region(Region.of(region));
            logger.info("Configured S3 client with region: {}", region);
        }

        return builder.build();
    }

    /**
     * Builds a static SES client with retry policies and region configuration.
     * Called once during class loading to minimize cold start time.
     *
     * @return configured SesClient instance
     */
    private static SesClient buildSesClient() {
        SesClient.Builder builder = SesClient.builder()
                .overrideConfiguration(buildClientOverrideConfiguration());

        String region = getRegionFromEnv();
        if (region != null && !region.isEmpty()) {
            builder.region(Region.of(region));
            logger.info("Configured SES client with region: {}", region);
        }

        return builder.build();
    }

    private static ClientOverrideConfiguration buildClientOverrideConfiguration() {
        RetryPolicy retryPolicy = RetryPolicy.builder()
                .numRetries(getSesMaxRetriesFromEnv())
                .backoffStrategy(BackoffStrategy.defaultThrottlingStrategy())
                .build();

        return ClientOverrideConfiguration.builder()
                .retryPolicy(retryPolicy)
                .apiCallTimeout(Duration.ofSeconds(30))
                .apiCallAttemptTimeout(Duration.ofSeconds(10))
                .build();
    }

    private static String getRegionFromEnv() {
        return System.getenv(ENV_REGION);
    }

    private static int getSesMaxRetriesFromEnv() {
        String maxRetries = System.getenv(ENV_SES_MAX_RETRIES);
        if (maxRetries == null || maxRetries.isEmpty()) {
            return DEFAULT_SES_MAX_RETRIES;
        }
        try {
            int retries = Integer.parseInt(maxRetries);
            if (retries < 0 || retries > 10) {
                throw new IllegalStateException("SES_MAX_RETRIES must be between 0 and 10");
            }
            return retries;
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Invalid SES_MAX_RETRIES: must be a valid integer", e);
        }
    }

    /**
     * Handles S3 event and processes email forwarding.
     * Processes multiple records in parallel for improved performance.
     *
     * @param s3Event S3 event containing object notifications
     * @param context Lambda execution context
     * @return success message or failure details
     */
    @Override
    public String handleRequest(S3Event s3Event, Context context) {
        long startTime = System.currentTimeMillis();
        int totalRecords = s3Event.getRecords().size();

        logger.info("Received S3 event with {} record(s)", totalRecords);

        List<Future<ProcessingResult>> futures = new ArrayList<>();
        List<ProcessingResult> results = new ArrayList<>();

        try {
            // Submit all records for parallel processing
            for (var record : s3Event.getRecords()) {
                String bucket = record.getS3().getBucket().getName();
                String key = record.getS3().getObject().getUrlDecodedKey();

                // Validate S3 key to prevent path traversal and injection attacks
                if (key == null || key.isEmpty()) {
                    throw new IllegalArgumentException("S3 key cannot be null or empty");
                }
                if (key.contains("..") || key.contains("\0") || key.length() > 1024) {
                    logger.error("Invalid S3 key detected: {}", key);
                    throw new IllegalArgumentException("Invalid S3 key format");
                }

                Future<ProcessingResult> future = executorService.submit(() ->
                        processRecord(bucket, key)
                );
                futures.add(future);
            }

            // Collect results
            for (Future<ProcessingResult> future : futures) {
                try {
                    ProcessingResult result = future.get(60, TimeUnit.SECONDS);
                    results.add(result);
                } catch (TimeoutException e) {
                    logger.error("Processing timeout for record", e);
                    results.add(new ProcessingResult(false, "Processing timeout", null, null));
                } catch (ExecutionException e) {
                    logger.error("Processing execution error", e);
                    results.add(new ProcessingResult(false, "Execution error: " + e.getMessage(), null, null));
                }
            }

            // Analyze results with single-pass loop
            int successCount = 0;
            int failureCount = 0;
            StringBuilder errorDetails = new StringBuilder(256); // Pre-sized

            for (ProcessingResult r : results) {
                if (r.success) {
                    successCount++;
                } else {
                    failureCount++;
                    // Append error without String.format()
                    errorDetails.append('[')
                               .append(r.bucket)
                               .append('/')
                               .append(r.key)
                               .append(": ")
                               .append(r.errorMessage)
                               .append("] ");
                }
            }

            long duration = System.currentTimeMillis() - startTime;

            logger.info("Batch processing complete. Success: {}, Failures: {}, Duration: {}ms",
                    successCount, failureCount, duration);

            // CloudWatch EMF metrics
            logger.info("MONITORING|BatchProcessed|TotalRecords={}|Success={}|Failures={}|Duration={}",
                    totalRecords, successCount, failureCount, duration);

            // If any failures occurred, throw exception to trigger Lambda retry with DLQ
            if (failureCount > 0) {
                String errorMsg = String.format("Failed to process %d of %d records: %s",
                    failureCount, totalRecords, errorDetails.toString());
                logger.error(errorMsg);
                throw new EmailProcessingException(errorMsg, null, null);
            }

            return String.format("Successfully processed %d record(s)", successCount);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.error("Handler interrupted", e);
            throw new EmailProcessingException("Handler interrupted", null, null, e);
        } catch (EmailProcessingException e) {
            throw e; // Re-throw our custom exceptions
        } catch (Exception e) {
            logger.error("Handler execution failed unexpectedly", e);
            throw new EmailProcessingException("Handler execution failed", null, null, e);
        }
    }

    /**
     * Processes a single S3 record.
     *
     * @param bucket S3 bucket name
     * @param key S3 object key
     * @return processing result
     */
    private ProcessingResult processRecord(String bucket, String key) {
        logger.info("Processing S3 Event for Bucket: {}, Key: {}", bucket, key);

        try (InputStream emailStream = s3Fetcher.fetchEmailContent(bucket, key)) {
            String targetEmail = config.getTargetEmail();
            String verifiedSender = config.getVerifiedSenderEmail();

            emailForwarder.forwardEmail(emailStream, targetEmail, verifiedSender, bucket, key);

            logger.info("Successfully processed Bucket: {}, Key: {}", bucket, key);
            return new ProcessingResult(true, null, bucket, key);

        } catch (EmailProcessingException e) {
            logger.error("Failed to process Bucket: {}, Key: {} - {}", bucket, key, e.getMessage(), e);
            return new ProcessingResult(false, e.getMessage(), bucket, key);
        } catch (Exception e) {
            logger.error("Unexpected error processing Bucket: {}, Key: {}", bucket, key, e);
            return new ProcessingResult(false, "Unexpected error: " + e.getMessage(), bucket, key);
        }
    }

    /**
     * Result of processing a single record.
     */
    private static class ProcessingResult {
        final boolean success;
        final String errorMessage;
        final String bucket;
        final String key;

        ProcessingResult(boolean success, String errorMessage, String bucket, String key) {
            this.success = success;
            this.errorMessage = errorMessage;
            this.bucket = bucket;
            this.key = key;
        }
    }
}
