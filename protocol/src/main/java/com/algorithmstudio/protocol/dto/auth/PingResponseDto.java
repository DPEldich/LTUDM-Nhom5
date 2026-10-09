package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * Data payload returned by PING operation.
 */
public final class PingResponseDto implements Serializable {

    private final String status;
    private final String serverTime;
    private final int protocolVersion;

    public PingResponseDto(String status, String serverTime, int protocolVersion) {
        this.status = Objects.requireNonNull(status, "status không được null.");
        this.serverTime = Objects.requireNonNull(serverTime, "serverTime không được null.");
        this.protocolVersion = protocolVersion;
    }

    public static PingResponseDto ready() {
        return new PingResponseDto("READY", Instant.now().toString(), 1);
    }

    public String getStatus() {
        return status;
    }

    public String getServerTime() {
        return serverTime;
    }

    public int getProtocolVersion() {
        return protocolVersion;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PingResponseDto that = (PingResponseDto) o;
        return protocolVersion == that.protocolVersion && status.equals(that.status) && serverTime.equals(that.serverTime);
    }

    @Override
    public int hashCode() {
        return Objects.hash(status, serverTime, protocolVersion);
    }

    @Override
    public String toString() {
        return "PingResponseDto{status='" + status + "', serverTime='" + serverTime + "', protocolVersion=" + protocolVersion + '}';
    }
}
