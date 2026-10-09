package com.algorithmstudio.server.persistence.repository;

import com.algorithmstudio.server.persistence.model.IdempotencyRecord;

import java.sql.*;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for idempotency records in PostgreSQL.
 * PROTOCOL_V1 §8.2, §9.4.
 *
 * Invariants:
 * 1. user_id + operation + idempotency_key unique constraint.
 * 2. cleanupExpired only removes expired idempotency records; NEVER touches datasets or users.
 */
public final class IdempotencyRepository {

    public Optional<IdempotencyRecord> find(
            Connection conn,
            UUID userId,
            String operation,
            String idempotencyKey
    ) throws SQLException {
        return findInternal(conn, userId, operation, idempotencyKey, false);
    }

    public Optional<IdempotencyRecord> findForUpdate(
            Connection conn,
            UUID userId,
            String operation,
            String idempotencyKey
    ) throws SQLException {
        return findInternal(conn, userId, operation, idempotencyKey, true);
    }

    private Optional<IdempotencyRecord> findInternal(
            Connection conn,
            UUID userId,
            String operation,
            String idempotencyKey,
            boolean forUpdate
    ) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        if (userId == null || operation == null || idempotencyKey == null) {
            return Optional.empty();
        }

        String sql = "SELECT id, user_id, operation, idempotency_key, payload_digest, response_payload::text, " +
                "status_code, created_at, expires_at " +
                "FROM idempotency_records " +
                "WHERE user_id = ? AND operation = ? AND idempotency_key = ?" +
                (forUpdate ? " FOR UPDATE" : "");

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, userId);
            ps.setString(2, operation);
            ps.setString(3, idempotencyKey);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRecord(rs));
                }
                return Optional.empty();
            }
        }
    }

    public IdempotencyRecord record(Connection conn, IdempotencyRecord record) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(record, "record cannot be null");

        String sql = "INSERT INTO idempotency_records (user_id, operation, idempotency_key, payload_digest, " +
                "response_payload, status_code, created_at, expires_at) " +
                "VALUES (?, ?, ?, ?, ?::jsonb, ?, ?, ?) " +
                "RETURNING id, user_id, operation, idempotency_key, payload_digest, response_payload::text, " +
                "status_code, created_at, expires_at";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, record.getUserId());
            ps.setString(2, record.getOperation());
            ps.setString(3, record.getIdempotencyKey());
            ps.setString(4, record.getPayloadDigest());
            ps.setString(5, record.getResponsePayload());
            ps.setString(6, record.getStatusCode());
            ps.setTimestamp(7, Timestamp.from(record.getCreatedAt()));
            ps.setTimestamp(8, Timestamp.from(record.getExpiresAt()));

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRecord(rs);
                }
                throw new SQLException("Thêm bản ghi idempotency thất bại: không có bản ghi trả về.");
            }
        }
    }

    public int cleanupExpired(Connection conn, Instant before) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Instant threshold = before != null ? before : Instant.now();

        String sql = "DELETE FROM idempotency_records WHERE expires_at < ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.from(threshold));
            return ps.executeUpdate();
        }
    }

    private IdempotencyRecord mapRecord(ResultSet rs) throws SQLException {
        return new IdempotencyRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getString("operation"),
                rs.getString("idempotency_key"),
                rs.getString("payload_digest"),
                rs.getString("response_payload"),
                rs.getString("status_code"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("expires_at").toInstant()
        );
    }
}
