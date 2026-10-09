package com.algorithmstudio.server.persistence.repository;

import com.algorithmstudio.server.persistence.model.DatasetLoadEventRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for dataset load events in PostgreSQL.
 * PROTOCOL_V1 §9.3.
 */
public final class DatasetLoadRepository {

    public DatasetLoadEventRecord recordLoadEvent(
            Connection conn,
            UUID datasetId,
            UUID userId,
            String idempotencyKey
    ) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(datasetId, "datasetId cannot be null");
        Objects.requireNonNull(userId, "userId cannot be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey cannot be null");

        String sql = "INSERT INTO dataset_load_events (dataset_id, user_id, idempotency_key, loaded_at) " +
                "VALUES (?, ?, ?, CURRENT_TIMESTAMP) " +
                "RETURNING id, dataset_id, user_id, idempotency_key, loaded_at";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, datasetId);
            ps.setObject(2, userId);
            ps.setString(3, idempotencyKey);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new DatasetLoadEventRecord(
                            rs.getObject("id", UUID.class),
                            rs.getObject("dataset_id", UUID.class),
                            rs.getObject("user_id", UUID.class),
                            rs.getString("idempotency_key"),
                            rs.getTimestamp("loaded_at").toInstant()
                    );
                }
                throw new SQLException("Không thể ghi nhận dataset load event.");
            }
        }
    }

    public boolean hasLoadEvent(
            Connection conn,
            UUID datasetId,
            UUID userId,
            String idempotencyKey
    ) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        if (datasetId == null || userId == null || idempotencyKey == null) {
            return false;
        }

        String sql = "SELECT 1 FROM dataset_load_events " +
                "WHERE dataset_id = ? AND user_id = ? AND idempotency_key = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, datasetId);
            ps.setObject(2, userId);
            ps.setString(3, idempotencyKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public Optional<DatasetLoadEventRecord> findLoadEvent(
            Connection conn,
            UUID datasetId,
            UUID userId,
            String idempotencyKey
    ) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        if (datasetId == null || userId == null || idempotencyKey == null) {
            return Optional.empty();
        }

        String sql = "SELECT id, dataset_id, user_id, idempotency_key, loaded_at " +
                "FROM dataset_load_events " +
                "WHERE dataset_id = ? AND user_id = ? AND idempotency_key = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, datasetId);
            ps.setObject(2, userId);
            ps.setString(3, idempotencyKey);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new DatasetLoadEventRecord(
                            rs.getObject("id", UUID.class),
                            rs.getObject("dataset_id", UUID.class),
                            rs.getObject("user_id", UUID.class),
                            rs.getString("idempotency_key"),
                            rs.getTimestamp("loaded_at").toInstant()
                    ));
                }
                return Optional.empty();
            }
        }
    }
}
