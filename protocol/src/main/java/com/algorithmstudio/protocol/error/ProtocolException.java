package com.algorithmstudio.protocol.error;

/**
 * Base exception for all AlgoVisual protocol and transport errors.
 */
public abstract class ProtocolException extends Exception {

    public ProtocolException(String message) {
        super(message);
    }

    public ProtocolException(String message, Throwable cause) {
        super(message, cause);
    }
}
