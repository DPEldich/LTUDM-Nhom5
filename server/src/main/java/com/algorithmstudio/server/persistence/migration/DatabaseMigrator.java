package com.algorithmstudio.server.persistence.migration;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.*;
import java.time.Instant;
import java.util.*;

/**
 * Transactional and advisory-lock serialized PostgreSQL database migrator.
 * PROTOCOL_V1 §6.2, BE-05 requirements.
 *
 * Invariants:
 * 1. pg_advisory_lock serializes concurrent migrations.
 * 2. repeat safe: skips already applied migrations.
 * 3. Rejects dirty state and checksum drift.
 * 4. Detects unexpected existing tables rather than silently adopting unmanaged schemas.
 * 5. Script failure rolls back transaction and marks version as dirty.
 * 6. Explicit DML grant on business tables to runtime app role; app role denied DDL and migration_history write.
 * 7. Identifiers are schema-quoted and validated to prevent SQL injection.
 */
public final class DatabaseMigrator {

    public static final long ADVISORY_LOCK_ID = 0x416C676F5669734CL; // "AlgoVisL" in hex

    public record MigrationScript(String version, String description, String resourcePath, String inlineContent) {
        public MigrationScript(String version, String description, String resourcePath) {
            this(version, description, resourcePath, null);
        }
    }

    private static final List<MigrationScript> AVAILABLE_SCRIPTS = List.of(
            new MigrationScript("1", "initial_schema", "db/migration/V1__initial_schema.sql"),
            new MigrationScript("2", "add_user_email", "db/migration/V2__add_user_email.sql"),
            new MigrationScript("3", "add_dataset_stars", "db/migration/V3__add_dataset_stars.sql"),
            new MigrationScript("4", "add_account_usages", "db/migration/V4__add_account_usages.sql")
    );

    public static List<MigrationScript> getAvailableScripts() {
        return AVAILABLE_SCRIPTS;
    }

    public record MigrationStatus(
            String version,
            String description,
            String script,
            String checksum,
            boolean applied,
            Instant installedOn,
            int executionTimeMs,
            boolean success
    ) {}

    public static String quoteIdentifier(String identifier) {
        if (identifier == null || !identifier.matches("^[a-zA-Z_][a-zA-Z0-9_]*$")) {
            throw new IllegalArgumentException("Định danh SQL không hợp lệ hoặc chứa ký tự đặc biệt: " + identifier);
        }
        return "\"" + identifier + "\"";
    }

    public static int migrate(Connection conn, String targetSchema, String appRole) throws SQLException, MigrationException {
        return migrateScripts(conn, targetSchema, appRole, AVAILABLE_SCRIPTS);
    }

    public static int migrateScripts(
            Connection conn,
            String targetSchema,
            String appRole,
            List<MigrationScript> scripts
    ) throws SQLException, MigrationException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(scripts, "scripts cannot be null");
        if (!conn.getAutoCommit()) {
            throw new SQLException("Không thể thực thi migration trên kết nối đang có transaction mở (!autoCommit).");
        }
        String schema = (targetSchema != null && !targetSchema.isBlank()) ? targetSchema.trim() : "public";
        String quotedSchema = quoteIdentifier(schema);

