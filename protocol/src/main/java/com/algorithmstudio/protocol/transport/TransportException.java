package com.algorithmstudio.protocol.transport;

import com.algorithmstudio.protocol.error.ProtocolException;

/**
 * Transport-level exception for network failures, correlation mismatches, and connection drops.
 */
public class TransportException extends ProtocolException {

    public TransportException(String message) {
        super(message);
    }

    public TransportException(String message, Throwable cause) {
        super(message, cause);
    }
}
