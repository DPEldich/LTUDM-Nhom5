package com.algorithmstudio.protocol.crypto;

import com.algorithmstudio.protocol.error.ProtocolException;

/**
 * Exception thrown when cryptographic operations, key verification, or handshake security fails.
 * Designed to ensure sensitive cryptographic material (keys, passwords, raw nonces) is never leaked in messages.
 */
public class CryptoException extends ProtocolException {

    public CryptoException(String message) {
        super(message);
    }

    public CryptoException(String message, Throwable cause) {
        super(message, cause);
    }
}
