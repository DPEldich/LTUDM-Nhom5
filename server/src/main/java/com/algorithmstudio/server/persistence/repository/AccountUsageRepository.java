package com.algorithmstudio.server.persistence.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * PostgreSQL repository for recording and aggregating user algorithm executions (ACCOUNT-USAGE-01).
 *
 * Invariants:
 * 1. Durable storage with UNIQUE(user_id, run_id) to ensure idempotent deduplication.
 * 2. Completion timestamp stored in UTC (TIMESTAMP WITH TIME ZONE).
 * 3. Daily grouping aggregated by calendar date in Asia/Ho_Chi_Minh timezone.
 * 4. All queries use PreparedStatements with parameter binding.
 */
public final class AccountUsageRepository {

    public boolean recordUsage(Connection conn, UUID userId, UUID runId, String algorithmType, Instant completedAt) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(userId, "userId cannot be null");
        Objects.requireNonNull(runId, "runId cannot be null");
        Objects.requireNonNull(algorithmType, "algorithmType cannot be null");
        Objects.requireNonNull(completedAt, "completedAt cannot be null");

        String sql = "INSERT INTO account_usages (user_id, run_id, algorithm_type, completed_at) " +
                "VALUES (?, ?, ?, ?) " +
                "ON CONFLICT (user_id, run_id) DO NOTHING";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, userId);
            ps.setObject(2, runId);
            ps.setString(3, algorithmType);
            ps.setTimestamp(4, Timestamp.from(completedAt));
            int affected = ps.executeUpdate();
            return affected > 0;
        }
    }

    public Map<LocalDate, Long> getDailyCounts(Connection conn, UUID userId, Instant startUtc, Instant endUtc) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(userId, "userId cannot be null");
        Objects.requireNonNull(startUtc, "startUtc cannot be null");
        Objects.requireNonNull(endUtc, "endUtc cannot be null");

        String sql = "SELECT (completed_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS usage_date, COUNT(*) AS cnt " +
                "FROM account_usages " +
                "WHERE user_id = ? AND completed_at >= ? AND completed_at < ? " +
                "GROUP BY usage_date";

        Map<LocalDate, Long> map = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, userId);
            ps.setTimestamp(2, Timestamp.from(startUtc));
            ps.setTimestamp(3, Timestamp.from(endUtc));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    java.sql.Date d = rs.getDate("usage_date");
                    long count = rs.getLong("cnt");
                    if (d != null) {
                        map.put(d.toLocalDate(), count);
                    }
                }
            }
        }
        return map;
    }
}
