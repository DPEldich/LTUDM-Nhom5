package com.algorithmstudio.server.persistence;

import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.model.UserRecord;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.persistence.repository.*;
import org.junit.jupiter.api.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class OwnerPersistenceIntegrationTest {
    static Connection admin;
    static DatabaseConnectionPool pool;
    static String schema;
    static UUID user;
    static DatasetRepository datasets = new DatasetRepository();
    static DatasetLoadService service;
    static Path config(String name) {
        Path path = Paths.get("config", name);
        return Files.exists(path) ? path : Paths.get("..", "config", name);
    }
    @BeforeAll static void setup() throws Exception {
        var migration = DatabaseConfig.loadMigrationConfig(config("migration.properties"));
        var app = DatabaseConfig.loadServerConfig(config("server.properties"));
        char[] password = migration.getPassword();
        try { admin = DriverManager.getConnection(migration.toJdbcUrl(), migration.getUser(), new String(password)); }
        finally { Arrays.fill(password, '\0'); }
        schema = "owner_be05_" + UUID.randomUUID().toString().replace("-", "");
        try (var statement = admin.createStatement()) { statement.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(schema)); }
        DatabaseMigrator.migrate(admin, schema, app.getUser());
        pool = new DatabaseConnectionPool(app.withSchema(schema).withPoolSize(1, 3));
        service = new DatasetLoadService(pool, datasets, new DatasetLoadRepository(), new IdempotencyRepository());
        try (var connection = pool.getConnection()) {
            user = new UserRepository().create(connection, UserRecord.createNew("owner_user", "PBKDF2WithHmacSHA256", 600000,
                    "fixture_salt", "fixture_hash", "Owner fixture", "Chưa cập nhật", null)).getId();
        }
    }
    @AfterAll static void cleanup() throws Exception {
        if (pool != null) pool.close();
        if (admin != null) {
            try {
                if (!admin.getAutoCommit()) { admin.rollback(); admin.setAutoCommit(true); }
                if (schema != null) try (var statement = admin.createStatement()) {
                    statement.execute("DROP SCHEMA " + DatabaseMigrator.quoteIdentifier(schema) + " CASCADE");
                }
            } finally { admin.close(); }
        }
    }
    static UUID dataset() throws Exception {
        try (var connection = pool.getConnection()) {
            return datasets.create(connection, user, "CPU", "Owner fixture", "", "PUBLIC", "[]", "{}").getId();
        }
    }
    @Test void migrationCannotCommitCallersOpenTransaction() throws Exception {
        admin.setAutoCommit(false);
        try {
            var scripts = List.of(
                    new DatabaseMigrator.MigrationScript("1", "initial_schema", "db/migration/V1__initial_schema.sql"),
                    new DatabaseMigrator.MigrationScript("2", "owner_transaction", "owner_inline.sql",
                            "CREATE TABLE owner_transaction_probe (id INT)"));
            assertThrows(SQLException.class,
                    () -> DatabaseMigrator.migrateScripts(admin, schema, null, scripts),
                    "Migrator must reject a caller-owned transaction before any commit or migration");
            assertFalse(admin.getAutoCommit());
        } finally {
            admin.rollback();
            admin.setAutoCommit(true);
        }
    }
    @Test void fractionalCachedVersionCannotBeTruncatedIntoOriginalSnapshot() throws Exception {
        UUID id = dataset(); String key = UUID.randomUUID().toString(); String digest = "c".repeat(64);
        service.loadDataset(user, id, key, digest);
        try (var connection = pool.getConnection(); var statement = connection.prepareStatement(
                "UPDATE idempotency_records SET response_payload=jsonb_set(response_payload, '{version}', '1.5'::jsonb) WHERE user_id=? AND operation='DATASET_LOAD' AND idempotency_key=?")) {
            statement.setObject(1, user); statement.setString(2, key);
            assertEquals(1, statement.executeUpdate());
        }
        assertThrows(IllegalStateException.class, () -> service.loadDataset(user, id, key, digest),
                "A fractional cached version is corrupt; replay must not silently truncate it");
    }
    @Test void cachedIntegerRangesAndExactBoundariesAreEnforced() throws Exception {
        UUID id = dataset(); String key = UUID.randomUUID().toString(); String digest = "d".repeat(64);
        service.loadDataset(user, id, key, digest);
        try (var connection = pool.getConnection(); var statement = connection.prepareStatement(
                "UPDATE idempotency_records SET response_payload=jsonb_set(jsonb_set(response_payload, '{version}', ?::jsonb), '{usageCount}', ?::jsonb) WHERE user_id=? AND operation='DATASET_LOAD' AND idempotency_key=?")) {
            statement.setObject(3, user); statement.setString(4, key);
            String[][] invalid = {
                    {"2147483648", "0"}, {"18446744073709551617", "0"},
                    {"0", "0"}, {"1", "0.5"}, {"1", "9223372036854775808"},
                    {"1", "18446744073709551616"}, {"1", "-1"}, {"\"1\"", "0"}};
            for (String[] values : invalid) {
                statement.setString(1, values[0]); statement.setString(2, values[1]);
                assertEquals(1, statement.executeUpdate());
                assertThrows(IllegalStateException.class, () -> service.loadDataset(user, id, key, digest),
                        "Invalid cached integer fields must fail closed: " + Arrays.toString(values));
            }
            statement.setString(1, "2147483647.0"); statement.setString(2, "9223372036854775807");
            assertEquals(1, statement.executeUpdate());
            var replay = service.loadDataset(user, id, key, digest);
            assertEquals(Integer.MAX_VALUE, replay.getVersion());
            assertEquals(Long.MAX_VALUE, replay.getUsageCount());
        }
    }
    @Test void replayPreservesOriginalTimestamps() throws Exception {
        UUID id = dataset(); String key = UUID.randomUUID().toString(); String digest = "a".repeat(64);
        var original = service.loadDataset(user, id, key, digest);
        var replay = service.loadDataset(user, id, key, digest);
        assertNotNull(original.getCreatedAt());
        assertEquals(original.getCreatedAt(), replay.getCreatedAt(), "Cached replay must preserve original createdAt");
        assertEquals(original.getUpdatedAt(), replay.getUpdatedAt(), "Cached replay must preserve original updatedAt");
    }
    @Test void simultaneousFirstLoadsBothReplayOneCommittedResult() throws Exception {
        UUID id = dataset(); String key = UUID.randomUUID().toString(); String digest = "b".repeat(64);
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            admin.setAutoCommit(false);
            try (var statement = admin.prepareStatement("SELECT id FROM " + DatabaseMigrator.quoteIdentifier(schema) + ".datasets WHERE id=? FOR UPDATE")) {
                statement.setObject(1, id);
                try (var result = statement.executeQuery()) { assertTrue(result.next()); }
            }
            var first = executor.submit(() -> { start.await(); return service.loadDataset(user, id, key, digest); });
            var second = executor.submit(() -> { start.await(); return service.loadDataset(user, id, key, digest); });
            start.countDown();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            int blocked = 0;
            while (blocked < 2 && System.nanoTime() < deadline) {
                try (var statement = admin.createStatement()) { statement.execute("SELECT pg_stat_clear_snapshot()"); }
                try (var statement = admin.createStatement(); var result = statement.executeQuery(
                        "SELECT count(*) FROM pg_locks WHERE NOT granted AND pid IN (SELECT pid FROM pg_stat_activity WHERE usename='algovisual_app')")) {
                    result.next(); blocked = result.getInt(1);
                }
                if (blocked < 2) Thread.sleep(10);
            }
            assertTrue(blocked >= 2, "Both first attempts must overlap while dataset row is locked");
            admin.commit(); admin.setAutoCommit(true);
            assertEquals(1, first.get(5, TimeUnit.SECONDS).getUsageCount());
            assertEquals(1, second.get(5, TimeUnit.SECONDS).getUsageCount());
            try (var connection = pool.getConnection()) { assertEquals(1, datasets.findById(connection, id).orElseThrow().getUsageCount()); }
        } finally {
            if (!admin.getAutoCommit()) { admin.rollback(); admin.setAutoCommit(true); }
            executor.shutdown();
            if (!executor.awaitTermination(6, TimeUnit.SECONDS)) executor.shutdownNow();
        }
    }
    @Test void expiredRecordCannotReplayWithoutCleanupJob() throws Exception {
        UUID id = dataset(); String key = UUID.randomUUID().toString(); String digest = "c".repeat(64);
        service.loadDataset(user, id, key, digest);
        try (var connection = pool.getConnection(); var statement = connection.prepareStatement(
                "UPDATE idempotency_records SET expires_at=CURRENT_TIMESTAMP-INTERVAL '1 second' WHERE user_id=? AND idempotency_key=?")) {
            statement.setObject(1, user); statement.setString(2, key); assertEquals(1, statement.executeUpdate());
        }
        assertThrows(com.algorithmstudio.server.persistence.exception.RepositoryConflictException.class,
                () -> service.loadDataset(user, id, key, digest), "Expired LOAD keys require a new user intent even if cleanup has not run");
    }
}
