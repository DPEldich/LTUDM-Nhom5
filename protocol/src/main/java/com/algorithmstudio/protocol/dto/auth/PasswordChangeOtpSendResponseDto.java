package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Response for PASSWORD_CHANGE_OTP_SEND operation.
 */
public final class PasswordChangeOtpSendResponseDto implements Serializable {

    private final boolean success;
    private final String maskedEmail;
    private final int cooldownSeconds;

    public PasswordChangeOtpSendResponseDto(boolean success, String maskedEmail, int cooldownSeconds) {
        this.success = success;
        this.maskedEmail = Objects.requireNonNull(maskedEmail, "maskedEmail không được null.");
        this.cooldownSeconds = cooldownSeconds;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMaskedEmail() {
        return maskedEmail;
    }

    public int getCooldownSeconds() {
        return cooldownSeconds;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PasswordChangeOtpSendResponseDto that = (PasswordChangeOtpSendResponseDto) o;
        return success == that.success &&
                cooldownSeconds == that.cooldownSeconds &&
                Objects.equals(maskedEmail, that.maskedEmail);
    }

    @Override
    public int hashCode() {
        return Objects.hash(success, maskedEmail, cooldownSeconds);
    }

    @Override
    public String toString() {
        return "PasswordChangeOtpSendResponseDto{success=" + success + ", maskedEmail='" + maskedEmail + "', cooldownSeconds=" + cooldownSeconds + "}";
    }
}
