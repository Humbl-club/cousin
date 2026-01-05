package com.example.emailforwarder.config;

import com.example.emailforwarder.exception.InvalidEmailException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive test suite for Configuration class.
 * Uses the {@link Configuration#Configuration(Map)} constructor to avoid JVM-dependent reflection hacks.
 */
class ConfigurationTest {

    // ========== Email Validation Tests ==========

    @Test
    @DisplayName("Valid email format - standard")
    void testValidEmailFormat_Standard() {
        Configuration config = new Configuration(env(Map.of("TARGET_EMAIL", "user@example.com")));
        assertEquals("user@example.com", config.getTargetEmail());
    }

    @Test
    @DisplayName("Valid email format - with subdomain")
    void testValidEmailFormat_WithSubdomain() {
        Configuration config = new Configuration(env(Map.of("TARGET_EMAIL", "user@mail.example.com")));
        assertEquals("user@mail.example.com", config.getTargetEmail());
    }

    @Test
    @DisplayName("Valid email format - with plus sign")
    void testValidEmailFormat_WithPlusSign() {
        Configuration config = new Configuration(env(Map.of("TARGET_EMAIL", "user+tag@example.com")));
        assertEquals("user+tag@example.com", config.getTargetEmail());
    }

    @Test
    @DisplayName("Valid email format - with special characters")
    void testValidEmailFormat_WithSpecialChars() {
        Configuration config = new Configuration(env(Map.of("TARGET_EMAIL", "user_name-123@example.com")));
        assertEquals("user_name-123@example.com", config.getTargetEmail());
    }

    @Test
    @DisplayName("Valid email format - with dots in local part")
    void testValidEmailFormat_WithDots() {
        Configuration config = new Configuration(env(Map.of("TARGET_EMAIL", "first.last@example.com")));
        assertEquals("first.last@example.com", config.getTargetEmail());
    }

    @Test
    @DisplayName("Invalid email - missing @ symbol")
    void testInvalidEmail_MissingAt() {
        InvalidEmailException exception = assertThrows(
            InvalidEmailException.class,
            () -> new Configuration(env(Map.of("TARGET_EMAIL", "userexample.com")))
        );
        assertTrue(exception.getMessage().contains("Invalid email format"));
        assertEquals("userexample.com", exception.getInvalidEmail());
    }

    @Test
    @DisplayName("Invalid email - missing domain")
    void testInvalidEmail_MissingDomain() {
        InvalidEmailException exception = assertThrows(
            InvalidEmailException.class,
            () -> new Configuration(env(Map.of("TARGET_EMAIL", "user@")))
        );
        assertEquals("user@", exception.getInvalidEmail());
    }

    @Test
    @DisplayName("Invalid email - missing local part")
    void testInvalidEmail_MissingLocalPart() {
        InvalidEmailException exception = assertThrows(
            InvalidEmailException.class,
            () -> new Configuration(env(Map.of("TARGET_EMAIL", "@example.com")))
        );
        assertEquals("@example.com", exception.getInvalidEmail());
    }

    @Test
    @DisplayName("Invalid email - contains spaces")
    void testInvalidEmail_WithSpaces() {
        assertThrows(
            InvalidEmailException.class,
            () -> new Configuration(env(Map.of("TARGET_EMAIL", "user name@example.com")))
        );
    }

    @Test
    @DisplayName("Invalid email - invalid domain")
    void testInvalidEmail_InvalidDomain() {
        assertThrows(
            InvalidEmailException.class,
            () -> new Configuration(env(Map.of("TARGET_EMAIL", "user@invalid")))
        );
    }

    @Test
    @DisplayName("Invalid email - domain with invalid TLD length")
    void testInvalidEmail_InvalidTLD() {
        assertThrows(
            InvalidEmailException.class,
            () -> new Configuration(env(Map.of("TARGET_EMAIL", "user@example.verylongtld")))
        );
    }

    // ========== TARGET_EMAIL Tests ==========

    @Test
    @DisplayName("TARGET_EMAIL - valid email returns successfully")
    void testTargetEmail_Valid() {
        Configuration config = new Configuration(env(Map.of("TARGET_EMAIL", "target@example.com")));
        assertEquals("target@example.com", config.getTargetEmail());
    }

    @Test
    @DisplayName("TARGET_EMAIL - missing throws IllegalStateException")
    void testTargetEmail_Missing() {
        IllegalStateException exception = assertThrows(
            IllegalStateException.class,
            () -> new Configuration(Map.of())
        );
        assertTrue(exception.getMessage().contains("TARGET_EMAIL"));
        assertTrue(exception.getMessage().contains("not set"));
    }

    @Test
    @DisplayName("TARGET_EMAIL - empty throws IllegalStateException")
    void testTargetEmail_Empty() {
        IllegalStateException exception = assertThrows(
            IllegalStateException.class,
            () -> new Configuration(env(Map.of("TARGET_EMAIL", "")))
        );
        assertTrue(exception.getMessage().contains("TARGET_EMAIL"));
        assertTrue(exception.getMessage().contains("not set"));
    }

    @Test
    @DisplayName("TARGET_EMAIL - invalid format throws InvalidEmailException")
    void testTargetEmail_InvalidFormat() {
        InvalidEmailException exception = assertThrows(
            InvalidEmailException.class,
            () -> new Configuration(env(Map.of("TARGET_EMAIL", "not-an-email")))
        );
        assertTrue(exception.getMessage().contains("TARGET_EMAIL"));
        assertEquals("not-an-email", exception.getInvalidEmail());
    }

    // ========== VERIFIED_SENDER_EMAIL Tests ==========

    @Test
    @DisplayName("VERIFIED_SENDER_EMAIL - valid email returns successfully")
    void testVerifiedSenderEmail_Valid() {
        Configuration config = new Configuration(env(Map.of(
            "VERIFIED_SENDER_EMAIL", "sender@example.com"
        )));
        assertEquals("sender@example.com", config.getVerifiedSenderEmail());
    }

    @Test
    @DisplayName("VERIFIED_SENDER_EMAIL - missing falls back to TARGET_EMAIL")
    void testVerifiedSenderEmail_MissingFallback() {
        Configuration config = new Configuration(baseEnv());
        assertEquals("target@example.com", config.getVerifiedSenderEmail());
    }

    @Test
    @DisplayName("VERIFIED_SENDER_EMAIL - empty falls back to TARGET_EMAIL")
    void testVerifiedSenderEmail_EmptyFallback() {
        Configuration config = new Configuration(env(Map.of("VERIFIED_SENDER_EMAIL", "")));
        assertEquals("target@example.com", config.getVerifiedSenderEmail());
    }

    @Test
    @DisplayName("VERIFIED_SENDER_EMAIL - invalid format throws InvalidEmailException")
    void testVerifiedSenderEmail_InvalidFormat() {
        InvalidEmailException exception = assertThrows(InvalidEmailException.class,
            () -> new Configuration(env(Map.of("VERIFIED_SENDER_EMAIL", "invalid-email")))
        );
        assertTrue(exception.getMessage().contains("VERIFIED_SENDER_EMAIL"));
        assertEquals("invalid-email", exception.getInvalidEmail());
    }

    // ========== MAX_EMAIL_SIZE_MB Tests ==========

    @Test
    @DisplayName("MAX_EMAIL_SIZE_MB - default value is 10MB")
    void testMaxEmailSize_DefaultValue() {
        Configuration config = new Configuration(baseEnv());
        assertEquals(10 * 1024 * 1024, config.getMaxEmailSizeBytes());
    }

    @Test
    @DisplayName("MAX_EMAIL_SIZE_MB - custom value 1MB")
    void testMaxEmailSize_CustomValue1MB() {
        Configuration config = new Configuration(env(Map.of("MAX_EMAIL_SIZE_MB", "1")));
        assertEquals(1 * 1024 * 1024, config.getMaxEmailSizeBytes());
    }

    @Test
    @DisplayName("MAX_EMAIL_SIZE_MB - custom value 5MB")
    void testMaxEmailSize_CustomValue5MB() {
        Configuration config = new Configuration(env(Map.of("MAX_EMAIL_SIZE_MB", "5")));
        assertEquals(5 * 1024 * 1024, config.getMaxEmailSizeBytes());
    }

    @Test
    @DisplayName("MAX_EMAIL_SIZE_MB - maximum value 10MB")
    void testMaxEmailSize_MaxValue10MB() {
        Configuration config = new Configuration(env(Map.of("MAX_EMAIL_SIZE_MB", "10")));
        assertEquals(10 * 1024 * 1024, config.getMaxEmailSizeBytes());
    }

    @Test
    @DisplayName("MAX_EMAIL_SIZE_MB - zero throws IllegalStateException")
    void testMaxEmailSize_ZeroInvalid() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> new Configuration(env(Map.of("MAX_EMAIL_SIZE_MB", "0")))
        );
        assertTrue(exception.getMessage().contains("MAX_EMAIL_SIZE_MB must be between 1 and 10"));
    }

    @Test
    @DisplayName("MAX_EMAIL_SIZE_MB - negative value throws IllegalStateException")
    void testMaxEmailSize_NegativeInvalid() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> new Configuration(env(Map.of("MAX_EMAIL_SIZE_MB", "-1")))
        );
        assertTrue(exception.getMessage().contains("MAX_EMAIL_SIZE_MB must be between 1 and 10"));
    }

    @Test
    @DisplayName("MAX_EMAIL_SIZE_MB - value over 10 throws IllegalStateException")
    void testMaxEmailSize_OverLimitInvalid() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> new Configuration(env(Map.of("MAX_EMAIL_SIZE_MB", "11")))
        );
        assertTrue(exception.getMessage().contains("MAX_EMAIL_SIZE_MB must be between 1 and 10"));
    }

    @Test
    @DisplayName("MAX_EMAIL_SIZE_MB - non-numeric value throws IllegalStateException")
    void testMaxEmailSize_NonNumericInvalid() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> new Configuration(env(Map.of("MAX_EMAIL_SIZE_MB", "abc")))
        );
        assertTrue(exception.getMessage().contains("Invalid MAX_EMAIL_SIZE_MB"));
        assertNotNull(exception.getCause());
        assertTrue(exception.getCause() instanceof NumberFormatException);
    }

    @Test
    @DisplayName("MAX_EMAIL_SIZE_MB - conversion to bytes is correct")
    void testMaxEmailSize_BytesConversion() {
        Configuration config = new Configuration(env(Map.of("MAX_EMAIL_SIZE_MB", "3")));

        // 3 MB = 3 * 1024 * 1024 bytes = 3,145,728 bytes
        assertEquals(3 * 1024 * 1024, config.getMaxEmailSizeBytes());
        assertEquals(3145728, config.getMaxEmailSizeBytes());
    }

    // ========== SES_MAX_RETRIES Tests ==========

    @Test
    @DisplayName("SES_MAX_RETRIES - default value is 3")
    void testSesMaxRetries_DefaultValue() {
        Configuration config = new Configuration(baseEnv());
        assertEquals(3, config.getSesMaxRetries());
    }

    @Test
    @DisplayName("SES_MAX_RETRIES - custom value 0 is valid")
    void testSesMaxRetries_Zero() {
        Configuration config = new Configuration(env(Map.of("SES_MAX_RETRIES", "0")));
        assertEquals(0, config.getSesMaxRetries());
    }

    @Test
    @DisplayName("SES_MAX_RETRIES - custom value 5")
    void testSesMaxRetries_CustomValue5() {
        Configuration config = new Configuration(env(Map.of("SES_MAX_RETRIES", "5")));
        assertEquals(5, config.getSesMaxRetries());
    }

    @Test
    @DisplayName("SES_MAX_RETRIES - maximum value 10")
    void testSesMaxRetries_MaxValue10() {
        Configuration config = new Configuration(env(Map.of("SES_MAX_RETRIES", "10")));
        assertEquals(10, config.getSesMaxRetries());
    }

    @Test
    @DisplayName("SES_MAX_RETRIES - negative value throws IllegalStateException")
    void testSesMaxRetries_NegativeInvalid() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> new Configuration(env(Map.of("SES_MAX_RETRIES", "-1")))
        );
        assertTrue(exception.getMessage().contains("SES_MAX_RETRIES must be between 0 and 10"));
    }

    @Test
    @DisplayName("SES_MAX_RETRIES - value over 10 throws IllegalStateException")
    void testSesMaxRetries_OverLimitInvalid() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> new Configuration(env(Map.of("SES_MAX_RETRIES", "11")))
        );
        assertTrue(exception.getMessage().contains("SES_MAX_RETRIES must be between 0 and 10"));
    }

    @Test
    @DisplayName("SES_MAX_RETRIES - non-numeric value throws IllegalStateException")
    void testSesMaxRetries_NonNumericInvalid() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> new Configuration(env(Map.of("SES_MAX_RETRIES", "invalid")))
        );
        assertTrue(exception.getMessage().contains("Invalid SES_MAX_RETRIES"));
        assertNotNull(exception.getCause());
        assertTrue(exception.getCause() instanceof NumberFormatException);
    }

    // ========== AWS_REGION Tests ==========

    @Test
    @DisplayName("AWS_REGION - null/empty region returns null")
    void testAwsRegion_NullOrEmpty() {
        Configuration config = new Configuration(baseEnv());
        // Region can be null, AWS SDK will use default region chain
        assertNull(config.getRegion());
    }

    @Test
    @DisplayName("AWS_REGION - valid region string returns correctly")
    void testAwsRegion_ValidRegion() {
        Configuration config = new Configuration(env(Map.of("AWS_REGION", "us-east-1")));
        assertEquals("us-east-1", config.getRegion());
    }

    @Test
    @DisplayName("AWS_REGION - another valid region string")
    void testAwsRegion_AnotherValidRegion() {
        Configuration config = new Configuration(env(Map.of("AWS_REGION", "eu-west-1")));
        assertEquals("eu-west-1", config.getRegion());
    }

    // ========== Helper Methods ==========

    private static Map<String, String> baseEnv() {
        return Map.of("TARGET_EMAIL", "target@example.com");
    }

    private static Map<String, String> env(Map<String, String> overrides) {
        HashMap<String, String> merged = new HashMap<>(baseEnv());
        merged.putAll(overrides);
        return merged;
    }
}
