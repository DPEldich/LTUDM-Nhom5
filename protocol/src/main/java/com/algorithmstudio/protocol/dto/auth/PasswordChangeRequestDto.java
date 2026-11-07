package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for PASSWORD_CHANGE operation.
 * Security: toString() masks passwords and authorization grant.
 */
public final class PasswordChangeRequestDto implements Serializable {

    private final String currentPassword;
    private final String newPassword;
    private final String grant;

    public PasswordChangeRequestDto(String currentPassword, String newPassword) {
        this(currentPassword, newPassword, null);
    }

    public PasswordChangeRequestDto(String currentPassword, String newPassword, String grant) {
        this.currentPassword = Objects.requireNonNull(currentPassword, "currentPassword không được null.");
        this.newPassword = Objects.requireNonNull(newPassword, "newPassword không được null.");
        this.grant = grant;
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    public String getNewPassword() {
        return newPassword;
    }

    public String getGrant() {
        return grant;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PasswordChangeRequestDto that = (PasswordChangeRequestDto) o;
        return Objects.equals(currentPassword, that.currentPassword) &&
                Objects.equals(newPassword, that.newPassword) &&
                Objects.equals(grant, that.grant);
    }

    @Override
    public int hashCode() {
        return Objects.hash(currentPassword, newPassword, grant);
    }

    @Override
    public String toString() {
        return "PasswordChangeRequestDto{currentPassword='[PROTECTED]', newPassword='[PROTECTED]', grant='[PROTECTED]'}";
    }
}
