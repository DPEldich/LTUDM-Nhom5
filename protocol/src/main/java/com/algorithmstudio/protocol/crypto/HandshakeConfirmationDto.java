package com.algorithmstudio.protocol.crypto;

import java.util.Objects;

/**
 * Strict DTO for SERVER_FINISHED (Frame 3) and CLIENT_ACK (Frame 4) confirmations (PROTOCOL_V1 §4.2).
 */
public final class HandshakeConfirmationDto {

    private final String status;
    private final String verifyData;

    public HandshakeConfirmationDto(String status, String verifyData) {
        this.status = Objects.requireNonNull(status, "status cannot be null");
        this.verifyData = Objects.requireNonNull(verifyData, "verifyData cannot be null");
    }

    public String getStatus() {
        return status;
    }

    public String getVerifyData() {
        return verifyData;
    }

    @Override
    public String toString() {
        return "HandshakeConfirmationDto[status=" + status + "]";
    }
}
