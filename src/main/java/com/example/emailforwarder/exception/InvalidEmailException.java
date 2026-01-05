package com.example.emailforwarder.exception;

/**
 * Exception thrown when email validation fails.
 * Indicates invalid email format or malformed MIME content.
 */
public class InvalidEmailException extends RuntimeException {

    private final String invalidEmail;

    public InvalidEmailException(String message, String invalidEmail) {
        super(message);
        this.invalidEmail = invalidEmail;
    }

    public InvalidEmailException(String message, String invalidEmail, Throwable cause) {
        super(message, cause);
        this.invalidEmail = invalidEmail;
    }

    public String getInvalidEmail() {
        return invalidEmail;
    }
}
