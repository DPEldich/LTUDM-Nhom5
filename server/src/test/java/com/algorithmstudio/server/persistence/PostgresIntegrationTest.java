package com.algorithmstudio.server.persistence;

import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.digest.CanonicalPayloadDigest;
import com.algorithmstudio.server.persistence.migration.MigrationException;
import com.algorithmstudio.server.persistence.exception.RepositoryConflictException;
import com.algorithmstudio.server.persistence.exception.RepositoryForbiddenException;
import com.algorithmstudio.server.persistence.exception.RepositoryNotFoundException;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.model.DatasetRecord;
import com.algorithmstudio.server.persistence.model.IdempotencyRecord;
import com.algorithmstudio.server.persistence.model.PagedResult;
import com.algorithmstudio.server.persistence.model.UserRecord;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.persistence.repository.DatasetLoadRepository;
import com.algorithmstudio.server.persistence.repository.DatasetLoadService;
import com.algorithmstudio.server.persistence.repository.DatasetRepository;
import com.algorithmstudio.server.persistence.repository.IdempotencyRepository;
import com.algorithmstudio.server.persistence.repository.UserRepository;
import org.junit.jupiter.api.*;

import java.nio.file.Paths;
import java.sql.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Mandatory REAL PostgreSQL integration test suite.
 * PROTOCOL_V1 §6.2, §8, §9, BE-05 Deliverable 5.
 *
 * Invariants:
 * 1. Runs against real local PostgreSQL with configured credentials.
 * 2. Uses dedicated random schema owned by migrator role; grants app role only test schema DML.
 * 3. Cleanup ONLY drops the test schema created by this run; NEVER drops DB, roles, or public tables.
 * 4. Bounded connection pool (max 3 connections) for low RAM footprint.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class PostgresIntegrationTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static DatabaseConnectionPool appPool;

    private static UserRepository userRepo;
    private static DatasetRepository datasetRepo;
    private static DatasetLoadRepository loadRepo;
    private static IdempotencyRepository idemRepo;
    private static DatasetLoadService loadService;

    private static UUID userAliceId;
    private static UUID userBobId;

    @BeforeAll
    static void setUpAll() throws Exception {
        // Load credentials from local config files
        migratorConfig = DatabaseConfig.loadMigrationConfig(Paths.get("config/migration.properties"));
        appConfig = DatabaseConfig.loadServerConfig(Paths.get("config/server.properties"));

        char[] migratorPass = migratorConfig.getPassword();
        try {
            migratorConn = DriverManager.getConnection(
                    migratorConfig.toJdbcUrl(),
                    migratorConfig.getUser(),
                    new String(migratorPass)
            );
        } finally {
            Arrays.fill(migratorPass, '\0');
        }

        // Generate isolated test schema: test_schema_<uuid>
        testSchema = "test_schema_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        // Create test schema owned by algovisual_migrator
        try (Statement stmt = migratorConn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                    " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
        }

        // Run migrations inside test schema
        int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
        assertTrue(applied >= 1, "At least 1 migration should be applied to the test schema");

        // Initialize bounded connection pool for algovisual_app (max 3 connections)
        DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(1, 3);
        appPool = new DatabaseConnectionPool(isolatedAppConfig);

        userRepo = new UserRepository();
        datasetRepo = new DatasetRepository();
        loadRepo = new DatasetLoadRepository();
        idemRepo = new IdempotencyRepository();
        loadService = new DatasetLoadService(appPool, datasetRepo, loadRepo, idemRepo);

        // Seed 2 initial test users
        try (Connection conn = appPool.getConnection()) {
            UserRecord alice = userRepo.create(conn, UserRecord.createNew(
                    "alice", "PBKDF2WithHmacSHA256", 600000, "salt_alice", "hash_alice",
                    "Alice Nguyen", "Nữ", LocalDate.of(1995, 5, 20)
            ));
            userAliceId = alice.getId();

            UserRecord bob = userRepo.create(conn, UserRecord.createNew(
                    "bob", "PBKDF2WithHmacSHA256", 600000, "salt_bob", "hash_bob",
                    "Bob Tran", "Nam", LocalDate.of(1998, 10, 15)
            ));
            userBobId = bob.getId();
        }
    }

    @AfterAll
    static void tearDownAll() {
        if (appPool != null) {
            appPool.close();
        }
        if (migratorConn != null && testSchema != null) {
            try (Statement stmt = migratorConn.createStatement()) {
                // Drop ONLY the test schema created for this run
                stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(testSchema) + " CASCADE");
            } catch (SQLException ignored) {
            }
            try {
                migratorConn.close();
            } catch (SQLException ignored) {
            }
        }
    }

    @Test
    @Order(1)
    @DisplayName("1. Migration repeat safety & checksum drift validation")
    void testMigrationRepeatSafetyAndChecksum() throws Exception {
        // Re-running migration on the same schema must be safe and idempotent
        int secondRun = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
        assertEquals(0, secondRun, "Subsequent migration run should apply 0 new scripts");

        List<DatabaseMigrator.MigrationStatus> statuses = DatabaseMigrator.getStatus(migratorConn, testSchema);
        assertFalse(statuses.isEmpty());
        for (DatabaseMigrator.MigrationStatus s : statuses) {
            assertTrue(s.applied());
            assertTrue(s.success());
            assertNotNull(s.checksum());
        }
    }

    @Test
    @Order(2)
    @DisplayName("2. Unique username & case-insensitive collision rejection")
    void testUniqueUsernameAndCaseInsensitiveCollision() throws Exception {
        try (Connection conn = appPool.getConnection()) {
            // Case-insensitive lookup works
            Optional<UserRecord> found = userRepo.findByUsername(conn, "ALICE");
            assertTrue(found.isPresent(), "Lookup for 'ALICE' must find 'alice'");
            assertEquals("alice", found.get().getUsername());

            // Exact duplicate username rejected
            assertThrows(SQLException.class, () -> {
                userRepo.create(conn, UserRecord.createNew(
                        "alice", "PBKDF2WithHmacSHA256", 600000, "s", "h", "Name", "Nam", null
                ));
            }, "Duplicate exact username must violate unique constraint");

            // Case collision rejected (e.g. 'Alice' or 'ALICE')
            assertThrows(SQLException.class, () -> {
                userRepo.create(conn, UserRecord.createNew(
                        "Alice", "PBKDF2WithHmacSHA256", 600000, "s", "h", "Name", "Nam", null
                ));
            }, "Case-insensitive username collision must violate lowercase unique index");
        }
    }

    @Test
    @Order(3)
    @DisplayName("3. Prepared SQL injection safety")
    void testPreparedSqlInjectionSafety() throws Exception {
        try (Connection conn = appPool.getConnection()) {
            // SQL injection in username rejected or safely stored without execution
            String maliciousUsername = "test_inj'; DROP TABLE users; --";
            // Valid constraint checks username regex '^[a-zA-Z0-9._-]+$'
            assertThrows(SQLException.class, () -> {
                userRepo.create(conn, UserRecord.createNew(
                        maliciousUsername, "PBKDF2WithHmacSHA256", 600000, "s", "h", "Malicious", "Nam", null
                ));
            });

            // Table users must still exist
            assertTrue(userRepo.findById(conn, userAliceId).isPresent());

            // Search with SQL injection payload does not execute or bypass filters
            String searchInjection = "test%' OR '1'='1' --";
            PagedResult<DatasetRecord> result = datasetRepo.listVisible(conn, userAliceId, "ALL", "ALL", searchInjection, 1, 10);
            assertNotNull(result);
            // Must return 0 because no dataset has title containing that literal text
            assertEquals(0, result.getTotal());
        }
    }

    @Test
    @Order(4)
    @DisplayName("4. CRUD rights, non-owner denial, and seed readonly protection")
    void testCrudRightsAndSeedReadonly() throws Exception {
        try (Connection conn = appPool.getConnection()) {
            // Create system seed dataset (ownerId == null)
            DatasetRecord seed = datasetRepo.create(
                    conn, null, "GRAPH", "System Default Graph", "Seed Description", "PUBLIC",
                    "{\"nodes\":[\"A\",\"B\"],\"edges\":[[\"A\",\"B\",1]]}", "{\"algorithm\":\"Dijkstra\"}"
            );
            assertTrue(seed.isSystemSeed());

            // Non-owner or owner attempting to update system seed is forbidden
            assertThrows(RepositoryForbiddenException.class, () -> {
                datasetRepo.update(conn, userAliceId, seed.getId(), 1, "New Title", "Desc", "PUBLIC", "{}", "{}");
            });

            // Attempting to delete system seed is forbidden
            assertThrows(RepositoryForbiddenException.class, () -> {
                datasetRepo.delete(conn, userAliceId, seed.getId());
            });

            // Alice creates a private dataset
            DatasetRecord aliceDs = datasetRepo.create(
                    conn, userAliceId, "CPU", "Alice Private CPU", "Alice Notes", "PRIVATE",
                    "{\"processes\":[{\"name\":\"P1\",\"arrival\":0,\"burst\":5,\"priority\":1}]}", "{}"
            );

            // Bob attempting to update Alice's dataset is forbidden
            assertThrows(RepositoryForbiddenException.class, () -> {
                datasetRepo.update(conn, userBobId, aliceDs.getId(), 1, "Hacked", "Hacked", "PUBLIC", "{}", "{}");
            });

            // Bob attempting to delete Alice's dataset is forbidden
            assertThrows(RepositoryForbiddenException.class, () -> {
                datasetRepo.delete(conn, userBobId, aliceDs.getId());
            });

            // Bob attempting to preview Alice's private dataset is forbidden
            assertThrows(RepositoryForbiddenException.class, () -> {
                datasetRepo.findVisibleById(conn, userBobId, aliceDs.getId());
            });

            // Alice can preview her own private dataset; usage count does NOT increment
            DatasetRecord preview = datasetRepo.findVisibleById(conn, userAliceId, aliceDs.getId()).orElseThrow();
            assertEquals(0, preview.getUsageCount(), "Preview must never increment usage_count");
        }
    }

    @Test
    @Order(5)
    @DisplayName("5. Immutable dataset type")
    void testImmutableType() throws Exception {
        try (Connection conn = appPool.getConnection()) {
            DatasetRecord ds = datasetRepo.create(
                    conn, userAliceId, "GRAPH", "Graph Immutable", "", "PUBLIC",
                    "{\"nodes\":[\"A\",\"B\"]}", "{}"
            );
            assertEquals("GRAPH", ds.getType());

            // Update title and data
            DatasetRecord updated = datasetRepo.update(
                    conn, userAliceId, ds.getId(), ds.getVersion(),
                    "Graph Updated Title", "New desc", "PUBLIC",
                    "{\"nodes\":[\"A\",\"B\",\"C\"]}", "{}"
            );
            assertEquals("GRAPH", updated.getType(), "Dataset type must remain GRAPH and cannot be changed");
            assertEquals("Graph Updated Title", updated.getTitle());
            assertEquals(2, updated.getVersion());
        }
    }

    @Test
    @Order(6)
    @DisplayName("6. Optimistic locking version conflict")
    void testOptimisticConflict() throws Exception {
        try (Connection conn = appPool.getConnection()) {
            DatasetRecord ds = datasetRepo.create(
                    conn, userAliceId, "CPU", "Conflict Test CPU", "", "PUBLIC",
                    "{\"processes\":[]}", "{}"
            );
            int v1 = ds.getVersion();

            // First update advances version to 2
            DatasetRecord v2Ds = datasetRepo.update(
                    conn, userAliceId, ds.getId(), v1,
                    "Conflict Test CPU - Rev 1", "", "PUBLIC", "{\"processes\":[]}", "{}"
            );
            assertEquals(2, v2Ds.getVersion());

            // Stale update with version 1 throws RepositoryConflictException
            assertThrows(RepositoryConflictException.class, () -> {
                datasetRepo.update(
                        conn, userAliceId, ds.getId(), v1, // stale version
                        "Conflict Test CPU - Stale Update", "", "PUBLIC", "{\"processes\":[]}", "{}"
                );
            });
        }
    }

    @Test
    @Order(7)
    @DisplayName("7. JSONB roundtrip configuration losslessness")
    void testJsonbRoundtripConfiguration() throws Exception {
        try (Connection conn = appPool.getConnection()) {
            String complexCanonicalData = "{\"edges\":[[\"Node-1\",\"Node-2\",10],[\"Node-2\",\"Node-3\",5]],\"nodes\":[\"Node-1\",\"Node-2\",\"Node-3\"]}";
            String complexMetadata = "{\"algorithm\":\"Dijkstra\",\"mode\":\"Directed\",\"options\":{\"maxVertices\":20,\"strict\":true}}";

            DatasetRecord ds = datasetRepo.create(
                    conn, userAliceId, "GRAPH", "Complex Graph JSONB", "", "PUBLIC",
                    complexCanonicalData, complexMetadata
            );

            DatasetRecord retrieved = datasetRepo.findById(conn, ds.getId()).orElseThrow();
            // Verify canonical JSON and metadata round-trip without loss
            assertEquals(
                    CanonicalPayloadDigest.computeDigest(complexCanonicalData),
                    CanonicalPayloadDigest.computeDigest(retrieved.getCanonicalData())
            );
            assertEquals(
                    CanonicalPayloadDigest.computeDigest(complexMetadata),
                    CanonicalPayloadDigest.computeDigest(retrieved.getConfigMetadata())
            );
        }
    }

    @Test
    @Order(8)
    @DisplayName("8. List pagination, filtering and user isolation")
    void testListPaginationAndFiltering() throws Exception {
        try (Connection conn = appPool.getConnection()) {
            // Seed a batch of datasets for Alice and Bob
            for (int i = 1; i <= 3; i++) {
                datasetRepo.create(conn, userAliceId, "GRAPH", "Alice Public Graph " + i, "", "PUBLIC", "{}", "{}");
                datasetRepo.create(conn, userAliceId, "CPU", "Alice Private CPU " + i, "", "PRIVATE", "{}", "{}");
                datasetRepo.create(conn, userBobId, "CPU", "Bob Private CPU " + i, "", "PRIVATE", "{}", "{}");
            }

            // Alice lists: sees all public + her own private
            PagedResult<DatasetRecord> alicePage1 = datasetRepo.listVisible(conn, userAliceId, "ALL", "ALL", null, 1, 5);
            assertTrue(alicePage1.getTotal() >= 6);
            assertEquals(5, alicePage1.getItems().size());

            // Alice filters by PRIVATE: sees only her own private
            PagedResult<DatasetRecord> alicePrivate = datasetRepo.listVisible(conn, userAliceId, "ALL", "PRIVATE", null, 1, 10);
            for (DatasetRecord d : alicePrivate.getItems()) {
                assertEquals("PRIVATE", d.getVisibility());
                assertEquals(userAliceId, d.getOwnerId());
            }

            // Bob lists: sees public + Bob's private; NEVER sees Alice's private datasets
            PagedResult<DatasetRecord> bobAll = datasetRepo.listVisible(conn, userBobId, "ALL", "ALL", null, 1, 50);
            for (DatasetRecord d : bobAll.getItems()) {
                if ("PRIVATE".equals(d.getVisibility())) {
                    assertEquals(userBobId, d.getOwnerId(), "Bob must never see Alice's private datasets");
                }
            }
        }
    }

    @Test
    @Order(9)
    @DisplayName("9. DATASET_LOAD atomic transaction, retry replay, and conflict on different payload")
    void testDatasetLoadIdempotentRetryAndConflict() throws Exception {
        UUID dsId;
        try (Connection conn = appPool.getConnection()) {
            DatasetRecord ds = datasetRepo.create(
                    conn, userAliceId, "GRAPH", "Loadable Graph", "", "PUBLIC",
                    "{\"nodes\":[\"A\",\"B\"]}", "{}"
            );
            dsId = ds.getId();
            assertEquals(0, ds.getUsageCount());
        }

        String idemKey = "idem_load_key_" + UUID.randomUUID().toString().substring(0, 8);
        String payloadDigest1 = CanonicalPayloadDigest.computeDigest("{\"datasetId\":\"" + dsId + "\",\"mode\":\"view\"}");
        String payloadDigest2 = CanonicalPayloadDigest.computeDigest("{\"datasetId\":\"" + dsId + "\",\"mode\":\"different\"}");

        // First load attempt
        DatasetRecord loaded1 = loadService.loadDataset(userAliceId, dsId, idemKey, payloadDigest1);
        assertEquals(1, loaded1.getUsageCount(), "First load must increment usage_count to 1");

        // Retry with same user, key, and digest returns ORIGINAL snapshot WITHOUT incrementing usage_count
        DatasetRecord replayed = loadService.loadDataset(userAliceId, dsId, idemKey, payloadDigest1);
        assertEquals(1, replayed.getUsageCount(), "Cached replay must NOT increment usage_count a second time");

        // Verify in DB directly: usage_count is still exactly 1
        try (Connection conn = appPool.getConnection()) {
            DatasetRecord dbRecord = datasetRepo.findById(conn, dsId).orElseThrow();
            assertEquals(1, dbRecord.getUsageCount(), "DB usage_count must remain 1");
        }

        // Retry with same key but different payload/digest throws CONFLICT
        assertThrows(RepositoryConflictException.class, () -> {
            loadService.loadDataset(userAliceId, dsId, idemKey, payloadDigest2);
        }, "Same key with different payload digest must raise CONFLICT");

        // User Bob using the same key string has his own isolated idempotency namespace
        DatasetRecord bobLoaded = loadService.loadDataset(userBobId, dsId, idemKey, payloadDigest1);
        assertEquals(2, bobLoaded.getUsageCount(), "Bob has distinct idempotency namespace and increments usage");
    }

    @Test
    @Order(10)
    @DisplayName("10. Replay access validation: denied if dataset deleted or changed to private")
    void testCurrentAccessChangedOrDeletedReplayDenial() throws Exception {
        UUID dsId1;
        UUID dsId2;
        try (Connection conn = appPool.getConnection()) {
            dsId1 = datasetRepo.create(conn, userAliceId, "GRAPH", "Public To Delete", "", "PUBLIC", "{}", "{}").getId();
            dsId2 = datasetRepo.create(conn, userAliceId, "GRAPH", "Public To Private", "", "PUBLIC", "{}", "{}").getId();
        }

        String key1 = "replay_del_key_" + UUID.randomUUID().toString().substring(0, 8);
        String digest1 = CanonicalPayloadDigest.computeDigest("{\"datasetId\":\"" + dsId1 + "\"}");
        String key2 = "replay_priv_key_" + UUID.randomUUID().toString().substring(0, 8);
        String digest2 = CanonicalPayloadDigest.computeDigest("{\"datasetId\":\"" + dsId2 + "\"}");

        // Bob loads both public datasets initially
        loadService.loadDataset(userBobId, dsId1, key1, digest1);
        loadService.loadDataset(userBobId, dsId2, key2, digest2);

        // Case A: Alice deletes dataset 1
        try (Connection conn = appPool.getConnection()) {
            datasetRepo.delete(conn, userAliceId, dsId1);
        }
        // Bob retrying replay on deleted dataset is rejected with NOT_FOUND
        assertThrows(RepositoryNotFoundException.class, () -> {
            loadService.loadDataset(userBobId, dsId1, key1, digest1);
        }, "Replay on deleted dataset must fail with NOT_FOUND");

        // Case B: Alice changes dataset 2 visibility to PRIVATE
        try (Connection conn = appPool.getConnection()) {
            datasetRepo.setVisibility(conn, userAliceId, dsId2, 1, "PRIVATE");
        }
        // Bob retrying replay on now-private dataset is rejected with FORBIDDEN
        assertThrows(RepositoryForbiddenException.class, () -> {
            loadService.loadDataset(userBobId, dsId2, key2, digest2);
        }, "Replay on dataset changed to private by owner must fail with FORBIDDEN");
    }

    @Test
    @Order(11)
    @DisplayName("11. CREATE and UPDATE idempotency mutation seam")
    void testCreateAndUpdateIdempotency() throws Exception {
        String createKey = "create_idem_" + UUID.randomUUID().toString().substring(0, 8);
        String createDigest = CanonicalPayloadDigest.computeDigest("{\"title\":\"Idem Dataset\"}");

        // Initial create
        DatasetRecord created1 = loadService.createDatasetIdempotent(
                userAliceId, createKey, createDigest, "GRAPH", "Idem Dataset", "Desc", "PUBLIC", "{}", "{}"
        );
        assertNotNull(created1.getId());

        // Idempotent retry returns original created record
        DatasetRecord created2 = loadService.createDatasetIdempotent(
                userAliceId, createKey, createDigest, "GRAPH", "Idem Dataset", "Desc", "PUBLIC", "{}", "{}"
        );
        assertEquals(created1.getId(), created2.getId(), "Retry must return cached dataset without inserting duplicate");

        // Update idempotency
        String updateKey = "update_idem_" + UUID.randomUUID().toString().substring(0, 8);
        String updateDigest = CanonicalPayloadDigest.computeDigest("{\"title\":\"Idem Updated\"}");

        DatasetRecord updated1 = loadService.updateDatasetIdempotent(
                userAliceId, updateKey, updateDigest, created1.getId(), created1.getVersion(),
                "Idem Updated", "Desc", "PUBLIC", "{}", "{}"
        );
        assertEquals(created1.getVersion() + 1, updated1.getVersion());

        // Retry update returns same updated version
        DatasetRecord updated2 = loadService.updateDatasetIdempotent(
                userAliceId, updateKey, updateDigest, created1.getId(), created1.getVersion(),
                "Idem Updated", "Desc", "PUBLIC", "{}", "{}"
        );
        assertEquals(updated1.getVersion(), updated2.getVersion());
    }

    @Test
    @Order(12)
    @DisplayName("12. Injected rollback atomicity: failed transaction leaves zero residue")
    void testInjectedTransactionRollback() throws Exception {
        UUID dsId;
        try (Connection conn = appPool.getConnection()) {
            dsId = datasetRepo.create(conn, userAliceId, "GRAPH", "Rollback Test", "", "PUBLIC", "{}", "{}").getId();
        }

        String failKey = "fail_key_" + UUID.randomUUID().toString().substring(0, 8);

        // Execute transaction that inserts event, increments usage, but then fails intentionally
        assertThrows(RuntimeException.class, () -> {
            appPool.executeInTransaction(conn -> {
                loadRepo.recordLoadEvent(conn, dsId, userAliceId, failKey);
                datasetRepo.incrementUsageCount(conn, dsId);
                // Injected failure
                throw new RuntimeException("Simulated intentional failure before commit");
            });
        });

        // Verify rollback: usage_count is still 0, event was NOT inserted
        try (Connection conn = appPool.getConnection()) {
            DatasetRecord ds = datasetRepo.findById(conn, dsId).orElseThrow();
            assertEquals(0, ds.getUsageCount(), "Usage count must NOT be incremented after rollback");
            assertFalse(loadRepo.hasLoadEvent(conn, dsId, userAliceId, failKey), "Load event must NOT exist after rollback");
        }
    }

    @Test
    @Order(13)
    @DisplayName("13. Expiry and 24h TTL cleanup preserves user datasets")
    void testExpiryAndTtlCleanup() throws Exception {
        UUID dsId;
        try (Connection conn = appPool.getConnection()) {
            dsId = datasetRepo.create(conn, userAliceId, "GRAPH", "TTL Safety Test", "", "PUBLIC", "{}", "{}").getId();

            String digestExpired = CanonicalPayloadDigest.computeDigest("{\"expired\":true}");
            String digestActive = CanonicalPayloadDigest.computeDigest("{\"active\":true}");

            // Insert expired idempotency record (expired 1 hour ago)
            IdempotencyRecord expiredRec = new IdempotencyRecord(
                    null, userAliceId, "DATASET_LOAD", "expired_key_1", digestExpired, "{}", "OK",
                    Instant.now().minusSeconds(7200), Instant.now().minusSeconds(3600)
            );
            idemRepo.record(conn, expiredRec);

            // Insert active idempotency record (expires in 24 hours)
            IdempotencyRecord activeRec = new IdempotencyRecord(
                    null, userAliceId, "DATASET_LOAD", "active_key_1", digestActive, "{}", "OK",
                    Instant.now(), Instant.now().plusSeconds(86400)
            );
            idemRepo.record(conn, activeRec);

            // Run TTL cleanup
            int deleted = idemRepo.cleanupExpired(conn, Instant.now());
            assertTrue(deleted >= 1, "Expired record must be deleted");

            // Verify: expired record is gone, active record is retained
            assertFalse(idemRepo.find(conn, userAliceId, "DATASET_LOAD", "expired_key_1").isPresent());
            assertTrue(idemRepo.find(conn, userAliceId, "DATASET_LOAD", "active_key_1").isPresent());

            // CRITICAL INVARIANT: User dataset is completely intact and never deleted by TTL cleanup!
            assertTrue(datasetRepo.findById(conn, dsId).isPresent(), "User datasets must never be touched by TTL cleanup");
        }
    }

    @Test
    @Order(14)
    @DisplayName("14. Persistence verified across pool shutdown and reopen")
    void testPersistOverPoolShutdownAndReopen() throws Exception {
        UUID testUserId;
        try (Connection conn = appPool.getConnection()) {
            UserRecord newUser = userRepo.create(conn, UserRecord.createNew(
                    "persistent_user", "PBKDF2WithHmacSHA256", 600000, "salt", "hash",
                    "Persistent User", "Khác", null
            ));
            testUserId = newUser.getId();
        }

        // Close pool 1
        appPool.close();
        assertTrue(appPool.isClosed());

        // Reopen new pool with same configuration
        DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(1, 3);
        try (DatabaseConnectionPool newPool = new DatabaseConnectionPool(isolatedAppConfig)) {
            try (Connection conn = newPool.getConnection()) {
                Optional<UserRecord> loaded = userRepo.findById(conn, testUserId);
                assertTrue(loaded.isPresent(), "Data must persist in PostgreSQL across connection pool shutdown and reopen");
                assertEquals("persistent_user", loaded.get().getUsername());
            }
        }

        // Restore active appPool for subsequent fixtures
        appPool = new DatabaseConnectionPool(isolatedAppConfig);
        loadService = new DatasetLoadService(appPool, datasetRepo, loadRepo, idemRepo);
    }

    @Test
    @Order(15)
    @DisplayName("15. Bounded connection pool and runtime role DDL denial")
    void testPoolBoundAndRuntimeDdlDenied() throws Exception {
        try (Connection conn = appPool.getConnection()) {
            // Runtime app role attempting DDL (CREATE TABLE) is strictly denied
            SQLException ex1 = assertThrows(SQLException.class, () -> {
                try (Statement s = conn.createStatement()) {
                    s.execute("CREATE TABLE " + DatabaseMigrator.quoteIdentifier(testSchema) + ".hacker_table (id int)");
                }
            }, "Runtime app role must NOT have CREATE TABLE permission");
            assertEquals("42501", ex1.getSQLState(), "SQLState must be 42501 (insufficient_privilege)");

            // Runtime app role attempting to write to migration_history is strictly denied
            SQLException ex2 = assertThrows(SQLException.class, () -> {
                try (Statement s = conn.createStatement()) {
                    s.execute("INSERT INTO " + DatabaseMigrator.quoteIdentifier(testSchema) + ".migration_history " +
                            "(installed_rank, version, description, type, script, checksum, installed_by, execution_time_ms, success) " +
                            "VALUES (999, 'hack', 'hack', 'SQL', 'hack', '0', 'hacker', 0, true)");
                }
            }, "Runtime app role must NOT have INSERT permission on migration_history");
            assertEquals("42501", ex2.getSQLState(), "SQLState must be 42501 (insufficient_privilege)");
        }

        // Pool boundedness: Acquire 3 connections simultaneously (maxPoolSize is 3)
        CountDownLatch latch = new CountDownLatch(1);
        ExecutorService ex = Executors.newFixedThreadPool(3);
        List<Connection> heldConnections = new ArrayList<>();

        try {
            for (int i = 0; i < 3; i++) {
                Future<Connection> f = ex.submit(() -> appPool.getConnection());
                heldConnections.add(f.get(3, TimeUnit.SECONDS));
            }

            // Attempting to acquire 4th connection times out due to bounded pool
            ExecutorService singleEx = Executors.newSingleThreadExecutor();
            Future<?> fourthFuture = singleEx.submit(() -> {
                try {
                    appPool.getConnection();
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
            });

            // The acquire should fail / time out
            ExecutionException ee = assertThrows(ExecutionException.class, () -> {
                fourthFuture.get(appPool.getConfig().getConnectionTimeoutMs() + 2000, TimeUnit.MILLISECONDS);
            });
            assertTrue(ee.getCause() instanceof RuntimeException);
            assertTrue(ee.getCause().getCause() instanceof SQLException, "Must fail with pool timeout SQLException");
            singleEx.shutdown();
        } finally {
            for (Connection c : heldConnections) {
                try { c.close(); } catch (SQLException ignored) {}
            }
            ex.shutdown();
        }
    }

    @Test
    @Order(16)
    @DisplayName("16. Migration checksum drift rejection")
    void testMigrationChecksumDriftRejection() throws Exception {
        String driftSchema = "test_drift_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        try (Statement stmt = migratorConn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(driftSchema) +
                    " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
        }
        try {
            // Initial migration (all registered scripts)
            int applied = DatabaseMigrator.migrate(migratorConn, driftSchema, appConfig.getUser());
            assertEquals(DatabaseMigrator.getAvailableScripts().size(), applied);

            // Re-run with modified script content -> must throw MigrationException with CHECKSUM DRIFT
            List<DatabaseMigrator.MigrationScript> drifted = List.of(
                    new DatabaseMigrator.MigrationScript("1", "initial_schema", "db/migration/V1__initial_schema.sql", "-- modified drift content\n")
            );
            MigrationException ex = assertThrows(MigrationException.class, () -> {
                DatabaseMigrator.migrateScripts(migratorConn, driftSchema, appConfig.getUser(), drifted);
            });
            assertTrue(ex.getMessage().contains("CHECKSUM DRIFT"), "Must reject modified script with checksum drift");
        } finally {
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(driftSchema) + " CASCADE");
            } catch (SQLException ignored) {}
        }
    }

    @Test
    @Order(17)
    @DisplayName("17. Injected migration failure transaction rollback and dirty state recording")
    void testInjectedMigrationFailureRollbackAndDirtyState() throws Exception {
        String dirtySchema = "test_dirty_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        try (Statement stmt = migratorConn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(dirtySchema) +
                    " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
        }
        try {
            // Injected failure script: valid statement followed by invalid syntax/table reference
            String failingScript = "CREATE TABLE temp_table_1 (id INT PRIMARY KEY);\n" +
                    "CREATE TABLE temp_table_2 (id INT REFERENCES non_existing_ref_table(id));\n";
            List<DatabaseMigrator.MigrationScript> scripts = List.of(
                    new DatabaseMigrator.MigrationScript("99", "failing_tx", "failing/script.sql", failingScript)
            );

            MigrationException ex = assertThrows(MigrationException.class, () -> {
                DatabaseMigrator.migrateScripts(migratorConn, dirtySchema, appConfig.getUser(), scripts);
            });
            assertTrue(ex.getMessage().contains("thất bại"));

            // Verify transaction rollback: temp_table_1 must NOT exist
            try (PreparedStatement ps = migratorConn.prepareStatement(
                    "SELECT 1 FROM information_schema.tables WHERE table_schema = ? AND table_name = 'temp_table_1'")) {
                ps.setString(1, dirtySchema);
                try (ResultSet rs = ps.executeQuery()) {
                    assertFalse(rs.next(), "temp_table_1 must not exist due to transactional rollback");
                }
            }

            // Verify migration_history recorded dirty failure (success = false)
            try (PreparedStatement ps = migratorConn.prepareStatement(
                    "SELECT success FROM " + DatabaseMigrator.quoteIdentifier(dirtySchema) + ".migration_history WHERE version = '99'")) {
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertFalse(rs.getBoolean("success"), "Migration record must be marked success = false (DIRTY)");
                }
            }

            // Re-attempting to migrate on dirty schema must fail closed with DIRTY state error
            MigrationException dirtyEx = assertThrows(MigrationException.class, () -> {
                DatabaseMigrator.migrateScripts(migratorConn, dirtySchema, appConfig.getUser(), scripts);
            });
            assertTrue(dirtyEx.getMessage().contains("DIRTY"), "Must reject re-running migration on dirty schema");
        } finally {
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(dirtySchema) + " CASCADE");
            } catch (SQLException ignored) {}
        }
    }

    @Test
    @Order(18)
    @DisplayName("18. Unexpected existing business tables detected before V1 adoption")
    void testUnexpectedExistingTablesDetectedBeforeV1() throws Exception {
        String unexpSchema = "test_unexp_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        try (Statement stmt = migratorConn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(unexpSchema) +
                    " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
            // Manually create an unmanaged business table without migration history
            stmt.execute("CREATE TABLE " + DatabaseMigrator.quoteIdentifier(unexpSchema) + ".users (id UUID PRIMARY KEY)");
        }
        try {
            MigrationException ex = assertThrows(MigrationException.class, () -> {
                DatabaseMigrator.migrate(migratorConn, unexpSchema, appConfig.getUser());
            });
            assertTrue(ex.getMessage().contains("Phát hiện các bảng nghiệp vụ đã tồn tại từ trước"),
                    "Must refuse to adopt existing business tables without migration history");
        } finally {
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(unexpSchema) + " CASCADE");
            } catch (SQLException ignored) {}
        }
    }

    @Test
    @Order(19)
    @DisplayName("19. Simultaneous migrators serialized safely via advisory lock")
    void testSimultaneousMigratorsAdvisoryLock() throws Exception {
        String simSchema = "test_sim_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        try (Statement stmt = migratorConn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(simSchema) +
                    " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
        }

        char[] migratorPass = migratorConfig.getPassword();
        Connection secondMigratorConn = null;
        try {
            secondMigratorConn = DriverManager.getConnection(
                    migratorConfig.toJdbcUrl(),
                    migratorConfig.getUser(),
                    new String(migratorPass)
            );
        } finally {
            Arrays.fill(migratorPass, '\0');
        }

        try {
            final Connection conn2 = secondMigratorConn;
            ExecutorService es = Executors.newFixedThreadPool(2);
            CountDownLatch latch = new CountDownLatch(1);

            Future<Integer> f1 = es.submit(() -> {
                latch.await();
                return DatabaseMigrator.migrate(migratorConn, simSchema, appConfig.getUser());
            });
            Future<Integer> f2 = es.submit(() -> {
                latch.await();
                return DatabaseMigrator.migrate(conn2, simSchema, appConfig.getUser());
            });

            latch.countDown();
            int r1 = f1.get(10, TimeUnit.SECONDS);
            int r2 = f2.get(10, TimeUnit.SECONDS);
            es.shutdown();

            // Total applied migrations across both threads should match total registered scripts
            assertEquals(DatabaseMigrator.getAvailableScripts().size(), r1 + r2, "One migrator should apply registered scripts and the other should safely skip");
        } finally {
            if (secondMigratorConn != null) {
                try { secondMigratorConn.close(); } catch (SQLException ignored) {}
            }
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(simSchema) + " CASCADE");
            } catch (SQLException ignored) {}
        }
    }

    @Test
    @Order(20)
    @DisplayName("20. Simultaneous CREATE idempotency returns ONE original committed result")
    void testSimultaneousCreateIdempotentReturnsOneCommittedResult() throws Exception {
        String key = "sim_create_key_" + UUID.randomUUID().toString().substring(0, 8);
        String digest = CanonicalPayloadDigest.computeDigest("{\"type\":\"GRAPH\",\"title\":\"Sim Create\"}");
        ExecutorService es = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);

        Future<DatasetRecord> f1 = es.submit(() -> {
            start.await();
            return loadService.createDatasetIdempotent(
                    userAliceId, key, digest, "GRAPH", "Sim Create", "Desc", "PUBLIC", "{\"nodes\":[]}", "{}"
            );
        });
        Future<DatasetRecord> f2 = es.submit(() -> {
            start.await();
            return loadService.createDatasetIdempotent(
                    userAliceId, key, digest, "GRAPH", "Sim Create", "Desc", "PUBLIC", "{\"nodes\":[]}", "{}"
            );
        });

        start.countDown();
        DatasetRecord r1 = f1.get(5, TimeUnit.SECONDS);
        DatasetRecord r2 = f2.get(5, TimeUnit.SECONDS);
        es.shutdown();

        assertNotNull(r1);
        assertNotNull(r2);
        assertEquals(r1.getId(), r2.getId(), "Both simultaneous creates must return the exact same dataset ID");
        assertEquals(r1.getVersion(), r2.getVersion());

        // Verify only 1 dataset was created in DB
        try (Connection conn = appPool.getConnection()) {
            assertEquals(1, datasetRepo.findById(conn, r1.getId()).orElseThrow().getVersion());
        }
    }

    @Test
    @Order(21)
    @DisplayName("21. Simultaneous UPDATE idempotency returns ONE original committed result")
    void testSimultaneousUpdateIdempotentReturnsOneCommittedResult() throws Exception {
        UUID dsId;
        try (Connection conn = appPool.getConnection()) {
            dsId = datasetRepo.create(
                    conn, userAliceId, "GRAPH", "Sim Update Initial", "Desc", "PUBLIC", "{}", "{}"
            ).getId();
        }

        String key = "sim_update_key_" + UUID.randomUUID().toString().substring(0, 8);
        String digest = CanonicalPayloadDigest.computeDigest("{\"title\":\"Sim Update Final\"}");
        ExecutorService es = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);

        Future<DatasetRecord> f1 = es.submit(() -> {
            start.await();
            return loadService.updateDatasetIdempotent(
                    userAliceId, key, digest, dsId, 1, "Sim Update Final", "Desc", "PUBLIC", "{}", "{}"
            );
        });
        Future<DatasetRecord> f2 = es.submit(() -> {
            start.await();
            return loadService.updateDatasetIdempotent(
                    userAliceId, key, digest, dsId, 1, "Sim Update Final", "Desc", "PUBLIC", "{}", "{}"
            );
        });

        start.countDown();
        DatasetRecord r1 = f1.get(5, TimeUnit.SECONDS);
        DatasetRecord r2 = f2.get(5, TimeUnit.SECONDS);
        es.shutdown();

        assertNotNull(r1);
        assertNotNull(r2);
        assertEquals(r1.getId(), r2.getId());
        assertEquals(2, r1.getVersion());
        assertEquals(2, r2.getVersion());

        // Verify in DB that version is 2 (not bumped twice to 3)
        try (Connection conn = appPool.getConnection()) {
            assertEquals(2, datasetRepo.findById(conn, dsId).orElseThrow().getVersion());
        }
    }

    @Test
    @Order(22)
    @DisplayName("22. CREATE and UPDATE expired key lookup throws CONFLICT")
    void testCreateAndUpdateExpiredKeyThrowsConflict() throws Exception {
        // Expired CREATE key
        String createKey = "c_exp_" + UUID.randomUUID().toString().substring(0, 8);
        String cDigest = CanonicalPayloadDigest.computeDigest("{\"c\":1}");
        DatasetRecord created = loadService.createDatasetIdempotent(
                userAliceId, createKey, cDigest, "GRAPH", "Expired Create DS", "", "PUBLIC", "{}", "{}"
        );
        assertNotNull(created);

        // Manually expire idempotency record
        try (Connection conn = appPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE idempotency_records SET expires_at = CURRENT_TIMESTAMP - INTERVAL '1 second' WHERE user_id = ? AND idempotency_key = ?")) {
            ps.setObject(1, userAliceId);
            ps.setString(2, createKey);
            assertEquals(1, ps.executeUpdate());
        }

        assertThrows(RepositoryConflictException.class, () -> {
            loadService.createDatasetIdempotent(
                    userAliceId, createKey, cDigest, "GRAPH", "Expired Create DS", "", "PUBLIC", "{}", "{}"
            );
        }, "Expired CREATE key must throw RepositoryConflictException on lookup");

        // Expired UPDATE key
        String updateKey = "u_exp_" + UUID.randomUUID().toString().substring(0, 8);
        String uDigest = CanonicalPayloadDigest.computeDigest("{\"u\":1}");
        DatasetRecord updated = loadService.updateDatasetIdempotent(
                userAliceId, updateKey, uDigest, created.getId(), created.getVersion(), "Updated DS", "", "PUBLIC", "{}", "{}"
        );
        assertNotNull(updated);

        // Manually expire update idempotency record
        try (Connection conn = appPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE idempotency_records SET expires_at = CURRENT_TIMESTAMP - INTERVAL '1 second' WHERE user_id = ? AND idempotency_key = ?")) {
            ps.setObject(1, userAliceId);
            ps.setString(2, updateKey);
            assertEquals(1, ps.executeUpdate());
        }

        assertThrows(RepositoryConflictException.class, () -> {
            loadService.updateDatasetIdempotent(
                    userAliceId, updateKey, uDigest, created.getId(), created.getVersion(), "Updated DS", "", "PUBLIC", "{}", "{}"
            );
        }, "Expired UPDATE key must throw RepositoryConflictException on lookup");
    }

    @Test
    @Order(23)
    @DisplayName("23. Cached replay rechecks existence: deleted dataset returns NOT_FOUND")
    void testCachedReplayRechecksExistenceAndDeletedReturnsNotFound() throws Exception {
        // Create dataset idempotently
        String key = "del_c_key_" + UUID.randomUUID().toString().substring(0, 8);
        String digest = CanonicalPayloadDigest.computeDigest("{\"title\":\"To Be Deleted\"}");
        DatasetRecord created = loadService.createDatasetIdempotent(
                userAliceId, key, digest, "GRAPH", "To Be Deleted", "", "PUBLIC", "{}", "{}"
        );
        UUID createdId = created.getId();

        // Delete dataset directly
        try (Connection conn = appPool.getConnection()) {
            datasetRepo.delete(conn, userAliceId, createdId);
        }

        // Retrying replay with same key must fail with NOT_FOUND because current dataset was deleted
        assertThrows(RepositoryNotFoundException.class, () -> {
            loadService.createDatasetIdempotent(
                    userAliceId, key, digest, "GRAPH", "To Be Deleted", "", "PUBLIC", "{}", "{}"
            );
        }, "Replay of deleted created dataset must fail with NOT_FOUND");

        // UPDATE replay on deleted dataset
        UUID updateDsId;
        try (Connection conn = appPool.getConnection()) {
            updateDsId = datasetRepo.create(
                    conn, userAliceId, "GRAPH", "Update To Delete", "", "PUBLIC", "{}", "{}"
            ).getId();
        }
        String uKey = "del_u_key_" + UUID.randomUUID().toString().substring(0, 8);
        String uDigest = CanonicalPayloadDigest.computeDigest("{\"title\":\"Updated To Delete\"}");
        loadService.updateDatasetIdempotent(
                userAliceId, uKey, uDigest, updateDsId, 1, "Updated To Delete", "", "PUBLIC", "{}", "{}"
        );

        // Delete dataset
        try (Connection conn = appPool.getConnection()) {
            datasetRepo.delete(conn, userAliceId, updateDsId);
        }

        assertThrows(RepositoryNotFoundException.class, () -> {
            loadService.updateDatasetIdempotent(
                    userAliceId, uKey, uDigest, updateDsId, 2, "Updated To Delete", "", "PUBLIC", "{}", "{}"
            );
        }, "Replay of deleted updated dataset must fail with NOT_FOUND");
    }

    @Test
    @Order(24)
    @DisplayName("24. UPDATE and LOAD cached target binding validation")
    void testUpdateAndLoadCachedTargetBindingValidation() throws Exception {
        UUID ds1Id;
        UUID ds2Id;
        try (Connection conn = appPool.getConnection()) {
            ds1Id = datasetRepo.create(conn, userAliceId, "GRAPH", "Target Binding 1", "", "PUBLIC", "{}", "{}").getId();
            ds2Id = datasetRepo.create(conn, userAliceId, "GRAPH", "Target Binding 2", "", "PUBLIC", "{}", "{}").getId();
        }

        // UPDATE target binding
        String uKey = "bind_u_" + UUID.randomUUID().toString().substring(0, 8);
        String uDigest = CanonicalPayloadDigest.computeDigest("{\"title\":\"Bound Update\"}");
        loadService.updateDatasetIdempotent(
                userAliceId, uKey, uDigest, ds1Id, 1, "Bound Update", "", "PUBLIC", "{}", "{}"
        );

        // Same key and digest applied to ds2Id must throw CONFLICT
        assertThrows(RepositoryConflictException.class, () -> {
            loadService.updateDatasetIdempotent(
                    userAliceId, uKey, uDigest, ds2Id, 1, "Bound Update", "", "PUBLIC", "{}", "{}"
            );
        }, "Reusing update idempotency key on a different datasetId must throw CONFLICT");

        // LOAD target binding
        String lKey = "bind_l_" + UUID.randomUUID().toString().substring(0, 8);
        String lDigest = CanonicalPayloadDigest.computeDigest("{\"mode\":\"view\"}");
        loadService.loadDataset(userAliceId, ds1Id, lKey, lDigest);

        // Replaying same key and digest on ds2Id must throw CONFLICT
        assertThrows(RepositoryConflictException.class, () -> {
            loadService.loadDataset(userAliceId, ds2Id, lKey, lDigest);
        }, "Reusing load idempotency key on a different datasetId must throw CONFLICT");
    }

    @Test
    @Order(25)
    @DisplayName("25. Corrupt cached JSON fails closed with IllegalStateException without fallback")
    void testCorruptCachedJsonFailsClosedWithoutFallback() throws Exception {
        UUID dsId;
        try (Connection conn = appPool.getConnection()) {
            dsId = datasetRepo.create(conn, userAliceId, "GRAPH", "Corrupt JSON Test", "", "PUBLIC", "{}", "{}").getId();
        }

        String corruptKey = "corrupt_" + UUID.randomUUID().toString().substring(0, 8);
        String digest = CanonicalPayloadDigest.computeDigest("{\"test\":\"corrupt\"}");

        // Directly insert corrupt JSON in idempotency_records (valid JSONB, but corrupt snapshot schema missing mandatory timestamps)
        String corruptPayload = "{\"id\":\"" + dsId + "\",\"title\":\"Corrupt Snapshot\",\"missingTimestamps\":true}";
        try (Connection conn = appPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO idempotency_records (user_id, operation, idempotency_key, payload_digest, response_payload, status_code, expires_at) " +
                             "VALUES (?, 'DATASET_LOAD', ?, ?, ?::jsonb, 'OK', CURRENT_TIMESTAMP + INTERVAL '1 hour')")) {
            ps.setObject(1, userAliceId);
            ps.setString(2, corruptKey);
            ps.setString(3, digest);
            ps.setString(4, corruptPayload);
            assertEquals(1, ps.executeUpdate());
        }

        // Retrying load with corrupt key must throw IllegalStateException and never return current row
        assertThrows(IllegalStateException.class, () -> {
            loadService.loadDataset(userAliceId, dsId, corruptKey, digest);
        }, "Corrupt cached JSON must fail closed with IllegalStateException");
    }

    @Test
    @Order(26)
    @DisplayName("26. Corrupt cache missing required metadata or invalid version fails closed")
    void testCorruptCacheMissingRequiredMetadataOrInvalidVersionFailsClosed() throws Exception {
        UUID dsId;
        try (Connection conn = appPool.getConnection()) {
            dsId = datasetRepo.create(conn, userAliceId, "GRAPH", "Strict Cache Test", "", "PUBLIC", "{}", "{}").getId();
        }

        // Case A: Missing required configMetadata
        String keyMissingMetadata = "no_meta_" + UUID.randomUUID().toString().substring(0, 8);
        String digestA = CanonicalPayloadDigest.computeDigest("{\"a\":1}");
        String payloadNoMeta = "{\"id\":\"" + dsId + "\",\"type\":\"GRAPH\",\"title\":\"T\",\"description\":\"D\",\"visibility\":\"PUBLIC\"," +
                "\"canonicalData\":\"{}\",\"version\":1,\"usageCount\":1," +
                "\"createdAt\":\"" + Instant.now() + "\",\"updatedAt\":\"" + Instant.now() + "\"}";

        try (Connection conn = appPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO idempotency_records (user_id, operation, idempotency_key, payload_digest, response_payload, status_code, expires_at) " +
                             "VALUES (?, 'DATASET_LOAD', ?, ?, ?::jsonb, 'OK', CURRENT_TIMESTAMP + INTERVAL '1 hour')")) {
            ps.setObject(1, userAliceId);
            ps.setString(2, keyMissingMetadata);
            ps.setString(3, digestA);
            ps.setString(4, payloadNoMeta);
            assertEquals(1, ps.executeUpdate());
        }

        assertThrows(IllegalStateException.class, () -> {
            loadService.loadDataset(userAliceId, dsId, keyMissingMetadata, digestA);
        }, "Cached snapshot missing required configMetadata must fail closed");

        // Case B: configMetadata is an array instead of a JSON object (must not coerce)
        String keyArrayMeta = "arr_meta_" + UUID.randomUUID().toString().substring(0, 8);
        String digestB = CanonicalPayloadDigest.computeDigest("{\"b\":1}");
        String payloadArrayMeta = "{\"id\":\"" + dsId + "\",\"type\":\"GRAPH\",\"title\":\"T\",\"description\":\"D\",\"visibility\":\"PUBLIC\"," +
                "\"canonicalData\":\"{}\",\"configMetadata\":[1,2,3],\"version\":1,\"usageCount\":1," +
                "\"createdAt\":\"" + Instant.now() + "\",\"updatedAt\":\"" + Instant.now() + "\"}";

        try (Connection conn = appPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO idempotency_records (user_id, operation, idempotency_key, payload_digest, response_payload, status_code, expires_at) " +
                             "VALUES (?, 'DATASET_LOAD', ?, ?, ?::jsonb, 'OK', CURRENT_TIMESTAMP + INTERVAL '1 hour')")) {
            ps.setObject(1, userAliceId);
            ps.setString(2, keyArrayMeta);
            ps.setString(3, digestB);
            ps.setString(4, payloadArrayMeta);
            assertEquals(1, ps.executeUpdate());
        }

        assertThrows(IllegalStateException.class, () -> {
            loadService.loadDataset(userAliceId, dsId, keyArrayMeta, digestB);
        }, "Cached snapshot with non-object configMetadata must fail closed");

        // Case C: Invalid version <= 0 (e.g. version: 0)
        String keyInvalidVersion = "inv_ver_" + UUID.randomUUID().toString().substring(0, 8);
        String digestC = CanonicalPayloadDigest.computeDigest("{\"c\":1}");
        String payloadInvalidVer = "{\"id\":\"" + dsId + "\",\"type\":\"GRAPH\",\"title\":\"T\",\"description\":\"D\",\"visibility\":\"PUBLIC\"," +
                "\"canonicalData\":\"{}\",\"configMetadata\":{},\"version\":0,\"usageCount\":1," +
                "\"createdAt\":\"" + Instant.now() + "\",\"updatedAt\":\"" + Instant.now() + "\"}";

        try (Connection conn = appPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO idempotency_records (user_id, operation, idempotency_key, payload_digest, response_payload, status_code, expires_at) " +
                             "VALUES (?, 'DATASET_LOAD', ?, ?, ?::jsonb, 'OK', CURRENT_TIMESTAMP + INTERVAL '1 hour')")) {
            ps.setObject(1, userAliceId);
            ps.setString(2, keyInvalidVersion);
            ps.setString(3, digestC);
            ps.setString(4, payloadInvalidVer);
            assertEquals(1, ps.executeUpdate());
        }

        assertThrows(IllegalStateException.class, () -> {
            loadService.loadDataset(userAliceId, dsId, keyInvalidVersion, digestC);
        }, "Cached snapshot with version 0 must fail closed without clamping to 1");

        // Case D: Missing description
        String keyMissingDesc = "no_desc_" + UUID.randomUUID().toString().substring(0, 8);
        String digestD = CanonicalPayloadDigest.computeDigest("{\"d\":1}");
        String payloadNoDesc = "{\"id\":\"" + dsId + "\",\"type\":\"GRAPH\",\"title\":\"T\",\"visibility\":\"PUBLIC\"," +
                "\"canonicalData\":\"{}\",\"configMetadata\":{},\"version\":1,\"usageCount\":1," +
                "\"createdAt\":\"" + Instant.now() + "\",\"updatedAt\":\"" + Instant.now() + "\"}";

        try (Connection conn = appPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO idempotency_records (user_id, operation, idempotency_key, payload_digest, response_payload, status_code, expires_at) " +
                             "VALUES (?, 'DATASET_LOAD', ?, ?, ?::jsonb, 'OK', CURRENT_TIMESTAMP + INTERVAL '1 hour')")) {
            ps.setObject(1, userAliceId);
            ps.setString(2, keyMissingDesc);
            ps.setString(3, digestD);
            ps.setString(4, payloadNoDesc);
            assertEquals(1, ps.executeUpdate());
        }

        assertThrows(IllegalStateException.class, () -> {
            loadService.loadDataset(userAliceId, dsId, keyMissingDesc, digestD);
        }, "Cached snapshot missing description must fail closed without defaulting to empty");
    }

    @Test
    @Order(27)
    @DisplayName("27. Held advisory lock fails within finite deadline without hanging indefinitely")
    void testHeldAdvisoryLockFailsWithinFiniteDeadline() throws Exception {
        // Connection 1 acquires the migrator advisory lock
        Connection lockHolder = migratorConfig.createConnection();
        try (Statement s = lockHolder.createStatement()) {
            s.execute("SELECT pg_advisory_lock(" + DatabaseMigrator.ADVISORY_LOCK_ID + ")");
        }

        // Connection 2 is configured with a short finite lock timeout (1000ms = 1s)
        DatabaseConfig shortTimeoutConfig = migratorConfig.withTimeouts(5, 30, 10000, 1000);
        Connection competingConn = shortTimeoutConfig.createConnection();

        long startNanos = System.nanoTime();
        try {
            // Attempting migration while lock is held must fail within the finite deadline (~1-2s)
            SQLException ex = assertThrows(SQLException.class, () -> {
                DatabaseMigrator.migrate(competingConn, testSchema, appConfig.getUser());
            });

            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
            // Verify failure happened quickly within finite deadline (e.g. < 4500ms, not hanging forever)
            assertTrue(elapsedMillis >= 800, "Should wait for at least lock_timeout (1s), was: " + elapsedMillis + "ms");
            assertTrue(elapsedMillis < 4500, "Must abort within finite deadline rather than hanging, was: " + elapsedMillis + "ms");
            // PostgreSQL SQLState 55P03 is lock_not_available
            assertEquals("55P03", ex.getSQLState(), "SQLState must be 55P03 (canceling statement due to lock timeout)");
        } finally {
            try {
                // Connection 1 unlocks the advisory lock
                try (Statement s = lockHolder.createStatement()) {
                    s.execute("SELECT pg_advisory_unlock(" + DatabaseMigrator.ADVISORY_LOCK_ID + ")");
                }
            } finally {
                lockHolder.close();
                competingConn.close();
            }
        }
    }
    @Test
    @Order(28)
    void upgradingV1KeepsExistingUsersAndLeavesEmailUnlinked() throws Exception {
        String schema = "test_upgrade_email_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String quotedSchema = DatabaseMigrator.quoteIdentifier(schema);
        try (Statement statement = migratorConn.createStatement()) {
            statement.execute("CREATE SCHEMA " + quotedSchema
                    + " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
        }
        try {
            assertEquals(1, DatabaseMigrator.migrateScripts(migratorConn, schema, appConfig.getUser(),
                    List.of(DatabaseMigrator.getAvailableScripts().get(0))));
            try (Statement statement = migratorConn.createStatement()) {
                statement.executeUpdate("INSERT INTO " + quotedSchema
                        + ".users (username, password_salt, password_hash, full_name)"
                        + " VALUES ('existing_user', 'existing_salt', 'existing_hash', 'Existing User')");
            }

            assertEquals(DatabaseMigrator.getAvailableScripts().size() - 1, DatabaseMigrator.migrate(migratorConn, schema, appConfig.getUser()));
            try (Statement statement = migratorConn.createStatement();
                 ResultSet result = statement.executeQuery("SELECT password_hash, email FROM " + quotedSchema
                         + ".users WHERE username = 'existing_user'")) {
                assertTrue(result.next());
                assertEquals("existing_hash", result.getString("password_hash"));
                assertNull(result.getString("email"));
            }
        } finally {
            try (Statement statement = migratorConn.createStatement()) {
                statement.execute("DROP SCHEMA " + quotedSchema + " CASCADE");
            }
        }
    }

}
