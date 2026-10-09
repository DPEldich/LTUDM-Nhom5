package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Standard data payload containing a PublicProfileDto, returned by
 * AUTH_REGISTER, AUTH_LOGIN, AUTH_ME, and PROFILE_UPDATE operations.
 */
public final class AuthProfileResponseDto implements Serializable {

    private final PublicProfileDto profile;

    public AuthProfileResponseDto(PublicProfileDto profile) {
        this.profile = Objects.requireNonNull(profile, "profile không được null.");
    }

    public PublicProfileDto getProfile() {
        return profile;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        AuthProfileResponseDto that = (AuthProfileResponseDto) o;
        return profile.equals(that.profile);
    }

    @Override
    public int hashCode() {
        return Objects.hash(profile);
    }

    @Override
    public String toString() {
        return "AuthProfileResponseDto{profile=" + profile + '}';
    }
}
