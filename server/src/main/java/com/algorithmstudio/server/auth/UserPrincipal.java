package com.algorithmstudio.server.auth;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * Server-authenticated user principal bound to a single connection session (PROTOCOL_V1 §1, §6.1).
 *
 * Invariants:
 * 1. Principal is per-connection and can ONLY be set by trusted server authentication handlers.
 * 2. Client-provided user IDs or claims are strictly ignored.
 * 3. Never contains passwords, password hashes, salts, or session tokens.
 */
public final class UserPrincipal implements Serializable {

    private final UUID userId;
    private final String username;

    public UserPrincipal(UUID userId, String username) {
        this.userId = Objects.requireNonNull(userId, "userId cannot be null");
        this.username = Objects.requireNonNull(username, "username cannot be null");
    }

    public UUID getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        UserPrincipal that = (UserPrincipal) o;
        return userId.equals(that.userId) && username.equals(that.username);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, username);
    }

    @Override
    public String toString() {
        return "UserPrincipal[userId=" + userId + ", username=" + username + "]";
    }
}
