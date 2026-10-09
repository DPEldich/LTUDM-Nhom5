package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for AUTH_REGISTER operation.
 * Security: toString() masks the password to prevent accidental logging.
 */
public final class RegisterRequestDto implements Serializable {

    private final String username;
    private final String password;
    private final String fullName;
    private final String gender;
    private final String dob;

    public RegisterRequestDto(String username, String password, String fullName, String gender, String dob) {
        this.username = Objects.requireNonNull(username, "username không được null.");
        this.password = Objects.requireNonNull(password, "password không được null.");
        this.fullName = Objects.requireNonNull(fullName, "fullName không được null.");
        this.gender = gender != null && !gender.isBlank() ? gender.trim() : "Chưa cập nhật";
        this.dob = (dob != null && !dob.isBlank()) ? dob.trim() : null;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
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
        RegisterRequestDto that = (RegisterRequestDto) o;
        return username.equals(that.username) && password.equals(that.password) && fullName.equals(that.fullName) && gender.equals(that.gender) && Objects.equals(dob, that.dob);
    }

    @Override
    public int hashCode() {
        return Objects.hash(username, password, fullName, gender, dob);
    }

    @Override
    public String toString() {
        return "RegisterRequestDto{username='" + username + "', password='[PROTECTED]', fullName='" + fullName + "', gender='" + gender + "', dob='" + dob + "'}";
    }
}
