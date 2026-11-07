package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Response for PASSWORD_CHANGE_OTP_VERIFY operation.
 * Contains short-lived single-use grant token for PASSWORD_CHANGE.
 */
public final class PasswordChangeOtpVerifyResponseDto implements Serializable {

    private final boolean success;
    private final String grant;
    private final int expiresInSeconds;

    public PasswordChangeOtpVerifyResponseDto(boolean success, String grant, int expiresInSeconds) {
        this.success = success;
        this.grant = Objects.requireNonNull(grant, "grant không được null.");
        this.expiresInSeconds = expiresInSeconds;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getGrant() {
        return grant;
    }

    public int getExpiresInSeconds() {
        return expiresInSeconds;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PasswordChangeOtpVerifyResponseDto that = (PasswordChangeOtpVerifyResponseDto) o;
        return success == that.success &&
                expiresInSeconds == that.expiresInSeconds &&
                Objects.equals(grant, that.grant);
    }

    @Override
    public int hashCode() {
        return Objects.hash(success, grant, expiresInSeconds);
    }

    @Override
    public String toString() {
        return "PasswordChangeOtpVerifyResponseDto{success=" + success + ", grant='[PROTECTED]', expiresInSeconds=" + expiresInSeconds + "}";
    }
}
