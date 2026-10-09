package com.algorithmstudio.protocol.crypto;

import java.util.Objects;
import java.util.UUID;

/**
 * Strict DTO for SERVER_HELLO (Frame 1) defined in PROTOCOL_V1 §4.1.
 */
public final class ServerHelloDto {

    private final int version;
    private final String sessionId;
    private final String serverNonce;
    private final String serverPublicKeyDer;

    public ServerHelloDto(int version, String sessionId, String serverNonce, String serverPublicKeyDer) {
        this.version = version;
        this.sessionId = Objects.requireNonNull(sessionId, "sessionId cannot be null");
        this.serverNonce = Objects.requireNonNull(serverNonce, "serverNonce cannot be null");
        this.serverPublicKeyDer = Objects.requireNonNull(serverPublicKeyDer, "serverPublicKeyDer cannot be null");
    }

    public int getVersion() {
        return version;
    }

    public String getSessionId() {
        return sessionId;
    }

    public UUID getSessionUuid() {
        return UUID.fromString(sessionId);
    }

    public String getServerNonce() {
        return serverNonce;
    }

    public String getServerPublicKeyDer() {
        return serverPublicKeyDer;
    }

    @Override
    public String toString() {
        return "ServerHelloDto[version=" + version + ", sessionId=" + sessionId + "]";
    }
}
