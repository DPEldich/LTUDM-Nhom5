package com.algorithmstudio.server.persistence.repository;

import com.algorithmstudio.server.persistence.model.UserRecord;

import java.sql.*;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for user accounts in PostgreSQL.
 * PROTOCOL_V1 §9.1, OPERATION_SCHEMAS.md, AV-PASSWORD-EMAIL-OTP.
 *
 * Invariants:
 * 1. All queries use PreparedStatements; no SQL injection.
 * 2. Username lookup is case-insensitive (LOWER(username)).
 * 3. Linking email is atomic set-if-null: UPDATE ... WHERE id = ? AND email IS NULL.
 * 4. Username is immutable; updateProfile only updates fullName, gender, dob.
 * 5. Stored hashes are accepted as-is; password hashing business logic deferred to BE-06.
 */
public final class UserRepository {

    public UserRecord create(Connection conn, UserRecord user) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(user, "user cannot be null");

        String sql = "INSERT INTO users (username, password_algo, password_iterations, password_salt, password_hash, " +
                "full_name, gender, dob, password_changed_at, created_at, updated_at, email) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                "RETURNING id, username, password_algo, password_iterations, password_salt, password_hash, " +
                "full_name, gender, dob, password_changed_at, created_at, updated_at, email";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, user.getUsername());
            ps.setString(2, user.getPasswordAlgo());
            ps.setInt(3, user.getPasswordIterations());
            ps.setString(4, user.getPasswordSalt());
            ps.setString(5, user.getPasswordHash());
            ps.setString(6, user.getFullName());
            ps.setString(7, user.getGender());
            if (user.getDob() != null) {
                ps.setDate(8, Date.valueOf(user.getDob()));
            } else {
                ps.setNull(8, Types.DATE);
            }
            ps.setTimestamp(9, Timestamp.from(user.getPasswordChangedAt()));
            ps.setTimestamp(10, Timestamp.from(user.getCreatedAt()));
            ps.setTimestamp(11, Timestamp.from(user.getUpdatedAt()));
            if (user.getEmail() != null) {
                ps.setString(12, user.getEmail().trim());
            } else {
                ps.setNull(12, Types.VARCHAR);
            }

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapUser(rs);
                }
                throw new SQLException("Thêm người dùng thất bại: không có bản ghi trả về.");
            }
        }
    }

    public Optional<UserRecord> findById(Connection conn, UUID id) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        if (id == null) return Optional.empty();

        String sql = "SELECT id, username, password_algo, password_iterations, password_salt, password_hash, " +
                "full_name, gender, dob, password_changed_at, created_at, updated_at, email " +
                "FROM users WHERE id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapUser(rs));
                }
                return Optional.empty();
            }
        }
    }

    public Optional<UserRecord> findByIdForUpdate(Connection conn, UUID id) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        if (id == null) return Optional.empty();

        String sql = "SELECT id, username, password_algo, password_iterations, password_salt, password_hash, " +
                "full_name, gender, dob, password_changed_at, created_at, updated_at, email " +
                "FROM users WHERE id = ? FOR UPDATE";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapUser(rs));
                }
                return Optional.empty();
            }
        }
    }

    public Optional<UserRecord> findByUsername(Connection conn, String username) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        if (username == null || username.isBlank()) return Optional.empty();

        String sql = "SELECT id, username, password_algo, password_iterations, password_salt, password_hash, " +
                "full_name, gender, dob, password_changed_at, created_at, updated_at, email " +
                "FROM users WHERE LOWER(username) = LOWER(?)";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapUser(rs));
                }
                return Optional.empty();
            }
        }
    }

    public boolean linkEmailIfNull(Connection conn, UUID id, String email) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(id, "id cannot be null");
        Objects.requireNonNull(email, "email cannot be null");

        String sql = "UPDATE users SET email = ?, updated_at = CURRENT_TIMESTAMP " +
                "WHERE id = ? AND email IS NULL";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email.trim());
            ps.setObject(2, id);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateProfile(Connection conn, UUID id, String fullName, String gender, LocalDate dob) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(id, "id cannot be null");
        Objects.requireNonNull(fullName, "fullName cannot be null");

        String sql = "UPDATE users SET full_name = ?, gender = ?, dob = ?, updated_at = CURRENT_TIMESTAMP " +
                "WHERE id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, fullName.trim());
            ps.setString(2, (gender != null && !gender.isBlank()) ? gender.trim() : "Chưa cập nhật");
            if (dob != null) {
                ps.setDate(3, Date.valueOf(dob));
            } else {
                ps.setNull(3, Types.DATE);
            }
            ps.setObject(4, id);

            return ps.executeUpdate() > 0;
        }
    }

    public boolean updatePasswordHash(
            Connection conn,
            UUID id,
            String algo,
            int iterations,
            String salt,
            String hash
    ) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(id, "id cannot be null");
        Objects.requireNonNull(salt, "salt cannot be null");
        Objects.requireNonNull(hash, "hash cannot be null");

        String sql = "UPDATE users SET password_algo = ?, password_iterations = ?, password_salt = ?, " +
                "password_hash = ?, password_changed_at = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP " +
                "WHERE id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, (algo != null && !algo.isBlank()) ? algo : "PBKDF2WithHmacSHA256");
            ps.setInt(2, iterations > 0 ? iterations : 600000);
            ps.setString(3, salt);
            ps.setString(4, hash);
            ps.setObject(5, id);

            return ps.executeUpdate() > 0;
        }
    }

    private UserRecord mapUser(ResultSet rs) throws SQLException {
        Date dobDate = rs.getDate("dob");
        LocalDate dob = dobDate != null ? dobDate.toLocalDate() : null;

        return new UserRecord(
                rs.getObject("id", UUID.class),
                rs.getString("username"),
                rs.getString("password_algo"),
                rs.getInt("password_iterations"),
                rs.getString("password_salt"),
                rs.getString("password_hash"),
                rs.getString("full_name"),
                rs.getString("gender"),
                dob,
                rs.getTimestamp("password_changed_at").toInstant(),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getString("email")
        );
    }
}
