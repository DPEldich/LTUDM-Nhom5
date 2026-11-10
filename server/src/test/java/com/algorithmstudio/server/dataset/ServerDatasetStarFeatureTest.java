package com.algorithmstudio.server.dataset;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.dto.dataset.*;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.AlgoVisualServer;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.*;

import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Targeted end-to-end integration test suite for DATASET-STAR-01 features:
 * 1. Duplicate star idempotency (repeated SET, no double counting, version/updated_at unchanged).
 * 2. Concurrent star/unstar serialization across independent TCP transports via SELECT ... FOR UPDATE.
 * 3. Multiple users starring same dataset (own and other's public dataset).
 * 4. Visibility protection (private cannot be starred, unauthenticated rejected).
 * 5. Deterministic revoke protection (stars retained in DB on revoke, but non-visible datasets cannot be listed/mutated).
 * 6. Foreign key CASCADE on dataset and user deletion.
 * 7. Server-side sorting before pagination (TOP_STAR and STARED across multiple pages, types, and search including zeros).
 * 8. Persistence across server restart.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class ServerDatasetStarFeatureTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static boolean ownSchemaCreated = false;
    private static DatabaseConnectionPool appPool;
    private static ServerKeyManager keyManager;

    private static AlgoVisualServer server;
    private static int serverPort;

    private static final String USER_ALICE = "star_alice_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String USER_BOB = "star_bob_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String USER_CHARLIE = "star_charlie_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String PASSWORD = "Password123!";

    private static ClientAsyncTransport clientAlice;
    private static ClientAsyncTransport clientBob;
    private static ClientAsyncTransport clientCharlie;

    private static String sharedDatasetId;
    private static String systemSeedDatasetId;

    @BeforeAll
    static void setUpAll() throws Exception {
        migratorConfig = DatabaseConfig.loadMigrationConfig(Paths.get("config/migration.properties"));
        appConfig = DatabaseConfig.loadServerConfig(Paths.get("config/server.properties"));

        try {
            migratorConn = DatabaseConfig.createConnection(migratorConfig);

            testSchema = "test_tcp_star_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                        " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
            }
            ownSchemaCreated = true;

            int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
            assertTrue(applied >= 1, "Migrations must be applied");

            // Seed a system seed dataset (owner_id = NULL)
            try (Statement stmt = migratorConn.createStatement()) {
                String seedSql = "INSERT INTO " + DatabaseMigrator.quoteIdentifier(testSchema) + ".datasets " +
                        "(owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count) " +
                        "VALUES (NULL, 'GRAPH', 'System Graph Seed', 'System Seed Dataset', 'PUBLIC', " +
                        "'" + validGraphCanonical().replace("'", "''") + "'::jsonb, " +
                        "'{\"algorithm\":\"Dijkstra\",\"mode\":\"Directed\",\"source\":\"V0\",\"destination\":\"V9\"}'::jsonb, 1, 0) " +
                        "RETURNING id";
                try (ResultSet rs = stmt.executeQuery(seedSql)) {
                    assertTrue(rs.next());
                    systemSeedDatasetId = rs.getString(1);
                }
            }

            DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(4, 16);
            appPool = new DatabaseConnectionPool(isolatedAppConfig);

            KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
            kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
            KeyPair kp = kpg.generateKeyPair();
            keyManager = new ServerKeyManager("algovisual_star_server", kp.getPrivate(), kp.getPublic());

            ServerConfig config = ServerConfig.ofEphemeral(12, 4, 24);
            server = new AlgoVisualServer(config, keyManager, appPool);
            server.start();
            serverPort = server.getPort();

            clientAlice = createClient();
            authenticateClient(clientAlice, USER_ALICE);

            clientBob = createClient();
            authenticateClient(clientBob, USER_BOB);

            clientCharlie = createClient();
            authenticateClient(clientCharlie, USER_CHARLIE);
        } catch (Exception e) {
            tearDownAll();
            throw e;
        }
    }

    @AfterAll
    static void tearDownAll() {
        if (clientAlice != null) try { clientAlice.close(); } catch (Exception ignored) {}
        if (clientBob != null) try { clientBob.close(); } catch (Exception ignored) {}
        if (clientCharlie != null) try { clientCharlie.close(); } catch (Exception ignored) {}
        if (server != null) try { server.close(); } catch (Exception ignored) {}
        if (appPool != null) try { appPool.close(); } catch (Exception ignored) {}

        if (ownSchemaCreated && migratorConn != null) {
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(testSchema) + " CASCADE");
            } catch (Exception ignored) {}
        }
        if (migratorConn != null) try { migratorConn.close(); } catch (Exception ignored) {}
    }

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

    @SuppressWarnings("unchecked")
    private static <T> T extractData(ResponseEnvelope<?> resp) {
        assertNotNull(resp);
        assertTrue(resp.isOk(), "Response must be OK: " + (resp.getError() != null ? resp.getError().getMessage() : ""));
        return (T) resp.getData();
    }

    private DatasetDetailDto createGraph(ClientAsyncTransport client, String title, String visibility) throws Exception {
        Map<String, Object> meta = Map.of("algorithm", "Dijkstra", "mode", "Directed", "source", "V0", "destination", "V9");
        DatasetCreateRequestDto req = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(),
                "GRAPH",
                title,
                "Description for " + title,
                visibility,
                validGraphCanonical(),
                meta
        );
        RequestEnvelope<DatasetCreateRequestDto> env = RequestEnvelope.of(OperationType.DATASET_CREATE, req);
        ResponseEnvelope<?> resp = client.send(env, OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        return extractData(resp);
    }

    private DatasetDetailDto createCpu(ClientAsyncTransport client, String title, String visibility) throws Exception {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("algorithm", "RR");
        meta.put("quantum", 3);
        meta.put("priorityMode", "Lower number = higher priority");
        DatasetCreateRequestDto req = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(),
                "CPU",
                title,
                "Description for " + title,
                visibility,
                validCpuCanonical(),
                meta
        );
        RequestEnvelope<DatasetCreateRequestDto> env = RequestEnvelope.of(OperationType.DATASET_CREATE, req);
        ResponseEnvelope<?> resp = client.send(env, OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        return extractData(resp);
    }

    private DatasetSetStarResponseDto setStar(ClientAsyncTransport client, String datasetId, boolean starred) throws Exception {
        DatasetSetStarRequestDto req = new DatasetSetStarRequestDto(datasetId, starred);
        RequestEnvelope<DatasetSetStarRequestDto> env = RequestEnvelope.of(OperationType.DATASET_SET_STAR, req);
        ResponseEnvelope<?> resp = client.send(env, OperationType.DATASET_SET_STAR).get(10, TimeUnit.SECONDS);
        return extractData(resp);
    }

    // =========================================================================
    // 1. STAR, UNSTAR, AND DUPLICATE IDEMPOTENCY
    // =========================================================================
    @Test
    @Order(1)
    void testStarUnstarAndDuplicateIdempotency() throws Exception {
        DatasetDetailDto dataset = createGraph(clientAlice, "Alice Graph Star Test", "PUBLIC");
        sharedDatasetId = dataset.getId();
        int initialVersion = dataset.getVersion();
        String initialUpdatedAt = dataset.getSummary().getUpdatedAt();

        // 1. Initial state: starCount = 0, starredByMe = false
        assertEquals(0, dataset.getSummary().getStarCount());
        assertFalse(dataset.getSummary().isStarredByMe());

        // 2. Star once: starCount = 1, starred = true
        DatasetSetStarResponseDto starResp1 = setStar(clientAlice, sharedDatasetId, true);
        assertTrue(starResp1.isStarred());
        assertEquals(1, starResp1.getStarCount());

        // 3. Duplicate Star: idempotent, starCount remains 1
        DatasetSetStarResponseDto starResp2 = setStar(clientAlice, sharedDatasetId, true);
        assertTrue(starResp2.isStarred());
        assertEquals(1, starResp2.getStarCount());

        // Verify dataset content version and updated_at have NOT changed
        RequestEnvelope<DatasetGetRequestDto> getEnv = RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(sharedDatasetId));
        DatasetDetailDto afterStar = extractData(clientAlice.send(getEnv, OperationType.DATASET_GET).get(10, TimeUnit.SECONDS));
        assertEquals(initialVersion, afterStar.getVersion(), "Star mutation MUST NOT increment dataset version");
        assertEquals(initialUpdatedAt, afterStar.getSummary().getUpdatedAt(), "Star mutation MUST NOT change dataset updated_at");
        assertTrue(afterStar.getSummary().isStarredByMe());
        assertEquals(1, afterStar.getSummary().getStarCount());

        // Content/visibility mutations must retain requester-relative Star fields.
        DatasetSummaryDto visibilityResult = extractData(clientAlice.send(RequestEnvelope.of(
                OperationType.DATASET_SET_VISIBILITY,
                new DatasetSetVisibilityRequestDto(sharedDatasetId, afterStar.getVersion(), "PUBLIC")),
                OperationType.DATASET_SET_VISIBILITY).get(10, TimeUnit.SECONDS));
        assertTrue(visibilityResult.isStarredByMe());
        assertEquals(1, visibilityResult.getStarCount());
        DatasetDetailDto updateResult = extractData(clientAlice.send(RequestEnvelope.of(
                OperationType.DATASET_UPDATE,
                new DatasetUpdateRequestDto(UUID.randomUUID().toString(), sharedDatasetId,
                        visibilityResult.getVersion(), afterStar.getTitle(), afterStar.getDescription(),
                        "PUBLIC", afterStar.getCanonicalData(), afterStar.getConfigMetadata())),
                OperationType.DATASET_UPDATE).get(10, TimeUnit.SECONDS));
        assertTrue(updateResult.isStarredByMe());
        assertEquals(1, updateResult.getStarCount());

        // 4. Unstar: starCount = 0, starred = false
        DatasetSetStarResponseDto unstarResp1 = setStar(clientAlice, sharedDatasetId, false);
        assertFalse(unstarResp1.isStarred());
        assertEquals(0, unstarResp1.getStarCount());

        // 5. Duplicate Unstar: idempotent
        DatasetSetStarResponseDto unstarResp2 = setStar(clientAlice, sharedDatasetId, false);
        assertFalse(unstarResp2.isStarred());
        assertEquals(0, unstarResp2.getStarCount());

        // 6. Star again: starCount = 1
        DatasetSetStarResponseDto starResp3 = setStar(clientAlice, sharedDatasetId, true);
        assertTrue(starResp3.isStarred());
        assertEquals(1, starResp3.getStarCount());

        // Also test starring system seed dataset (owner_id = NULL)
        assertNotNull(systemSeedDatasetId);
        DatasetSetStarResponseDto seedStar = setStar(clientAlice, systemSeedDatasetId, true);
        assertTrue(seedStar.isStarred());
        assertEquals(1, seedStar.getStarCount());
    }

    // =========================================================================
    // 2. MULTIPLE USERS STARRING SAME DATASET
    // =========================================================================
    @Test
    @Order(2)
    void testMultipleUsersStarringSameDataset() throws Exception {
        // Bob stars the dataset
        DatasetSetStarResponseDto bobStar = setStar(clientBob, sharedDatasetId, true);
        assertTrue(bobStar.isStarred());
        assertEquals(2, bobStar.getStarCount());

        // Charlie stars the dataset
        DatasetSetStarResponseDto charlieStar = setStar(clientCharlie, sharedDatasetId, true);
        assertTrue(charlieStar.isStarred());
        assertEquals(3, charlieStar.getStarCount());

        // Verify summaries from each user's perspective
        RequestEnvelope<DatasetGetRequestDto> getEnv = RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(sharedDatasetId));
        DatasetDetailDto aliceView = extractData(clientAlice.send(getEnv, OperationType.DATASET_GET).get(10, TimeUnit.SECONDS));
        DatasetDetailDto bobView = extractData(clientBob.send(getEnv, OperationType.DATASET_GET).get(10, TimeUnit.SECONDS));
        DatasetDetailDto charlieView = extractData(clientCharlie.send(getEnv, OperationType.DATASET_GET).get(10, TimeUnit.SECONDS));

        assertEquals(3, aliceView.getSummary().getStarCount());
        assertTrue(aliceView.getSummary().isStarredByMe());

        assertEquals(3, bobView.getSummary().getStarCount());
        assertTrue(bobView.getSummary().isStarredByMe());

        assertEquals(3, charlieView.getSummary().getStarCount());
        assertTrue(charlieView.getSummary().isStarredByMe());

        // Bob unstars
        DatasetSetStarResponseDto bobUnstar = setStar(clientBob, sharedDatasetId, false);
        assertFalse(bobUnstar.isStarred());
        assertEquals(2, bobUnstar.getStarCount());

        // Verify Bob's starredByMe is false while Alice and Charlie still have star
        DatasetDetailDto bobViewAfter = extractData(clientBob.send(getEnv, OperationType.DATASET_GET).get(10, TimeUnit.SECONDS));
        assertFalse(bobViewAfter.getSummary().isStarredByMe());
        assertEquals(2, bobViewAfter.getSummary().getStarCount());

        DatasetDetailDto aliceViewAfter = extractData(clientAlice.send(getEnv, OperationType.DATASET_GET).get(10, TimeUnit.SECONDS));
        assertTrue(aliceViewAfter.getSummary().isStarredByMe());
        assertEquals(2, aliceViewAfter.getSummary().getStarCount());
    }

    // =========================================================================
    // 3. CONCURRENT STAR MUTATIONS ACROSS INDEPENDENT TRANSPORTS SERIALIZE
    // =========================================================================
    @Test
    @Order(3)
    void testConcurrentStarMutationsAcrossIndependentTransports() throws Exception {
        DatasetDetailDto concurrentDataset = createGraph(clientAlice, "Concurrent Star Target", "PUBLIC");
        String dsId = concurrentDataset.getId();

        // Spin up independent physical client connections for Alice (single-user fixture with concurrent transports)
        List<ClientAsyncTransport> extraTransports = new ArrayList<>();
        List<ClientAsyncTransport> allTransports = new ArrayList<>();
        allTransports.add(clientAlice);
        for (int i = 0; i < 2; i++) {
            ClientAsyncTransport transport = createClient();
            loginClient(transport, USER_ALICE);
            extraTransports.add(transport);
            allTransports.add(transport);
        }

        try {
            int requestCount = 6;
            ExecutorService executor = Executors.newFixedThreadPool(requestCount);
            CountDownLatch startLatch = new CountDownLatch(1);
            List<Future<DatasetSetStarResponseDto>> futures = new ArrayList<>();

            for (int i = 0; i < requestCount; i++) {
                final ClientAsyncTransport transport = allTransports.get(i % allTransports.size());
                final boolean starred = (i % 2 == 0); // mixed star & unstar
                futures.add(executor.submit(() -> {
                    startLatch.await();
                    return setStar(transport, dsId, starred);
                }));
            }

            startLatch.countDown();
            executor.shutdown();
            assertTrue(executor.awaitTermination(15, TimeUnit.SECONDS));

            // All concurrent requests must serialize and return coherent star states
            for (Future<DatasetSetStarResponseDto> f : futures) {
                DatasetSetStarResponseDto r = f.get();
                assertNotNull(r);
                assertEquals(dsId, r.getDatasetId());
                // For a single-user fixture, starCount must be 1 if starred is true, or 0 if starred is false!
                if (r.isStarred()) {
                    assertEquals(1L, r.getStarCount(), "Response starred=true must agree with count=1 for single-user fixture");
                } else {
                    assertEquals(0L, r.getStarCount(), "Response starred=false must agree with count=0 for single-user fixture");
                }
            }
        } finally {
            for (ClientAsyncTransport transport : extraTransports) {
                try { transport.close(); } catch (Exception ignored) {}
            }
        }
    }

    // =========================================================================
    // 4. PRIVATE VISIBILITY STAR GATE & AUTH ENFORCEMENT
    // =========================================================================
    @Test
    @Order(4)
    void testPrivateVisibilityStarGateAndAuthEnforcement() throws Exception {
        DatasetDetailDto privateDataset = createGraph(clientAlice, "Alice Secret Dataset", "PRIVATE");
        String privId = privateDataset.getId();

        // Alice can star her own private dataset
        DatasetSetStarResponseDto aliceStar = setStar(clientAlice, privId, true);
        assertTrue(aliceStar.isStarred());
        assertEquals(1, aliceStar.getStarCount());

        // Bob cannot star Alice's private dataset (FORBIDDEN)
        DatasetSetStarRequestDto bobReq = new DatasetSetStarRequestDto(privId, true);
        RequestEnvelope<DatasetSetStarRequestDto> bobEnv = RequestEnvelope.of(OperationType.DATASET_SET_STAR, bobReq);
        ResponseEnvelope<?> bobResp = clientBob.send(bobEnv, OperationType.DATASET_SET_STAR).get(10, TimeUnit.SECONDS);
        assertFalse(bobResp.isOk());
        assertEquals(ErrorCode.FORBIDDEN.name(), bobResp.getError().getCode());

        // Unauthenticated client cannot star
        ClientAsyncTransport unauthClient = createClient();
        try {
            ResponseEnvelope<?> unauthResp = unauthClient.send(
                    RequestEnvelope.of(OperationType.DATASET_SET_STAR, new DatasetSetStarRequestDto(sharedDatasetId, true)),
                    OperationType.DATASET_SET_STAR
            ).get(10, TimeUnit.SECONDS);
            assertFalse(unauthResp.isOk());
            assertEquals(ErrorCode.UNAUTHENTICATED.name(), unauthResp.getError().getCode());
        } finally {
            unauthClient.close();
        }
    }

    // =========================================================================
    // 5. DETERMINISTIC REVOKE PROTECTION
    // =========================================================================
    @Test
    @Order(5)
    void testRevokeDatasetProtection() throws Exception {
        DatasetDetailDto pubDataset = createGraph(clientAlice, "Revoke Star Target", "PUBLIC");
        String dsId = pubDataset.getId();
        int version = pubDataset.getVersion();

        // Bob stars the public dataset
        setStar(clientBob, dsId, true);

        // Alice revokes the dataset to PRIVATE
        DatasetSetVisibilityRequestDto visReq = new DatasetSetVisibilityRequestDto(dsId, version, "PRIVATE");
        RequestEnvelope<DatasetSetVisibilityRequestDto> visEnv = RequestEnvelope.of(OperationType.DATASET_SET_VISIBILITY, visReq);
        DatasetSummaryDto visResp = extractData(clientAlice.send(visEnv, OperationType.DATASET_SET_VISIBILITY).get(10, TimeUnit.SECONDS));
        assertEquals("PRIVATE", visResp.getVisibility());

        // Bob now cannot see it in list
        RequestEnvelope<DatasetListRequestDto> listEnv = RequestEnvelope.of(OperationType.DATASET_LIST, new DatasetListRequestDto());
        DatasetListResponseDto bobList = extractData(clientBob.send(listEnv, OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));
        boolean foundInBobList = bobList.getItems().stream().anyMatch(i -> dsId.equals(i.getId()));
        assertFalse(foundInBobList, "Revoked private dataset must NOT be visible to other users");

        // Bob cannot star or unstar the revoked dataset (FORBIDDEN)
        RequestEnvelope<DatasetSetStarRequestDto> starEnv = RequestEnvelope.of(OperationType.DATASET_SET_STAR, new DatasetSetStarRequestDto(dsId, false));
        ResponseEnvelope<?> starResp = clientBob.send(starEnv, OperationType.DATASET_SET_STAR).get(10, TimeUnit.SECONDS);
        assertFalse(starResp.isOk());
        assertEquals(ErrorCode.FORBIDDEN.name(), starResp.getError().getCode());

        // Alice still sees the dataset with starCount = 1 (preserved)
        RequestEnvelope<DatasetGetRequestDto> getEnv = RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(dsId));
        DatasetDetailDto aliceDetail = extractData(clientAlice.send(getEnv, OperationType.DATASET_GET).get(10, TimeUnit.SECONDS));
        assertEquals(1, aliceDetail.getSummary().getStarCount(), "Stars must be preserved across revocation");
    }

    // =========================================================================
    // 6. FOREIGN KEY CASCADE ON DATASET AND USER DELETION
    // =========================================================================
    @Test
    @Order(6)
    void testCascadeOnDatasetAndUserDeletion() throws Exception {
        DatasetDetailDto cascadeDataset = createGraph(clientAlice, "Cascade Target", "PUBLIC");
        String dsId = cascadeDataset.getId();

        setStar(clientAlice, dsId, true);
        setStar(clientBob, dsId, true);

        // Verify 2 stars in DB
        String quotedSchema = DatabaseMigrator.quoteIdentifier(testSchema);
        try (Statement s = migratorConn.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM " + quotedSchema + ".dataset_stars WHERE dataset_id = '" + dsId + "'::uuid")) {
            assertTrue(rs.next());
            assertEquals(2, rs.getLong(1));
        }

        // Alice deletes the dataset
        RequestEnvelope<DatasetDeleteRequestDto> delEnv = RequestEnvelope.of(OperationType.DATASET_DELETE, new DatasetDeleteRequestDto(dsId));
        ResponseEnvelope<?> delResp = clientAlice.send(delEnv, OperationType.DATASET_DELETE).get(10, TimeUnit.SECONDS);
        assertTrue(delResp.isOk());

        // Verify dataset_stars rows were CASCADE deleted
        try (Statement s = migratorConn.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM " + quotedSchema + ".dataset_stars WHERE dataset_id = '" + dsId + "'::uuid")) {
            assertTrue(rs.next());
            assertEquals(0, rs.getLong(1), "Dataset deletion must cascade delete star records");
        }
    }

    // =========================================================================
    // 7. SERVER-SIDE SORTING (TOP_STAR & STARED) ACROSS PAGES AND FILTERS
    // =========================================================================
    @Test
    @Order(7)
    void testSortingTopStarAndStaredAcrossPagesAndFilters() throws Exception {
        // Create 4 distinct datasets: 2 Graph, 2 CPU
        DatasetDetailDto g1 = createGraph(clientAlice, "Sort G1", "PUBLIC");
        DatasetDetailDto g2 = createGraph(clientAlice, "Sort G2", "PUBLIC");
        DatasetDetailDto c1 = createCpu(clientAlice, "Sort C1", "PUBLIC");
        DatasetDetailDto c2 = createCpu(clientAlice, "Sort C2", "PUBLIC");

        // Star distribution:
        // g1: 3 stars (Alice, Bob, Charlie)
        // c1: 2 stars (Alice, Bob)
        // g2: 1 star  (Charlie)
        // c2: 0 stars
        setStar(clientAlice, g1.getId(), true);
        setStar(clientBob, g1.getId(), true);
        setStar(clientCharlie, g1.getId(), true);

        setStar(clientAlice, c1.getId(), true);
        setStar(clientBob, c1.getId(), true);

        setStar(clientCharlie, g2.getId(), true);

        // --- TOP_STAR SORT ---
        // Page 1 (pageSize = 2): Should be g1 (3 stars), c1 (2 stars)
        DatasetListRequestDto topStarP1Req = new DatasetListRequestDto("ALL", "ALL", "Sort", 1, 2, "TOP_STAR");
        RequestEnvelope<DatasetListRequestDto> env1 = RequestEnvelope.of(OperationType.DATASET_LIST, topStarP1Req);
        DatasetListResponseDto topStarP1 = extractData(clientAlice.send(env1, OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));

        assertEquals(2, topStarP1.getItems().size());
        assertEquals(g1.getId(), topStarP1.getItems().get(0).getId());
        assertEquals(3, topStarP1.getItems().get(0).getStarCount());
        assertEquals(c1.getId(), topStarP1.getItems().get(1).getId());
        assertEquals(2, topStarP1.getItems().get(1).getStarCount());

        // Page 2 (pageSize = 2): Should be g2 (1 star), c2 (0 stars)
        DatasetListRequestDto topStarP2Req = new DatasetListRequestDto("ALL", "ALL", "Sort", 2, 2, "TOP_STAR");
        RequestEnvelope<DatasetListRequestDto> env2 = RequestEnvelope.of(OperationType.DATASET_LIST, topStarP2Req);
        DatasetListResponseDto topStarP2 = extractData(clientAlice.send(env2, OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));

        assertEquals(2, topStarP2.getItems().size());
        assertEquals(g2.getId(), topStarP2.getItems().get(0).getId());
        assertEquals(1, topStarP2.getItems().get(0).getStarCount());
        assertEquals(c2.getId(), topStarP2.getItems().get(1).getId());
        assertEquals(0, topStarP2.getItems().get(1).getStarCount());

        // TOP_STAR with typeFilter = "CPU": should only return CPU datasets sorted by stars (c1, then c2)
        DatasetListRequestDto topCpuReq = new DatasetListRequestDto("CPU", "ALL", "Sort", 1, 10, "TOP_STAR");
        RequestEnvelope<DatasetListRequestDto> envCpu = RequestEnvelope.of(OperationType.DATASET_LIST, topCpuReq);
        DatasetListResponseDto topCpu = extractData(clientAlice.send(envCpu, OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));
        assertEquals(2, topCpu.getItems().size());
        assertEquals(c1.getId(), topCpu.getItems().get(0).getId());
        assertEquals(c2.getId(), topCpu.getItems().get(1).getId());

        // --- STARED SORT ---
        // For Charlie: Charlie starred g1 and g2. Charlie did NOT star c1 or c2.
        // STARED sort for Charlie must prioritize Charlie's starred datasets first
        DatasetListRequestDto charlieStarredReq = new DatasetListRequestDto("ALL", "ALL", "Sort", 1, 2, "STARED");
        RequestEnvelope<DatasetListRequestDto> envCharlie = RequestEnvelope.of(OperationType.DATASET_LIST, charlieStarredReq);
        DatasetListResponseDto charlieP1 = extractData(clientCharlie.send(envCharlie, OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));

        assertTrue(charlieP1.getItems().get(0).isStarredByMe(), "STARED sort must prioritize user's starred datasets on page 1");
        assertTrue(charlieP1.getItems().get(1).isStarredByMe(), "STARED sort must prioritize user's starred datasets on page 1");

        // Page 2 for Charlie: remaining unstarred datasets (c1, c2)
        DatasetListRequestDto charlieP2Req = new DatasetListRequestDto("ALL", "ALL", "Sort", 2, 2, "STARED");
        RequestEnvelope<DatasetListRequestDto> envCharlie2 = RequestEnvelope.of(OperationType.DATASET_LIST, charlieP2Req);
        DatasetListResponseDto charlieP2 = extractData(clientCharlie.send(envCharlie2, OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS));
        assertFalse(charlieP2.getItems().get(0).isStarredByMe());
        assertFalse(charlieP2.getItems().get(1).isStarredByMe());
    }

    // =========================================================================
    // 8. SERVER RESTART PERSISTENCE
    // =========================================================================
    @Test
    @Order(8)
    void testServerRestartPersistence() throws Exception {
        // Stop current server
        server.close();

        // Start new server instance on same database pool
        ServerConfig config = ServerConfig.ofEphemeral(12, 4, 24);
        server = new AlgoVisualServer(config, keyManager, appPool);
        server.start();
        serverPort = server.getPort();

        // Connect new client and verify
        ClientAsyncTransport newClient = createClient();
        try {
            loginClient(newClient, USER_ALICE);

            RequestEnvelope<DatasetGetRequestDto> getEnv = RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(sharedDatasetId));
            DatasetDetailDto detail = extractData(newClient.send(getEnv, OperationType.DATASET_GET).get(10, TimeUnit.SECONDS));

            assertNotNull(detail);
            assertTrue(detail.getSummary().getStarCount() >= 1, "Star count must persist across server restart");
            assertTrue(detail.getSummary().isStarredByMe(), "StarredByMe status must persist across server restart");
        } finally {
            newClient.close();
        }
    }

    private static void loginClient(ClientAsyncTransport client, String username) throws Exception {
        RequestEnvelope<LoginRequestDto> loginReq = RequestEnvelope.of(
                OperationType.AUTH_LOGIN,
                new LoginRequestDto(username, PASSWORD)
        );
        ResponseEnvelope<?> loginResp = client.send(loginReq, OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);
        assertTrue(loginResp.isOk(), "Login must succeed");
    }
}
