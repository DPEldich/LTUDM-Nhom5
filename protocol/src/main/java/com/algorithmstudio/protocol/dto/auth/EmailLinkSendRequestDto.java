package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for EMAIL_LINK_SEND operation.
 * Initiates first-time email linking with current-password reauthentication.
 */
public final class EmailLinkSendRequestDto implements Serializable {

    private final String candidateEmail;
    private final String currentPassword;

    public EmailLinkSendRequestDto(String candidateEmail, String currentPassword) {
        this.candidateEmail = Objects.requireNonNull(candidateEmail, "candidateEmail không được null.");
        this.currentPassword = Objects.requireNonNull(currentPassword, "currentPassword không được null.");
    }

    public String getCandidateEmail() {
        return candidateEmail;
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        EmailLinkSendRequestDto that = (EmailLinkSendRequestDto) o;
        return Objects.equals(candidateEmail, that.candidateEmail) &&
                Objects.equals(currentPassword, that.currentPassword);
    }

    @Override
    public int hashCode() {
        return Objects.hash(candidateEmail, currentPassword);
    }

    @Override
    public String toString() {
        return "EmailLinkSendRequestDto{candidateEmail='[PROTECTED]', currentPassword='[PROTECTED]'}";
    }
}
