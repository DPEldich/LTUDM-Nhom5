package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for AUTH_LOGIN operation.
 * Security: toString() masks the password to prevent credential leakage in logs.
 */
public final class LoginRequestDto implements Serializable {

    private final String username;
    private final String password;

    public LoginRequestDto(String username, String password) {
        this.username = Objects.requireNonNull(username, "username không được null.");
        this.password = Objects.requireNonNull(password, "password không được null.");
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        LoginRequestDto that = (LoginRequestDto) o;
        return username.equals(that.username) && password.equals(that.password);
    }

    @Override
    public int hashCode() {
        return Objects.hash(username, password);
    }

    @Override
    public String toString() {
        return "LoginRequestDto{username='" + username + "', password='[PROTECTED]'}";
    }
}
