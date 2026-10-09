package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for PASSWORD_CHANGE operation.
 * Security: toString() masks both current and new passwords.
 */
public final class PasswordChangeRequestDto implements Serializable {

    private final String currentPassword;
    private final String newPassword;

    public PasswordChangeRequestDto(String currentPassword, String newPassword) {
        this.currentPassword = Objects.requireNonNull(currentPassword, "currentPassword không được null.");
        this.newPassword = Objects.requireNonNull(newPassword, "newPassword không được null.");
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    public String getNewPassword() {
        return newPassword;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PasswordChangeRequestDto that = (PasswordChangeRequestDto) o;
        return currentPassword.equals(that.currentPassword) && newPassword.equals(that.newPassword);
    }

    @Override
    public int hashCode() {
        return Objects.hash(currentPassword, newPassword);
    }

    @Override
    public String toString() {
        return "PasswordChangeRequestDto{currentPassword='[PROTECTED]', newPassword='[PROTECTED]'}";
    }
}
