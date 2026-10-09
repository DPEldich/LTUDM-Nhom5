package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;
import java.util.Set;

/**
 * Public profile data transfer object (PROTOCOL_V1 §6, OPERATION_SCHEMAS).
 * CRITICAL SECURITY INVARIANT: Must NEVER contain password, password_hash, or password_salt!
 */
public final class PublicProfileDto implements Serializable {

    public static final Set<String> ALLOWED_GENDERS = Set.of("Nam", "Nữ", "Khác", "Chưa cập nhật");

    private final String userId;
    private final String username;
    private final String fullName;
    private final String gender;
    private final String dob;

    public PublicProfileDto(String userId, String username, String fullName, String gender, String dob) {
        this.userId = Objects.requireNonNull(userId, "userId không được null.");
        this.username = Objects.requireNonNull(username, "username không được null.");
        this.fullName = Objects.requireNonNull(fullName, "fullName không được null.");
        this.gender = gender != null && !gender.isBlank() ? gender.trim() : "Chưa cập nhật";
        this.dob = (dob != null && !dob.isBlank()) ? dob.trim() : null;
    }

    public String getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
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
        PublicProfileDto that = (PublicProfileDto) o;
        return userId.equals(that.userId) && username.equals(that.username) && fullName.equals(that.fullName) && gender.equals(that.gender) && Objects.equals(dob, that.dob);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, username, fullName, gender, dob);
    }

    @Override
    public String toString() {
        return "PublicProfileDto{userId='" + userId + "', username='" + username + "', fullName='" + fullName + "', gender='" + gender + "', dob='" + dob + "'}";
    }
}
