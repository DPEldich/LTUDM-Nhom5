package com.algorithmstudio.server.email;

/**
 * Exception thrown when email delivery fails.
 */
public class EmailException extends Exception {
    public EmailException(String message) {
        super(message);
    }

    public EmailException(String message, Throwable cause) {
        super(message, cause);
    }
}
