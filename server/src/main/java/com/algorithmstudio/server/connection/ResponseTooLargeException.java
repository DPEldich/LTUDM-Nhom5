package com.algorithmstudio.server.connection;

/**
 * Thrown when serialized response bytes exceed the 16 MiB protocol frame limit (minus wire crypto overhead).
 */
public final class ResponseTooLargeException extends Exception {

    public ResponseTooLargeException(String message) {
        super(message);
    }
}
