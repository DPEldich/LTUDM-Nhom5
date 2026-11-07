package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Response for EMAIL_LINK_VERIFY operation.
 */
public final class EmailLinkVerifyResponseDto implements Serializable {

    private final boolean success;
    private final String maskedEmail;

    public EmailLinkVerifyResponseDto(boolean success, String maskedEmail) {
        this.success = success;
        this.maskedEmail = Objects.requireNonNull(maskedEmail, "maskedEmail không được null.");
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMaskedEmail() {
        return maskedEmail;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        EmailLinkVerifyResponseDto that = (EmailLinkVerifyResponseDto) o;
        return success == that.success && Objects.equals(maskedEmail, that.maskedEmail);
    }

    @Override
    public int hashCode() {
        return Objects.hash(success, maskedEmail);
    }

    @Override
    public String toString() {
        return "EmailLinkVerifyResponseDto{success=" + success + ", maskedEmail='" + maskedEmail + "'}";
    }
}
