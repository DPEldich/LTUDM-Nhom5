package com.algorithmstudio.server.dataset;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetCreateRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetLoadRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSetStarRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSetStarResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.AlgoVisualServer;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Authoritative end-to-end server integration tests for CONTRIBUTIONS-01:
 * - >10 mixed GRAPH + CPU datasets in isolated database schema.
 * - Authoritative TOP_USAGE and TOP_STAR rankings before pagination.
 * - Private datasets with high stars/usage strictly excluded from public rankings.
 * - Tie-breaking order: usage_count DESC, created_at DESC, id DESC.
 * - Datasets with zero counts properly included.
 * - Unauthenticated (Trial) users can query PUBLIC rankings.
 * - Querying rankings is strictly read-only and does not increment usage_count.
 * - Regressions: star SET idempotency and DATASET_LOAD idempotency.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class ServerContributionsFeatureTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static boolean ownSchemaCreated = false;
    private static DatabaseConnectionPool appPool;
    private static ServerKeyManager keyManager;

    private static AlgoVisualServer server;
    private static int serverPort;

    private static final String USER_AUTHOR = "contrib_author_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String USER_FAN = "contrib_fan_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String PASSWORD = "Password123!";

    private static ClientAsyncTransport clientAuthor;
    private static ClientAsyncTransport clientFan;
    private static ClientAsyncTransport clientTrial;

    private static final List<String> publicDatasetIds = new ArrayList<>();
    private static String privateDatasetId;
    private static String tieDatasetId1;
    private static String tieDatasetId2;

    @BeforeAll
    static void setUpAll() throws Exception {
        migratorConfig = DatabaseConfig.loadMigrationConfig(Paths.get("config/migration.properties"));
        appConfig = DatabaseConfig.loadServerConfig(Paths.get("config/server.properties"));

        try {
            migratorConn = DatabaseConfig.createConnection(migratorConfig);

            testSchema = "test_contrib_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                        " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
            }
            ownSchemaCreated = true;

            int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
            assertTrue(applied >= 1, "Migrations must be applied");

            DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(4, 16);
            appPool = new DatabaseConnectionPool(isolatedAppConfig);

            KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
            kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
            KeyPair kp = kpg.generateKeyPair();
            keyManager = new ServerKeyManager("algovisual_contrib_server", kp.getPrivate(), kp.getPublic());

            ServerConfig config = ServerConfig.ofEphemeral(12, 4, 24);
            server = new AlgoVisualServer(config, keyManager, appPool);
            server.start();
            serverPort = server.getPort();

            // 1. Authenticated author client
            clientAuthor = createClient();
            authenticateClient(clientAuthor, USER_AUTHOR);

            // 2. Authenticated fan client
            clientFan = createClient();
            authenticateClient(clientFan, USER_FAN);

            // 3. Unauthenticated Trial client (no login)
            clientTrial = createClient();

            // Seed >10 mixed datasets (12 public + 1 private high-score)
            seedDatasets();
        } catch (Exception e) {
            tearDownAll();
            throw e;
        }
    }

    @AfterAll
    static void tearDownAll() {
        if (clientAuthor != null) try { clientAuthor.close(); } catch (Exception ignored) {}
        if (clientFan != null) try { clientFan.close(); } catch (Exception ignored) {}
        if (clientTrial != null) try { clientTrial.close(); } catch (Exception ignored) {}
        if (server != null) try { server.close(); } catch (Exception ignored) {}
        if (appPool != null) try { appPool.close(); } catch (Exception ignored) {}

        if (ownSchemaCreated && migratorConn != null) {
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(testSchema) + " CASCADE");
                migratorConn.close();
            } catch (Exception ignored) {}
        }
    }

    private static void seedDatasets() throws Exception {
        // Create 12 public datasets (mixed GRAPH and CPU) with controlled usage_counts
        // Usages: 100, 90, 80, 70, 60, 50, 50 (tie), 40, 30, 20, 0, 0
        int[] usages = {100, 90, 80, 70, 60, 50, 50, 40, 30, 20, 0, 0};
        String[] types = {"GRAPH", "CPU", "GRAPH", "CPU", "GRAPH", "CPU", "GRAPH", "CPU", "GRAPH", "CPU", "GRAPH", "CPU"};

        for (int i = 0; i < 12; i++) {
            String type = types[i];
            String title = "Public " + type + " #" + (i + 1) + " (Usage " + usages[i] + ")";
            String desc = "Description for dataset " + (i + 1);

            DatasetDetailDto created;
            if ("GRAPH".equals(type)) {
                created = createDataset(clientAuthor, type, title, desc, "PUBLIC", validGraphCanonical(),
                        Map.of("algorithm", "Dijkstra", "mode", "Directed", "source", "V0", "destination", "V9"));
            } else {
                created = createDataset(clientAuthor, type, title, desc, "PUBLIC", validCpuCanonical(),
                        Map.of("algorithm", "FCFS", "quantum", 3, "priorityMode", "Lower number = higher priority"));
            }
            publicDatasetIds.add(created.getId());

            // Track tie datasets (indices 5 and 6 both have usage 50)
            if (i == 5) tieDatasetId1 = created.getId();
            if (i == 6) tieDatasetId2 = created.getId();

            // Set authoritative usage_count in database directly for the ranking tests
            try (Connection conn = appPool.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "UPDATE " + DatabaseMigrator.quoteIdentifier(testSchema) + ".datasets SET usage_count = ? WHERE id = ?::uuid")) {
                ps.setLong(1, usages[i]);
                ps.setString(2, created.getId());
                ps.executeUpdate();
            }
        }

        // Star distribution:
        // Public 0 (usage 100): 2 stars (Author, Fan)
        // Public 1 (usage 90): 1 star (Fan)
        // Public 2 (usage 80): 2 stars (Author, Fan)
        // Public 3 (usage 70): 1 star (Author)
        // Public 10 (usage 0): 2 stars (Author, Fan) -> Top star table should have this in top 10 despite usage 0!
        setStar(clientAuthor, publicDatasetIds.get(0), true);
        setStar(clientFan, publicDatasetIds.get(0), true);

        setStar(clientFan, publicDatasetIds.get(1), true);

        setStar(clientAuthor, publicDatasetIds.get(2), true);
        setStar(clientFan, publicDatasetIds.get(2), true);

        setStar(clientAuthor, publicDatasetIds.get(3), true);

        setStar(clientAuthor, publicDatasetIds.get(10), true);
        setStar(clientFan, publicDatasetIds.get(10), true);

        // 13. High-score PRIVATE dataset: 999 usages, 0 stars
        DatasetDetailDto priv = createDataset(clientAuthor, "GRAPH", "Secret Private High Score", "Should be excluded",
                "PRIVATE", validGraphCanonical(), Map.of("algorithm", "Dijkstra", "mode", "Directed", "source", "V0", "destination", "V9"));
        privateDatasetId = priv.getId();
        try (Connection conn = appPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE " + DatabaseMigrator.quoteIdentifier(testSchema) + ".datasets SET usage_count = 999 WHERE id = ?::uuid")) {
            ps.setString(1, privateDatasetId);
            ps.executeUpdate();
        }
    }

    // =========================================================================
    // 1. TOP_USAGE Authoritative Rankings
    // =========================================================================
    @Test
    @Order(1)
    @DisplayName("TOP_USAGE orders public datasets strictly by usageCount DESC, createdAt DESC, id DESC")
    void testTopUsagePublicRankings() throws Exception {
        DatasetListRequestDto req = new DatasetListRequestDto("ALL", "PUBLIC", "", 1, 10, "TOP_USAGE");
        RequestEnvelope<DatasetListRequestDto> env = RequestEnvelope.of(OperationType.DATASET_LIST, req);
        DatasetListResponseDto resp = extractData(clientAuthor.send(env, OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));

        assertEquals(12, resp.getTotal(), "Total visible public datasets must be 12");
        assertEquals(10, resp.getItems().size(), "Page 1 must return exactly 10 items");

        // Verify private dataset is strictly excluded
        for (DatasetSummaryDto item : resp.getItems()) {
            assertNotEquals(privateDatasetId, item.getId(), "Private dataset must NOT be in public rankings");
            assertEquals("PUBLIC", item.getVisibility());
        }

        // Verify strictly descending usage_count
        long prevUsage = Long.MAX_VALUE;
        for (DatasetSummaryDto item : resp.getItems()) {
            assertTrue(item.getUsageCount() <= prevUsage,
                    "Usage count must be descending: " + item.getUsageCount() + " <= " + prevUsage);
            prevUsage = item.getUsageCount();
        }

        // Top 1 must have usage 100
        assertEquals(100, resp.getItems().get(0).getUsageCount());

        // Verify tie breaking: items 5 and 6 both have usage 50
        // Because item 6 (index 6) was created after item 5 (index 5), item 6 must appear before item 5!
        int tieIdx1 = -1;
        int tieIdx2 = -1;
        for (int i = 0; i < resp.getItems().size(); i++) {
            if (resp.getItems().get(i).getId().equals(tieDatasetId1)) tieIdx1 = i;
            if (resp.getItems().get(i).getId().equals(tieDatasetId2)) tieIdx2 = i;
        }
        assertTrue(tieIdx1 >= 0 && tieIdx2 >= 0, "Both tie datasets must appear in page 1 top 10");
        assertTrue(tieIdx2 < tieIdx1, "Tie breaker d.created_at DESC must place later dataset first");

        // Page 2: must contain the remaining 2 datasets with 0 usages
        DatasetListRequestDto p2Req = new DatasetListRequestDto("ALL", "PUBLIC", "", 2, 10, "TOP_USAGE");
        DatasetListResponseDto p2Resp = extractData(clientAuthor.send(RequestEnvelope.of(OperationType.DATASET_LIST, p2Req), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));
        assertEquals(2, p2Resp.getItems().size(), "Page 2 must contain remaining 2 items");
        assertEquals(0, p2Resp.getItems().get(0).getUsageCount());
        assertEquals(0, p2Resp.getItems().get(1).getUsageCount());
    }

    // =========================================================================
    // 2. TOP_STAR Authoritative Rankings
    // =========================================================================
    @Test
    @Order(2)
    @DisplayName("TOP_STAR orders public datasets strictly by starCount DESC before pagination")
    void testTopStarPublicRankings() throws Exception {
        DatasetListRequestDto req = new DatasetListRequestDto("ALL", "PUBLIC", "", 1, 10, "TOP_STAR");
        RequestEnvelope<DatasetListRequestDto> env = RequestEnvelope.of(OperationType.DATASET_LIST, req);
        DatasetListResponseDto resp = extractData(clientAuthor.send(env, OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));

        assertEquals(12, resp.getTotal());
        assertEquals(10, resp.getItems().size());

        // Private dataset excluded
        for (DatasetSummaryDto item : resp.getItems()) {
            assertNotEquals(privateDatasetId, item.getId());
        }

        // Top 3 must have 2 stars
        assertEquals(2, resp.getItems().get(0).getStarCount());
        assertEquals(2, resp.getItems().get(1).getStarCount());
        assertEquals(2, resp.getItems().get(2).getStarCount());

        // Zero star datasets must also be included in page 1 if needed to fill up to 10
        long minStar = resp.getItems().get(resp.getItems().size() - 1).getStarCount();
        assertEquals(0, minStar, "Neutral ranks 4-10 include 0 stars to fill top 10");
    }

    // =========================================================================
    // 3. Trial Unauthenticated Access
    // =========================================================================
    @Test
    @Order(3)
    @DisplayName("Unauthenticated Trial client can query both TOP_STAR and TOP_USAGE public rankings")
    void testTrialUnauthenticatedCanQueryBothRankings() throws Exception {
        // TOP_USAGE via Trial
        DatasetListRequestDto usageReq = new DatasetListRequestDto("ALL", "PUBLIC", "", 1, 10, "TOP_USAGE");
        RequestEnvelope<DatasetListRequestDto> env1 = RequestEnvelope.of(OperationType.DATASET_LIST, usageReq);
        DatasetListResponseDto usageResp = extractData(clientTrial.send(env1, OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));
        assertEquals(12, usageResp.getTotal());
        assertEquals(10, usageResp.getItems().size());
        assertEquals(100, usageResp.getItems().get(0).getUsageCount());

        // TOP_STAR via Trial
        DatasetListRequestDto starReq = new DatasetListRequestDto("ALL", "PUBLIC", "", 1, 10, "TOP_STAR");
        RequestEnvelope<DatasetListRequestDto> env2 = RequestEnvelope.of(OperationType.DATASET_LIST, starReq);
        DatasetListResponseDto starResp = extractData(clientTrial.send(env2, OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));
        assertEquals(12, starResp.getTotal());
        assertEquals(10, starResp.getItems().size());
        assertEquals(2, starResp.getItems().get(0).getStarCount());
    }

    // =========================================================================
    // 4. Read-Only Invariant: No Increment on Querying Rankings
    // =========================================================================
    @Test
    @Order(4)
    @DisplayName("Viewing rankings via DATASET_LIST never increments usage_count or modifies star state")
    void testRankingQueriesDoNotIncrementUsageCount() throws Exception {
        String targetId = publicDatasetIds.get(0);

        long beforeUsage;
        try (Connection conn = appPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT usage_count FROM " + DatabaseMigrator.quoteIdentifier(testSchema) + ".datasets WHERE id = ?::uuid")) {
            ps.setString(1, targetId);
            try (var rs = ps.executeQuery()) {
                assertTrue(rs.next());
                beforeUsage = rs.getLong(1);
            }
        }

        // Repeated ranking requests
        for (int i = 0; i < 5; i++) {
            DatasetListRequestDto req = new DatasetListRequestDto("ALL", "PUBLIC", "", 1, 10, "TOP_USAGE");
            clientAuthor.send(RequestEnvelope.of(OperationType.DATASET_LIST, req), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS);
            clientTrial.send(RequestEnvelope.of(OperationType.DATASET_LIST, req), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS);
        }

        long afterUsage;
        try (Connection conn = appPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT usage_count FROM " + DatabaseMigrator.quoteIdentifier(testSchema) + ".datasets WHERE id = ?::uuid")) {
            ps.setString(1, targetId);
            try (var rs = ps.executeQuery()) {
                assertTrue(rs.next());
                afterUsage = rs.getLong(1);
            }
        }

        assertEquals(beforeUsage, afterUsage, "usage_count must be completely unmodified by ranking queries");
    }

    // =========================================================================
    // 5. Star & DATASET_LOAD Idempotency Regressions
    // =========================================================================
    @Test
    @Order(5)
    @DisplayName("Star SET and DATASET_LOAD idempotency preserves single increment and updates TOP_USAGE")
    void testDatasetStarAndLoadIdempotencyRegression() throws Exception {
        String testTargetId = publicDatasetIds.get(4); // initial usage 60

        // 1. Star SET idempotency
        DatasetSetStarResponseDto starResp1 = setStar(clientFan, testTargetId, true);
        assertTrue(starResp1.isStarred());
        long starCount1 = starResp1.getStarCount();

        // Repeat SET true -> same count, idempotent
        DatasetSetStarResponseDto starResp2 = setStar(clientFan, testTargetId, true);
        assertTrue(starResp2.isStarred());
        assertEquals(starCount1, starResp2.getStarCount(), "Duplicate star SET must be idempotent");

        // 2. DATASET_LOAD idempotency
        String idemKey = "load-idem-" + UUID.randomUUID();
        DatasetLoadRequestDto loadReq = new DatasetLoadRequestDto(testTargetId, idemKey);

        DatasetDetailDto loaded1 = extractData(clientAuthor.send(RequestEnvelope.of(OperationType.DATASET_LOAD, loadReq), OperationType.DATASET_LOAD).get(10, TimeUnit.SECONDS));
        assertEquals(61, loaded1.getUsageCount(), "First load must increment usage from 60 to 61");

        // Repeat load with identical idempotency key -> cached replay, no double increment
        DatasetDetailDto loaded2 = extractData(clientAuthor.send(RequestEnvelope.of(OperationType.DATASET_LOAD, loadReq), OperationType.DATASET_LOAD).get(10, TimeUnit.SECONDS));
        assertEquals(61, loaded2.getUsageCount(), "Replayed load must not double increment usage");

        // Check TOP_USAGE ranking reflects 61 immediately
        DatasetListRequestDto listReq = new DatasetListRequestDto("ALL", "PUBLIC", "", 1, 10, "TOP_USAGE");
        DatasetListResponseDto listResp = extractData(clientAuthor.send(RequestEnvelope.of(OperationType.DATASET_LIST, listReq), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));
        DatasetSummaryDto updatedSummary = listResp.getItems().stream()
                .filter(it -> it.getId().equals(testTargetId))
                .findFirst()
                .orElseThrow();
        assertEquals(61, updatedSummary.getUsageCount(), "Authoritative TOP_USAGE must reflect incremented load count");
    }

    // =========================================================================
    // 6. Tie-breaker d.id DESC when usage_count and created_at are identical
    // =========================================================================
    @Test
    @Order(6)
    @DisplayName("TOP_USAGE tie breaker falls back to id DESC when usage_count and created_at are identical")
    void testTopUsageTieBreakingByIdDesc() throws Exception {
        String id1 = publicDatasetIds.get(7);
        String id2 = publicDatasetIds.get(8);

        // Update both to have identical usage_count and identical created_at
        java.sql.Timestamp identicalTime = java.sql.Timestamp.valueOf("2026-05-01 10:00:00");
        long identicalUsage = 444L;

        try (Connection conn = appPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE " + DatabaseMigrator.quoteIdentifier(testSchema) +
                             ".datasets SET usage_count = ?, created_at = ? WHERE id = ?::uuid")) {
            ps.setLong(1, identicalUsage);
            ps.setTimestamp(2, identicalTime);
            ps.setString(3, id1);
            ps.executeUpdate();

            ps.setLong(1, identicalUsage);
            ps.setTimestamp(2, identicalTime);
            ps.setString(3, id2);
            ps.executeUpdate();
        }

        // Query TOP_USAGE
        DatasetListRequestDto req = new DatasetListRequestDto("ALL", "PUBLIC", "", 1, 10, "TOP_USAGE");
        DatasetListResponseDto resp = extractData(clientAuthor.send(RequestEnvelope.of(OperationType.DATASET_LIST, req), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));

        int idx1 = -1;
        int idx2 = -1;
        for (int i = 0; i < resp.getItems().size(); i++) {
            if (resp.getItems().get(i).getId().equals(id1)) idx1 = i;
            if (resp.getItems().get(i).getId().equals(id2)) idx2 = i;
        }

        assertTrue(idx1 >= 0 && idx2 >= 0, "Both identical usage+time datasets must appear in top 10");

        // The larger UUID string (lexicographically / UUID DESC) must come first (lower index)
        if (id1.compareTo(id2) > 0) {
            assertTrue(idx1 < idx2, "d.id DESC: larger UUID id1 must appear before id2");
        } else {
            assertTrue(idx2 < idx1, "d.id DESC: larger UUID id2 must appear before id1");
        }
    }

    // =========================================================================
    // Helper Methods
    // =========================================================================

    private static ClientAsyncTransport createClient() {
        ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin());
        return new ClientAsyncTransport(clientConfig);
    }

    private static void authenticateClient(ClientAsyncTransport client, String username) throws Exception {
        RegisterRequestDto regReq = new RegisterRequestDto(username, PASSWORD, "User " + username, "Nam", "2000-01-01");
        RequestEnvelope<RegisterRequestDto> regEnv = RequestEnvelope.of(OperationType.AUTH_REGISTER, regReq);
        ResponseEnvelope<?> regResp = client.send(regEnv, OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);
        assertTrue(regResp.isOk(), "Register must succeed: " + (regResp.getError() != null ? regResp.getError().getMessage() : ""));

        LoginRequestDto loginReq = new LoginRequestDto(username, PASSWORD);
        RequestEnvelope<LoginRequestDto> loginEnv = RequestEnvelope.of(OperationType.AUTH_LOGIN, loginReq);
        ResponseEnvelope<?> loginResp = client.send(loginEnv, OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);
        assertTrue(loginResp.isOk(), "Login must succeed");
    }

    private static DatasetDetailDto createDataset(ClientAsyncTransport client, String type, String title, String desc,
                                                  String vis, String canonical, Map<String, Object> meta) throws Exception {
        DatasetCreateRequestDto req = new DatasetCreateRequestDto(
                "create-" + UUID.randomUUID(), type, title, desc, vis, canonical, meta
        );
        return extractData(client.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS));
    }

    private static DatasetSetStarResponseDto setStar(ClientAsyncTransport client, String datasetId, boolean starred) throws Exception {
        DatasetSetStarRequestDto req = new DatasetSetStarRequestDto(datasetId, starred);
        return extractData(client.send(RequestEnvelope.of(OperationType.DATASET_SET_STAR, req), OperationType.DATASET_SET_STAR).get(10, TimeUnit.SECONDS));
    }

    @SuppressWarnings("unchecked")
    private static <T> T extractData(ResponseEnvelope<?> resp) {
        assertNotNull(resp);
        assertTrue(resp.isOk(), "Response must be OK: " + (resp.getError() != null ? resp.getError().getMessage() : ""));
        return (T) resp.getData();
    }

    private static String validGraphCanonical() {
        return """
                {
                  "nodes": ["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                  "edges": [
                    ["V0","V1",2],["V1","V2",1],["V2","V3",3],["V3","V4",1],
                    ["V4","V5",4],["V5","V6",2],["V6","V7",1],["V7","V8",3],
                    ["V8","V9",2],["V0","V2",5]
                  ],
                  "source": "V0",
                  "destination": "V9"
                }""";
    }

    private static String validCpuCanonical() {
        return """
                {
                  "processes": [
                    {"name":"P1","arrival":0,"burst":6,"priority":2},
                    {"name":"P2","arrival":1,"burst":2,"priority":1},
                    {"name":"P3","arrival":2,"burst":1,"priority":3},
                    {"name":"P4","arrival":3,"burst":3,"priority":4}
                  ]
                }""";
    }
}
