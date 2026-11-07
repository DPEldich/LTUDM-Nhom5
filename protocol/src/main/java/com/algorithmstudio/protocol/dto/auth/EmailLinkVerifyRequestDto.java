package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for EMAIL_LINK_VERIFY operation.
 */
public final class EmailLinkVerifyRequestDto implements Serializable {

    private final String code;

    public EmailLinkVerifyRequestDto(String code) {
        this.code = Objects.requireNonNull(code, "code không được null.");
    }

    public String getCode() {
        return code;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        EmailLinkVerifyRequestDto that = (EmailLinkVerifyRequestDto) o;
        return Objects.equals(code, that.code);
    }

    @Override
    public int hashCode() {
        return Objects.hash(code);
    }

    @Override
    public String toString() {
        return "EmailLinkVerifyRequestDto{code='[PROTECTED]'}";
    }
}
