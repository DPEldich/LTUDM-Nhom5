package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for read-only PASSWORD_VERIFY operation.
 * Security: toString() masks current password. Never leaks plaintext credentials.
 */
public final class PasswordVerifyRequestDto implements Serializable {

    private final String currentPassword;

    public PasswordVerifyRequestDto(String currentPassword) {
        this.currentPassword = Objects.requireNonNull(currentPassword, "currentPassword không được null.");
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PasswordVerifyRequestDto that = (PasswordVerifyRequestDto) o;
        return currentPassword.equals(that.currentPassword);
    }

    @Override
    public int hashCode() {
        return Objects.hash(currentPassword);
    }

    @Override
    public String toString() {
        return "PasswordVerifyRequestDto{currentPassword='[PROTECTED]'}";
    }
}
