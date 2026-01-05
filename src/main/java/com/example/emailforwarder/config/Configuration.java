package com.example.emailforwarder.config;

import com.example.emailforwarder.exception.InvalidEmailException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Configuration manager for email forwarding service.
 * Loads and validates configuration from environment variables at construction time.
 * Thread-safe through immutability.
 */
public class Configuration {

    private static final Logger logger = LoggerFactory.getLogger(Configuration.class);

    // Environment variable names
    private static final String ENV_TARGET_EMAIL = "TARGET_EMAIL";
    private static final String ENV_VERIFIED_SENDER_EMAIL = "VERIFIED_SENDER_EMAIL";
    private static final String ENV_REGION = "AWS_REGION";
    private static final String ENV_MAX_EMAIL_SIZE_MB = "MAX_EMAIL_SIZE_MB";
    private static final String ENV_SES_MAX_RETRIES = "SES_MAX_RETRIES";

    // RFC 5322 simplified email validation pattern
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
        "^[a-zA-Z0-9_+&*-]+(?:\\.[a-zA-Z0-9_+&*-]+)*@(?:[a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,7}$"
    );

    private static final long DEFAULT_MAX_EMAIL_SIZE_MB = 10L;
    private static final int DEFAULT_SES_MAX_RETRIES = 3;

    // Cached configuration values (immutable)
    private final String targetEmail;
    private final String verifiedSenderEmail;
    private final String region;
    private final long maxEmailSizeBytes;
    private final int sesMaxRetries;

    /**
     * Constructs a Configuration instance by loading and validating all
     * configuration values from environment variables.
     *
     * @throws IllegalStateException if required environment variables are not set or invalid
     * @throws InvalidEmailException if email format is invalid
     */
    public Configuration() {
        this(System.getenv());
    }

    /**
     * Constructs a Configuration instance from a provided environment map.
     * Intended for testing and for environments where direct calls to {@link System#getenv()}
     * are undesirable.
     *
     * @param environment environment variables map
     * @throws IllegalStateException if required environment variables are not set or invalid
     * @throws InvalidEmailException if email format is invalid
     */
    public Configuration(Map<String, String> environment) {
        Objects.requireNonNull(environment, "environment");

        logger.info("Initializing configuration");

        this.targetEmail = loadAndValidateEmail(environment, ENV_TARGET_EMAIL, true);
        this.verifiedSenderEmail = loadVerifiedSenderEmail(environment);
        this.region = environment.get(ENV_REGION);
        this.maxEmailSizeBytes = loadMaxEmailSize(environment);
        this.sesMaxRetries = loadSesMaxRetries(environment);

        logger.info("Configuration initialized successfully");
        logger.debug("Region: {}", region != null ? region : "default");
        logger.debug("Max email size: {} bytes", maxEmailSizeBytes);
        logger.debug("SES max retries: {}", sesMaxRetries);
    }

    /**
     * Loads and validates an email address from an environment variable.
     *
     * @param environment environment variables map
     * @param envVar environment variable name
     * @param required whether the environment variable is required
     * @return validated email address or null if not required and not set
     * @throws IllegalStateException if required environment variable is not set
     * @throws InvalidEmailException if email format is invalid
     */
    private String loadAndValidateEmail(Map<String, String> environment, String envVar, boolean required) {
        String email = environment.get(envVar);
        if (email == null || email.isEmpty()) {
            if (required) {
                throw new IllegalStateException("Environment variable " + envVar + " is not set.");
            }
            return null;
        }
        return validateEmail(email, envVar);
    }

    /**
     * Loads the verified sender email address.
     * Falls back to target email if not explicitly configured.
     *
     * @param environment environment variables map
     * @return validated verified sender email address
     * @throws InvalidEmailException if email format is invalid
     */
    private String loadVerifiedSenderEmail(Map<String, String> environment) {
        String email = environment.get(ENV_VERIFIED_SENDER_EMAIL);
        if (email == null || email.isEmpty()) {
            logger.debug("VERIFIED_SENDER_EMAIL not set, using TARGET_EMAIL as fallback");
            return targetEmail; // Fallback to target email for backwards compatibility
        }
        return validateEmail(email, ENV_VERIFIED_SENDER_EMAIL);
    }

    /**
     * Loads the maximum email size from environment variable.
     *
     * @param environment environment variables map
     * @return maximum email size in bytes
     * @throws IllegalStateException if value is invalid
     */
    private long loadMaxEmailSize(Map<String, String> environment) {
        String maxSizeMb = environment.get(ENV_MAX_EMAIL_SIZE_MB);
        if (maxSizeMb == null || maxSizeMb.isEmpty()) {
            return DEFAULT_MAX_EMAIL_SIZE_MB * 1024 * 1024;
        }
        try {
            long sizeMb = Long.parseLong(maxSizeMb);
            if (sizeMb <= 0 || sizeMb > 10) {
                throw new IllegalStateException("MAX_EMAIL_SIZE_MB must be between 1 and 10");
            }
            return sizeMb * 1024 * 1024;
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Invalid MAX_EMAIL_SIZE_MB: must be a valid integer", e);
        }
    }

    /**
     * Loads the SES max retries from environment variable.
     *
     * @param environment environment variables map
     * @return maximum retry attempts
     * @throws IllegalStateException if value is invalid
     */
    private int loadSesMaxRetries(Map<String, String> environment) {
        String maxRetries = environment.get(ENV_SES_MAX_RETRIES);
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
     * Gets the target email address where emails will be forwarded.
     *
     * @return validated target email address
     */
    public String getTargetEmail() {
        return targetEmail;
    }

    /**
     * Gets the verified sender email address for SES.
     *
     * @return validated verified sender email address
     */
    public String getVerifiedSenderEmail() {
        return verifiedSenderEmail;
    }

    /**
     * Gets the AWS region for SDK clients.
     *
     * @return AWS region or null (SDK will use default chain)
     */
    public String getRegion() {
        return region;
    }

    /**
     * Gets the maximum allowed email size in bytes.
     * SES limit is 10MB for raw emails.
     *
     * @return maximum email size in bytes
     */
    public long getMaxEmailSizeBytes() {
        return maxEmailSizeBytes;
    }

    /**
     * Gets the maximum number of retry attempts for SES operations.
     *
     * @return maximum retry attempts
     */
    public int getSesMaxRetries() {
        return sesMaxRetries;
    }

    /**
     * Validates email address format.
     *
     * @param email email address to validate
     * @param source source of the email (for error messages)
     * @return validated email address
     * @throws InvalidEmailException if email format is invalid
     */
    private String validateEmail(String email, String source) {
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new InvalidEmailException(
                "Invalid email format in " + source + ": " + email,
                email
            );
        }
        return email;
    }
}
