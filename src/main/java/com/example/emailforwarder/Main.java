package com.example.emailforwarder;

import com.example.emailforwarder.config.Configuration;
import com.example.emailforwarder.service.EmailForwarder;
import com.example.emailforwarder.service.S3Fetcher;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.ses.SesClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;

/**
 * Command-line entry point for manual email forwarding.
 * Usage: java -jar s3-email-forwarder.jar <bucket> <key>
 */
public class Main {

    private static final Logger logger = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        if (args.length < 2) {
            System.err.println("Usage: java -jar s3-email-forwarder.jar <bucket> <key>");
            System.err.println("\nEnvironment variables required:");
            System.err.println("  TARGET_EMAIL          - Email address to forward to");
            System.err.println("  VERIFIED_SENDER_EMAIL - SES verified sender (optional, defaults to TARGET_EMAIL)");
            System.err.println("  AWS_REGION            - AWS region (optional)");
            System.err.println("  MAX_EMAIL_SIZE_MB     - Max email size in MB (optional, default 10)");
            System.exit(1);
        }

        String bucket = args[0];
        String key = args[1];

        try {
            // Initialize Configuration
            Configuration config = new Configuration();
            logger.info("Configuration loaded successfully");

            // Build AWS clients with region
            S3Client.Builder s3Builder = S3Client.builder();
            SesClient.Builder sesBuilder = SesClient.builder();

            String region = config.getRegion();
            if (region != null && !region.isEmpty()) {
                Region awsRegion = Region.of(region);
                s3Builder.region(awsRegion);
                sesBuilder.region(awsRegion);
                logger.info("Using AWS region: {}", region);
            }

            S3Client s3Client = s3Builder.build();
            SesClient sesClient = sesBuilder.build();

            // Initialize Services
            S3Fetcher fetcher = new S3Fetcher(s3Client, config.getMaxEmailSizeBytes());
            EmailForwarder forwarder = new EmailForwarder(sesClient);

            logger.info("Starting manual email forward");
            logger.info("Bucket: {}", bucket);
            logger.info("Key: {}", key);
            logger.info("Target: {}", config.getTargetEmail());

            try (InputStream emailStream = fetcher.fetchEmailContent(bucket, key)) {
                String targetEmail = config.getTargetEmail();
                String verifiedSender = config.getVerifiedSenderEmail();

                forwarder.forwardEmail(emailStream, targetEmail, verifiedSender, bucket, key);
                logger.info("Email forwarding completed successfully");
                System.out.println("SUCCESS: Email forwarded to " + targetEmail);
            }

        } catch (Exception e) {
            logger.error("Email forwarding failed", e);
            System.err.println("ERROR: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
}