        try (TimeoutContext timeoutCtx = TimeoutContext.apply(conn)) {
            acquireAdvisoryLock(conn);
            try {
                ensureMigrationHistoryTable(conn, quotedSchema);
                Map<String, MigrationRecord> appliedHistory = loadAppliedHistory(conn, quotedSchema);

                if (appliedHistory.isEmpty()) {
                    checkUnexpectedExistingTables(conn, schema);
                }

                int appliedCount = 0;
                for (MigrationScript script : scripts) {
                    String scriptContent = script.inlineContent() != null
                            ? script.inlineContent()
                            : loadScriptContent(script.resourcePath());
                    String calculatedChecksum = calculateChecksum(scriptContent);

                    if (appliedHistory.containsKey(script.version())) {
                        MigrationRecord record = appliedHistory.get(script.version());
                        if (!record.success()) {
                            throw new MigrationException("Migration V" + script.version() + " (" + script.description() +
                                    ") đang ở trạng thái DIRTY do lỗi trước đó. Cần can thiệp khắc phục.");
                        }
                        if (!calculatedChecksum.equalsIgnoreCase(record.checksum())) {
                            throw new MigrationException("Phát hiện CHECKSUM DRIFT cho migration V" + script.version() +
                                    ". Ghi nhận trong CSDL: " + record.checksum() + ", Tính toán thực tế: " + calculatedChecksum);
                        }
                        // Already applied successfully, skip
                        continue;
                    }

                    // Execute new migration in a dedicated transaction
                    executeMigration(conn, quotedSchema, script, scriptContent, calculatedChecksum, appliedHistory.size() + appliedCount + 1);
                    appliedCount++;
                }

                if (appRole != null && !appRole.isBlank()) {
                    grantAppRolePermissions(conn, schema, appRole);
                }

                return appliedCount;
            } finally {
                releaseAdvisoryLock(conn);
            }
        }
    }

    public static List<MigrationStatus> getStatus(Connection conn, String targetSchema) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        if (!conn.getAutoCommit()) {
            throw new SQLException("Không thể kiểm tra trạng thái migration trên kết nối đang có transaction mở (!autoCommit).");
        }
        String schema = (targetSchema != null && !targetSchema.isBlank()) ? targetSchema.trim() : "public";
        String quotedSchema = quoteIdentifier(schema);

        try (TimeoutContext timeoutCtx = TimeoutContext.apply(conn)) {
            ensureMigrationHistoryTable(conn, quotedSchema);
            Map<String, MigrationRecord> appliedHistory = loadAppliedHistory(conn, quotedSchema);

            List<MigrationStatus> statuses = new ArrayList<>();
            for (MigrationScript script : AVAILABLE_SCRIPTS) {
                String scriptContent = script.inlineContent() != null
                        ? script.inlineContent()
                        : loadScriptContent(script.resourcePath());
                String calculatedChecksum = calculateChecksum(scriptContent);

                if (appliedHistory.containsKey(script.version())) {
                    MigrationRecord rec = appliedHistory.get(script.version());
                    statuses.add(new MigrationStatus(
                            script.version(),
                            script.description(),
                            script.resourcePath(),
                            rec.checksum(),
                            true,
                            rec.installedOn(),
                            rec.executionTimeMs(),
                            rec.success()
                    ));
                } else {
                    statuses.add(new MigrationStatus(
                            script.version(),
                            script.description(),
                            script.resourcePath(),
                            calculatedChecksum,
                            false,
                            null,
                            0,
                            false
                    ));
                }
            }
            return statuses;
        }
    }

    private static void checkUnexpectedExistingTables(Connection conn, String schema) throws SQLException, MigrationException {
        String sql = "SELECT table_name FROM information_schema.tables WHERE table_schema = ? AND table_name IN ('users', 'datasets', 'dataset_load_events', 'idempotency_records', 'dataset_stars', 'account_usages')";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, schema);
            try (ResultSet rs = ps.executeQuery()) {
                List<String> existing = new ArrayList<>();
                while (rs.next()) {
                    existing.add(rs.getString(1));
                }
                if (!existing.isEmpty()) {
                    throw new MigrationException("Phát hiện các bảng nghiệp vụ đã tồn tại từ trước mà không có lịch sử migration tương ứng: " + existing + " trong schema '" + schema + "'. Từ chối áp dụng V1.");
                }
            }
        }
    }

    private static void executeMigration(
            Connection conn,
            String quotedSchema,
            MigrationScript script,
            String content,
            String checksum,
            int rank
    ) throws SQLException, MigrationException {
        boolean originalAutoCommit = conn.getAutoCommit();
        conn.setAutoCommit(false);
        long startTime = System.currentTimeMillis();

        try {
            // Set search_path for current transaction
            try (Statement s = conn.createStatement()) {
                s.execute("SET search_path TO " + quotedSchema);
            }

            // Execute script statements
            try (Statement s = conn.createStatement()) {
                s.execute(content);
            }

            int executionTimeMs = (int) (System.currentTimeMillis() - startTime);

            // Insert success record into migration_history
            String sql = "INSERT INTO " + quotedSchema + ".migration_history " +
                    "(installed_rank, version, description, type, script, checksum, installed_by, execution_time_ms, success) " +
                    "VALUES (?, ?, ?, 'SQL', ?, ?, CURRENT_USER, ?, true)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, rank);
                ps.setString(2, script.version());
                ps.setString(3, script.description());
                ps.setString(4, script.resourcePath());
                ps.setString(5, checksum);
                ps.setInt(6, executionTimeMs);
                ps.executeUpdate();
            }

            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            recordDirtyFailure(conn, quotedSchema, script, checksum, rank);
            throw new MigrationException("Thực thi migration V" + script.version() + " thất bại: " + e.getMessage(), e);
        } finally {
            conn.setAutoCommit(originalAutoCommit);
        }
    }

    private static void recordDirtyFailure(
            Connection conn,
            String quotedSchema,
            MigrationScript script,
            String checksum,
            int rank
    ) {
        try {
            boolean orig = conn.getAutoCommit();
            conn.setAutoCommit(true);
            try {
                String sql = "INSERT INTO " + quotedSchema + ".migration_history " +
                        "(installed_rank, version, description, type, script, checksum, installed_by, execution_time_ms, success) " +
                        "VALUES (?, ?, ?, 'SQL', ?, ?, CURRENT_USER, 0, false) " +
                        "ON CONFLICT (version) DO UPDATE SET success = false";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setInt(1, rank);
                    ps.setString(2, script.version());
                    ps.setString(3, script.description());
                    ps.setString(4, script.resourcePath());
                    ps.setString(5, checksum);
                    ps.executeUpdate();
                }
            } finally {
                conn.setAutoCommit(orig);
            }
        } catch (Exception ignored) {
        }
    }

    private static void ensureMigrationHistoryTable(Connection conn, String quotedSchema) throws SQLException {
        String sql = "CREATE TABLE IF NOT EXISTS " + quotedSchema + ".migration_history (" +
                "installed_rank INT NOT NULL, " +
                "version VARCHAR(50) PRIMARY KEY, " +
                "description VARCHAR(200) NOT NULL, " +
                "type VARCHAR(20) NOT NULL, " +
                "script VARCHAR(1000) NOT NULL, " +
                "checksum VARCHAR(64) NOT NULL, " +
                "installed_by VARCHAR(100) NOT NULL, " +
                "installed_on TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                "execution_time_ms INT NOT NULL, " +
                "success BOOLEAN NOT NULL" +
                ")";
        try (Statement s = conn.createStatement()) {
            s.execute(sql);
        }
    }

    private static Map<String, MigrationRecord> loadAppliedHistory(Connection conn, String quotedSchema) throws SQLException {
        Map<String, MigrationRecord> map = new LinkedHashMap<>();
        String sql = "SELECT installed_rank, version, description, type, script, checksum, installed_by, " +
                "installed_on, execution_time_ms, success FROM " + quotedSchema + ".migration_history " +
                "ORDER BY installed_rank ASC";
        try (Statement s = conn.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            while (rs.next()) {
                MigrationRecord rec = new MigrationRecord(
                        rs.getInt("installed_rank"),
                        rs.getString("version"),
                        rs.getString("description"),
                        rs.getString("type"),
                        rs.getString("script"),
                        rs.getString("checksum"),
                        rs.getString("installed_by"),
                        rs.getTimestamp("installed_on").toInstant(),
                        rs.getInt("execution_time_ms"),
                        rs.getBoolean("success")
                );
                map.put(rec.version(), rec);
            }
        }
        return map;
    }

    public static void grantAppRolePermissions(Connection conn, String schema, String appRole) throws SQLException {
        String quotedSchema = quoteIdentifier(schema);
        String quotedRole = quoteIdentifier(appRole);

        try (Statement s = conn.createStatement()) {
            // USAGE on schema
            s.execute("GRANT USAGE ON SCHEMA " + quotedSchema + " TO " + quotedRole);

            // DML only on business tables
            String[] businessTables = {"users", "datasets", "dataset_load_events", "idempotency_records", "dataset_stars", "account_usages"};
            for (String tbl : businessTables) {
                try (PreparedStatement checkPs = conn.prepareStatement(
                        "SELECT 1 FROM information_schema.tables WHERE table_schema = ? AND table_name = ?")) {
                    checkPs.setString(1, schema);
                    checkPs.setString(2, tbl);
                    try (ResultSet rs = checkPs.executeQuery()) {
                        if (rs.next()) {
                            s.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON " +
                                    quotedSchema + "." + quoteIdentifier(tbl) + " TO " + quotedRole);
                        }
                    }
                }
            }
        }
    }

    private static void acquireAdvisoryLock(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT pg_advisory_lock(?)")) {
            ps.setLong(1, ADVISORY_LOCK_ID);
            ps.execute();
        }
    }

    private static void releaseAdvisoryLock(Connection conn) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT pg_advisory_unlock(?)")) {
            ps.setLong(1, ADVISORY_LOCK_ID);
            ps.execute();
        } catch (SQLException ignored) {
        }
    }

    public static String calculateChecksum(String content) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            // Normalize CRLF to LF for deterministic cross-platform checksums
            String normalized = content.replace("\r\n", "\n");
            byte[] digest = md.digest(normalized.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm không khả dụng", e);
        }
    }

    public static String loadScriptContent(String resourcePath) {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        if (cl == null) {
            cl = DatabaseMigrator.class.getClassLoader();
        }
        try (InputStream in = cl.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalStateException("Không tìm thấy tệp migration trên classpath: " + resourcePath);
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            return sb.toString();
        } catch (IOException e) {
            throw new IllegalStateException("Lỗi khi đọc migration script: " + resourcePath, e);
        }
    }

    private static final class TimeoutContext implements AutoCloseable {
        private final Connection conn;
        private final String prevStatementTimeout;
        private final String prevLockTimeout;
        private final boolean modifiedStatementTimeout;
        private final boolean modifiedLockTimeout;

        private TimeoutContext(
                Connection conn,
                String prevStatementTimeout,
                String prevLockTimeout,
                boolean modifiedStatementTimeout,
                boolean modifiedLockTimeout
        ) {
            this.conn = conn;
            this.prevStatementTimeout = prevStatementTimeout;
            this.prevLockTimeout = prevLockTimeout;
            this.modifiedStatementTimeout = modifiedStatementTimeout;
            this.modifiedLockTimeout = modifiedLockTimeout;
        }

        static TimeoutContext apply(Connection conn) throws SQLException {
            String prevStmt = null;
            String prevLock = null;
            boolean modStmt = false;
            boolean modLock = false;

            try (Statement s = conn.createStatement()) {
                try (ResultSet rs = s.executeQuery("SHOW statement_timeout")) {
                    if (rs.next()) prevStmt = rs.getString(1);
                }
                try (ResultSet rs = s.executeQuery("SHOW lock_timeout")) {
                    if (rs.next()) prevLock = rs.getString(1);
                }

                // If unbounded ("0", "0s", "0ms"), set finite defaults for migration (60s statement, 10s lock)
                if (isUnbounded(prevStmt)) {
                    s.execute("SET statement_timeout TO '60000'");
                    modStmt = true;
                }
                if (isUnbounded(prevLock)) {
                    s.execute("SET lock_timeout TO '10000'");
                    modLock = true;
                }
            } catch (SQLException failure) {
                try {
                    new TimeoutContext(conn, prevStmt, prevLock, modStmt, modLock).close();
                } catch (SQLException cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }
                throw failure;
            }

            return new TimeoutContext(conn, prevStmt, prevLock, modStmt, modLock);
        }

        private static boolean isUnbounded(String val) {
            if (val == null || val.isBlank()) return true;
            String v = val.trim();
            return "0".equals(v) || "0ms".equals(v) || "0s".equals(v);
        }

        @Override
        public void close() throws SQLException {
            if (!modifiedStatementTimeout && !modifiedLockTimeout) {
                return;
            }
            try (Statement s = conn.createStatement()) {
                if (modifiedStatementTimeout && prevStatementTimeout != null) {
                    s.execute("SET statement_timeout TO '" + prevStatementTimeout.replace("'", "''") + "'");
                }
                if (modifiedLockTimeout && prevLockTimeout != null) {
                    s.execute("SET lock_timeout TO '" + prevLockTimeout.replace("'", "''") + "'");
                }
            }
        }
    }
}
