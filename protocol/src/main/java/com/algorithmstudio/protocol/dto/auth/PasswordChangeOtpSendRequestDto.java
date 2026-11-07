package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;

/**
 * Payload for PASSWORD_CHANGE_OTP_SEND operation.
 * Empty payload; sender uses account's linked email address.
 */
public final class PasswordChangeOtpSendRequestDto implements Serializable {

    public PasswordChangeOtpSendRequestDto() {
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PasswordChangeOtpSendRequestDto;
    }

    @Override
    public int hashCode() {
        return PasswordChangeOtpSendRequestDto.class.hashCode();
    }

    @Override
    public String toString() {
        return "PasswordChangeOtpSendRequestDto{}";
    }
}
