package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;

/**
 * Payload for PING operation (empty JSON object {}).
 */
public final class PingRequestDto implements Serializable {

    public PingRequestDto() {}

    @Override
    public boolean equals(Object obj) {
        return obj instanceof PingRequestDto;
    }

    @Override
    public int hashCode() {
        return PingRequestDto.class.hashCode();
    }

    @Override
    public String toString() {
        return "PingRequestDto{}";
    }
}
