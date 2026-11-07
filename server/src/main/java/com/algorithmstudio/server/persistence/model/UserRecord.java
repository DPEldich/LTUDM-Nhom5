package com.algorithmstudio.server.persistence.model;

import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Plain server record representing a persisted user in PostgreSQL.
 * PROTOCOL_V1 §9.1, OPERATION_SCHEMAS.md.
 *
 * Invariants:
 * 1. Username is ASCII lowercase normalized and immutable once created.
 * 2. Password algorithm/salt/hash stored; never plaintext.
 * 3. toPublicProfileDto() strips all authentication secrets and preserves public profile schema.
 * 4. Verified email is nullable; full email is never exposed in public profile.
 */
public final class UserRecord {

    private final UUID id;
    private final String username;
    private final String passwordAlgo;
    private final int passwordIterations;
    private final String passwordSalt;
    private final String passwordHash;
    private final String fullName;
    private final String gender;
    private final LocalDate dob;
    private final Instant passwordChangedAt;
    private final Instant createdAt;
    private final Instant updatedAt;
    private final String email;

    public UserRecord(
            UUID id,
            String username,
            String passwordAlgo,
            int passwordIterations,
            String passwordSalt,
            String passwordHash,
            String fullName,
            String gender,
            LocalDate dob,
            Instant passwordChangedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
        this(id, username, passwordAlgo, passwordIterations, passwordSalt, passwordHash,
                fullName, gender, dob, passwordChangedAt, createdAt, updatedAt, null);
    }

    public UserRecord(
            UUID id,
            String username,
            String passwordAlgo,
            int passwordIterations,
            String passwordSalt,
            String passwordHash,
            String fullName,
            String gender,
            LocalDate dob,
            Instant passwordChangedAt,
            Instant createdAt,
            Instant updatedAt,
            String email
    ) {
        this.id = id;
        this.username = Objects.requireNonNull(username, "username cannot be null");
        this.passwordAlgo = (passwordAlgo != null && !passwordAlgo.isBlank()) ? passwordAlgo : "PBKDF2WithHmacSHA256";
        this.passwordIterations = passwordIterations > 0 ? passwordIterations : 600000;
        this.passwordSalt = Objects.requireNonNull(passwordSalt, "passwordSalt cannot be null");
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash cannot be null");
        this.fullName = Objects.requireNonNull(fullName, "fullName cannot be null");
        this.gender = (gender != null && !gender.isBlank()) ? gender.trim() : "Chưa cập nhật";
        this.dob = dob;
        this.passwordChangedAt = passwordChangedAt != null ? passwordChangedAt : Instant.now();
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.updatedAt = updatedAt != null ? updatedAt : Instant.now();
        this.email = (email != null && !email.isBlank()) ? email.trim() : null;
    }

    public static UserRecord createNew(
            String username,
            String passwordAlgo,
            int passwordIterations,
            String passwordSalt,
            String passwordHash,
            String fullName,
            String gender,
            LocalDate dob
    ) {
        return new UserRecord(
                null,
                username,
                passwordAlgo,
                passwordIterations,
                passwordSalt,
                passwordHash,
                fullName,
                gender,
                dob,
                Instant.now(),
                Instant.now(),
                Instant.now(),
                null
        );
    }

    public PublicProfileDto toPublicProfileDto() {
        return new PublicProfileDto(
                id != null ? id.toString() : "",
                username,
                fullName,
                gender,
                dob != null ? dob.toString() : null
        );
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordAlgo() {
        return passwordAlgo;
    }

    public int getPasswordIterations() {
        return passwordIterations;
    }

    public String getPasswordSalt() {
        return passwordSalt;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public String getGender() {
        return gender;
    }

    public LocalDate getDob() {
        return dob;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getEmail() {
        return email;
    }

    public boolean hasLinkedEmail() {
        return email != null && !email.isBlank();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        UserRecord that = (UserRecord) o;
        return Objects.equals(id, that.id) && username.equalsIgnoreCase(that.username);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, username.toLowerCase());
    }

    @Override
    public String toString() {
        return "UserRecord[id=" + id + ", username=" + username +
                ", fullName=" + fullName + ", gender=" + gender +
                ", dob=" + dob + ", hasEmail=" + hasLinkedEmail() + ", passwordHash=******]";
    }
}
