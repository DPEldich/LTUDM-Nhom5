package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for PROFILE_UPDATE operation.
 * Allows updating fullName, gender, and dob. Username is immutable.
 */
public final class ProfileUpdateRequestDto implements Serializable {

    private final String fullName;
    private final String gender;
    private final String dob;

    public ProfileUpdateRequestDto(String fullName, String gender, String dob) {
        this.fullName = Objects.requireNonNull(fullName, "fullName không được null.");
        this.gender = gender != null && !gender.isBlank() ? gender.trim() : "Chưa cập nhật";
        this.dob = (dob != null && !dob.isBlank()) ? dob.trim() : null;
    }

    public String getFullName() {
        return fullName;
    }

    public String getGender() {
        return gender;
    }

    public String getDob() {
        return dob;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ProfileUpdateRequestDto that = (ProfileUpdateRequestDto) o;
        return fullName.equals(that.fullName) && gender.equals(that.gender) && Objects.equals(dob, that.dob);
    }

    @Override
    public int hashCode() {
        return Objects.hash(fullName, gender, dob);
    }

    @Override
    public String toString() {
        return "ProfileUpdateRequestDto{fullName='" + fullName + "', gender='" + gender + "', dob='" + dob + "'}";
    }
}
