package com.algorithmstudio.server.auth;

import java.util.Objects;

/**
 * Immutable container for password hashing artifacts (PROTOCOL_V1 §5.2, §6).
 * Security: toString() strictly masks salt and hash to prevent credential leakage in logs.
 */
public record PasswordHashResult(
        String algorithm,
        int iterations,
        String salt,
        String hash
) {
    public PasswordHashResult {
        Objects.requireNonNull(algorithm, "algorithm cannot be null");
        Objects.requireNonNull(salt, "salt cannot be null");
        Objects.requireNonNull(hash, "hash cannot be null");
        if (iterations <= 0) {
            throw new IllegalArgumentException("iterations must be positive: " + iterations);
        }
    }

    @Override
    public String toString() {
        return "PasswordHashResult[algorithm=" + algorithm + ", iterations=" + iterations + ", salt=[PROTECTED], hash=[PROTECTED]]";
    }
}
