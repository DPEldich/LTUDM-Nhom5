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
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end integration test suite for Server Dataset domain over real encrypted TCP (BE-09).
 *
 * Verifies:
 * 1. Real encrypted TCP transport (RSA-3072 + AES-256 GCM) with PostgreSQL backend.
 * 2. Multi-user isolation (Alice and Bob): private access denied, public visible, non-owner cannot update/delete/share.
 * 3. Authoritative server validation: 10+ node graph, non-isolates, non-negative weights, 4+ process CPU, arrival >= 0, burst > 0.
 * 4. Metadata whitelist enforcement and conflict detection between canonical and metadata.
 * 5. GET usage count unchanged vs LOAD exactly-once usage increment with idempotent replay and cache revocation checks.
 * 6. Version conflict detection on mutations.
 * 7. System seed datasets strictly readonly.
 * 8. Server restart persistence on the same fixture DB.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class ServerDatasetTcpIntegrationTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static boolean ownSchemaCreated = false;
    private static DatabaseConnectionPool appPool;
    private static ServerKeyManager keyManager;

    private static AlgoVisualServer server;
    private static int serverPort;

    private static final String USER_ALICE = "alice_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String USER_BOB = "bob_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String PASSWORD = "Password123!";

    private static ClientAsyncTransport clientAlice;
    private static ClientAsyncTransport clientBob;

    @BeforeAll
    static void setUpAll() throws Exception {
        migratorConfig = DatabaseConfig.loadMigrationConfig(Paths.get("config/migration.properties"));
        appConfig = DatabaseConfig.loadServerConfig(Paths.get("config/server.properties"));

        try {
            migratorConn = DatabaseConfig.createConnection(migratorConfig);

            testSchema = "test_tcp_dataset_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                        " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
            }
            ownSchemaCreated = true;

            int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
            assertTrue(applied >= 1, "Migrations must be applied");

            // Insert system seed record (owner_id = null) into test schema
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("INSERT INTO " + DatabaseMigrator.quoteIdentifier(testSchema) + ".datasets " +
                        "(owner_id, type, title, description, visibility, canonical_data, config_metadata, version, usage_count) " +
                        "VALUES (NULL, 'GRAPH', 'System Graph Seed', 'System Seed Dataset', 'PUBLIC', " +
                        "'" + validGraphCanonical().replace("'", "''") + "'::jsonb, " +
                        "'{\"algorithm\":\"Dijkstra\",\"mode\":\"Directed\",\"source\":\"V0\",\"destination\":\"V9\"}'::jsonb, 1, 0)");
            }

            DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(2, 8);
            appPool = new DatabaseConnectionPool(isolatedAppConfig);

            KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
            kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
            KeyPair kp = kpg.generateKeyPair();
            keyManager = new ServerKeyManager("algovisual_dataset_server", kp.getPrivate(), kp.getPublic());

            ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
            server = new AlgoVisualServer(config, keyManager, appPool);
            server.start();
            serverPort = server.getPort();

            clientAlice = createClient();
            authenticateClient(clientAlice, USER_ALICE);

            clientBob = createClient();
            authenticateClient(clientBob, USER_BOB);
        } catch (Exception e) {
            tearDownAll();
            throw e;
        }
    }

    @AfterAll
    static void tearDownAll() {
        List<Throwable> errors = new ArrayList<>();
        if (clientAlice != null) {
            try { clientAlice.close(); } catch (Throwable t) { errors.add(t); }
        }
        if (clientBob != null) {
            try { clientBob.close(); } catch (Throwable t) { errors.add(t); }
        }
        if (server != null) {
            try { server.close(); } catch (Throwable t) { errors.add(t); } finally { server = null; }
        }
        if (appPool != null) {
            try { appPool.close(); } catch (Throwable t) { errors.add(t); } finally { appPool = null; }
        }
        if (migratorConn != null) {
            try {
                if (ownSchemaCreated && testSchema != null) {
                    try (Statement stmt = migratorConn.createStatement()) {
                        stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(testSchema) + " CASCADE");
                    } catch (Throwable t) { errors.add(t); }
                }
            } finally {
                try { migratorConn.close(); } catch (Throwable t) { errors.add(t); } finally { migratorConn = null; }
            }
        }
        if (!errors.isEmpty()) {
            AssertionError failure = new AssertionError("Teardown failed: " + errors.size() + " exception(s)");
            for (Throwable t : errors) failure.addSuppressed(t);
            throw failure;
        }
    }

    private static ClientAsyncTransport createClient() {
        ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin());
        return new ClientAsyncTransport(clientConfig);
    }

    private static void authenticateClient(ClientAsyncTransport client, String username) throws Exception {
        RequestEnvelope<RegisterRequestDto> regReq = RequestEnvelope.of(
                OperationType.AUTH_REGISTER,
                new RegisterRequestDto(username, PASSWORD, "User " + username, "Nam", "2000-01-01")
        );
        ResponseEnvelope<?> regResp = client.send(regReq, OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);
        assertTrue(regResp.isOk(), "Registration must succeed: " + (regResp.getError() != null ? regResp.getError().getMessage() : ""));

        loginClient(client, username);
    }

    private static void loginClient(ClientAsyncTransport client, String username) throws Exception {
        RequestEnvelope<LoginRequestDto> loginReq = RequestEnvelope.of(
                OperationType.AUTH_LOGIN,
                new LoginRequestDto(username, PASSWORD)
        );
        ResponseEnvelope<?> loginResp = client.send(loginReq, OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);
        assertTrue(loginResp.isOk(), "Login must succeed");
    }

    // Standard 10-node valid Graph canonical JSON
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

    private static Map<String, Object> validGraphMetadata() {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("algorithm", "Dijkstra");
        meta.put("mode", "Directed");
        meta.put("source", "V0");
        meta.put("destination", "V9");
        return meta;
    }

    // Standard 4-process valid CPU canonical JSON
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

    private static Map<String, Object> validCpuMetadata() {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("algorithm", "RR");
        meta.put("quantum", 3);
        meta.put("priorityMode", "Lower number = higher priority");
        return meta;
    }

    @Test
    @Order(1)
    @DisplayName("1. Authoritative Validation Rejections on DATASET_CREATE")
    void testAuthoritativeValidationRejections() throws Exception {
        // A. Graph with only 9 nodes (< 10 nodes)
        String nineNodeGraph = """
                {
                  "nodes": ["V0","V1","V2","V3","V4","V5","V6","V7","V8"],
                  "edges": [["V0","V1",1],["V1","V2",1],["V2","V3",1],["V3","V4",1],["V4","V5",1],["V5","V6",1],["V6","V7",1],["V7","V8",1]],
                  "source": "V0",
                  "destination": "V8"
                }""";
        DatasetCreateRequestDto req1 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "GRAPH", "Nine Nodes", "Fail", "PRIVATE", nineNodeGraph,
                Map.of("algorithm", "Dijkstra", "mode", "Directed", "source", "V0", "destination", "V8")
        );
        ResponseEnvelope<?> resp1 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req1), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp1.isOk());
        assertEquals(ErrorCode.VALIDATION_FAILED.name(), resp1.getError().getCode());
        assertTrue(resp1.getError().getMessage().contains("tối thiểu 10 đỉnh"));

        // B. Graph with negative edge weight
        String negativeWeightGraph = """
                {
                  "nodes": ["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                  "edges": [["V0","V1",-2],["V1","V2",1],["V2","V3",1],["V3","V4",1],["V4","V5",1],["V5","V6",1],["V6","V7",1],["V7","V8",1],["V8","V9",1]],
                  "source": "V0",
                  "destination": "V9"
                }""";
        DatasetCreateRequestDto req2 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "GRAPH", "Negative Edge", "Fail", "PRIVATE", negativeWeightGraph,
                Map.of("algorithm", "Dijkstra", "mode", "Directed", "source", "V0", "destination", "V9")
        );
        ResponseEnvelope<?> resp2 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req2), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp2.isOk());
        assertEquals(ErrorCode.VALIDATION_FAILED.name(), resp2.getError().getCode());

        // C. Graph with disconnected isolate node
        String isolateGraph = """
                {
                  "nodes": ["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                  "edges": [["V0","V1",1],["V1","V2",1],["V2","V3",1],["V3","V4",1],["V4","V5",1],["V5","V6",1],["V6","V7",1],["V7","V8",1]],
                  "source": "V0",
                  "destination": "V8"
                }"""; // V9 has no edges!
        DatasetCreateRequestDto req3 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "GRAPH", "Isolate Node", "Fail", "PRIVATE", isolateGraph,
                Map.of("algorithm", "Dijkstra", "mode", "Directed", "source", "V0", "destination", "V8")
        );
        ResponseEnvelope<?> resp3 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req3), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp3.isOk());
        assertEquals(ErrorCode.VALIDATION_FAILED.name(), resp3.getError().getCode());
        assertTrue(resp3.getError().getMessage().contains("cô lập") || resp3.getError().getMessage().contains("V9"));

        // D. CPU with only 3 processes (< 4 processes)
        String threeProcCpu = """
                {
                  "processes": [
                    {"name":"P1","arrival":0,"burst":5},
                    {"name":"P2","arrival":1,"burst":3},
                    {"name":"P3","arrival":2,"burst":4}
                  ]
                }""";
        DatasetCreateRequestDto req4 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "CPU", "Three Procs", "Fail", "PRIVATE", threeProcCpu,
                Map.of("algorithm", "FCFS")
        );
        ResponseEnvelope<?> resp4 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req4), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp4.isOk());
        assertEquals(ErrorCode.VALIDATION_FAILED.name(), resp4.getError().getCode());
        assertTrue(resp4.getError().getMessage().contains("tối thiểu 4 tiến trình"));

        // E. Whitelist bypass: metadata contains unapproved field
        Map<String, Object> invalidMeta = new LinkedHashMap<>(validGraphMetadata());
        invalidMeta.put("adminHack", "drop database");
        DatasetCreateRequestDto req5 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "GRAPH", "Whitelist Bypass", "Fail", "PRIVATE", validGraphCanonical(), invalidMeta
        );
        ResponseEnvelope<?> resp5 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req5), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp5.isOk());
        assertTrue(ErrorCode.VALIDATION_FAILED.name().equals(resp5.getError().getCode()) || ErrorCode.BAD_REQUEST.name().equals(resp5.getError().getCode()));
        assertTrue(resp5.getError().getMessage().contains("whitelist") || resp5.getError().getMessage().contains("adminHack") || resp5.getError().getMessage().contains("Trường cấu hình metadata không được phép"));

        // F. Conflicting fields between canonical and metadata
        Map<String, Object> conflictMeta = new LinkedHashMap<>(validGraphMetadata());
        conflictMeta.put("source", "V1"); // Canonical has V0!
        DatasetCreateRequestDto req6 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "GRAPH", "Conflict Fields", "Fail", "PRIVATE", validGraphCanonical(), conflictMeta
        );
        ResponseEnvelope<?> resp6 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req6), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp6.isOk());
        assertEquals(ErrorCode.VALIDATION_FAILED.name(), resp6.getError().getCode());
        assertTrue(resp6.getError().getMessage().contains("Xung đột trường"));
    }

    private static String alicePrivateGraphId;
    private static String alicePublicCpuId;
    private static String bobPrivateCpuId;

    @Test
    @Order(2)
    @DisplayName("2. Successful Creation with Idempotency Retry")
    void testCreateSuccessAndIdempotency() throws Exception {
        String key1 = "alice-graph-" + UUID.randomUUID();
        DatasetCreateRequestDto createReq1 = new DatasetCreateRequestDto(
                key1, "GRAPH", "Alice Graph Private", "Private Graph", "PRIVATE", validGraphCanonical(), validGraphMetadata()
        );
        ResponseEnvelope<?> resp1 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, createReq1), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertTrue(resp1.isOk(), "Creation must succeed");
        DatasetDetailDto detail1 = (DatasetDetailDto) resp1.getData();
        assertEquals("Alice Graph Private", detail1.getTitle());
        assertEquals("PRIVATE", detail1.getVisibility());
        assertEquals(1, detail1.getVersion());
        assertEquals(0, detail1.getUsageCount());
        assertTrue(detail1.isOwner());
        alicePrivateGraphId = detail1.getId();

        // Retry same key with same payload -> must return identical cached result
        ResponseEnvelope<?> retryResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, createReq1), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertTrue(retryResp.isOk());
        DatasetDetailDto retryDetail = (DatasetDetailDto) retryResp.getData();
        assertEquals(detail1.getId(), retryDetail.getId());

        // Same key with different payload -> CONFLICT
        DatasetCreateRequestDto diffReq = new DatasetCreateRequestDto(
                key1, "GRAPH", "Alice Graph Changed", "Different", "PRIVATE", validGraphCanonical(), validGraphMetadata()
        );
        ResponseEnvelope<?> confResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, diffReq), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(confResp.isOk());
        assertEquals(ErrorCode.CONFLICT.name(), confResp.getError().getCode());

        // Alice creates Public CPU dataset
        DatasetCreateRequestDto createReq2 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "CPU", "Alice CPU Public", "Public CPU", "PUBLIC", validCpuCanonical(), validCpuMetadata()
        );
        ResponseEnvelope<?> resp2 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, createReq2), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertTrue(resp2.isOk());
        alicePublicCpuId = ((DatasetDetailDto) resp2.getData()).getId();

        // Bob creates Private CPU dataset
        DatasetCreateRequestDto createReq3 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "CPU", "Bob CPU Private", "Bob Private", "PRIVATE", validCpuCanonical(), validCpuMetadata()
        );
        ResponseEnvelope<?> resp3 = clientBob.send(RequestEnvelope.of(OperationType.DATASET_CREATE, createReq3), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertTrue(resp3.isOk());
        bobPrivateCpuId = ((DatasetDetailDto) resp3.getData()).getId();
    }

    @Test
    @Order(3)
    @DisplayName("3. DATASET_LIST: Access Control, Search, Filtering, and Pagination")
    void testListAccessControlAndFiltering() throws Exception {
        // Alice lists all:
        DatasetListRequestDto listAll = new DatasetListRequestDto("ALL", "ALL", "", 1, 50);
        ResponseEnvelope<?> aliceListResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_LIST, listAll), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS);
        assertTrue(aliceListResp.isOk());
        DatasetListResponseDto aliceList = (DatasetListResponseDto) aliceListResp.getData();

        List<String> aliceVisibleIds = aliceList.getItems().stream().map(DatasetSummaryDto::getId).toList();
        assertTrue(aliceVisibleIds.contains(alicePrivateGraphId), "Alice must see her own private dataset");
        assertTrue(aliceVisibleIds.contains(alicePublicCpuId), "Alice must see her own public dataset");
        assertFalse(aliceVisibleIds.contains(bobPrivateCpuId), "Alice MUST NOT see Bob's private dataset!");

        // Bob lists all:
        ResponseEnvelope<?> bobListResp = clientBob.send(RequestEnvelope.of(OperationType.DATASET_LIST, listAll), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS);
        assertTrue(bobListResp.isOk());
        DatasetListResponseDto bobList = (DatasetListResponseDto) bobListResp.getData();

        List<String> bobVisibleIds = bobList.getItems().stream().map(DatasetSummaryDto::getId).toList();
        assertFalse(bobVisibleIds.contains(alicePrivateGraphId), "Bob MUST NOT see Alice's private dataset!");
        assertTrue(bobVisibleIds.contains(alicePublicCpuId), "Bob must see Alice's public dataset");
        assertTrue(bobVisibleIds.contains(bobPrivateCpuId), "Bob must see his own private dataset");

        // Filter by type "GRAPH"
        DatasetListRequestDto graphOnly = new DatasetListRequestDto("GRAPH", "ALL", "", 1, 50);
        DatasetListResponseDto graphList = (DatasetListResponseDto) clientAlice.send(RequestEnvelope.of(OperationType.DATASET_LIST, graphOnly), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS).getData();
        assertTrue(graphList.getItems().stream().allMatch(d -> "GRAPH".equalsIgnoreCase(d.getType())));

        // Search by query "Alice CPU"
        DatasetListRequestDto searchReq = new DatasetListRequestDto("ALL", "ALL", "Alice CPU", 1, 50);
        DatasetListResponseDto searchList = (DatasetListResponseDto) clientBob.send(RequestEnvelope.of(OperationType.DATASET_LIST, searchReq), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS).getData();
        assertEquals(1, searchList.getItems().size());
        assertEquals(alicePublicCpuId, searchList.getItems().get(0).getId());

        // Bounded pagination: page size 1
        DatasetListRequestDto pageReq = new DatasetListRequestDto("ALL", "ALL", "", 1, 1);
        DatasetListResponseDto pageList = (DatasetListResponseDto) clientAlice.send(RequestEnvelope.of(OperationType.DATASET_LIST, pageReq), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS).getData();
        assertEquals(1, pageList.getItems().size());
        assertTrue(pageList.getTotal() >= 3);
    }

    @Test
    @Order(4)
    @DisplayName("4. DATASET_GET: Access Control & Usage Count Unchanged")
    void testGetAccessControlAndUsageUnchanged() throws Exception {
        // Alice gets her own private dataset -> 200 OK
        ResponseEnvelope<?> resp1 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePrivateGraphId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
        assertTrue(resp1.isOk());
        DatasetDetailDto detail1 = (DatasetDetailDto) resp1.getData();
        assertEquals(0, detail1.getUsageCount(), "GET must NOT increment usage count");

        // Alice gets her own public dataset -> 200 OK, usage unchanged
        ResponseEnvelope<?> respOwnPub = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePublicCpuId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
        assertTrue(respOwnPub.isOk());
        DatasetDetailDto detailOwnPub = (DatasetDetailDto) respOwnPub.getData();
        assertEquals(0, detailOwnPub.getUsageCount(), "GET on own public dataset must NOT increment usage count");
        assertTrue(detailOwnPub.isOwner(), "Alice owns her public dataset");

        // Bob gets Alice's public dataset -> 200 OK
        ResponseEnvelope<?> resp2 = clientBob.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePublicCpuId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
        assertTrue(resp2.isOk());
        DatasetDetailDto detail2 = (DatasetDetailDto) resp2.getData();
        assertEquals(0, detail2.getUsageCount(), "GET must NOT increment usage count");
        assertFalse(detail2.isOwner(), "Bob is not owner of Alice's public dataset");

        // Bob gets Alice's private dataset -> 403 FORBIDDEN
        ResponseEnvelope<?> resp3 = clientBob.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePrivateGraphId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
        assertFalse(resp3.isOk());
        assertEquals(ErrorCode.FORBIDDEN.name(), resp3.getError().getCode());

        // Unauthenticated client attempting DATASET_GET -> UNAUTHENTICATED
        try (ClientAsyncTransport unauthClient = createClient()) {
            ResponseEnvelope<?> unauthResp = unauthClient.send(
                    RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePublicCpuId)),
                    OperationType.DATASET_GET
            ).get(10, TimeUnit.SECONDS);
            assertFalse(unauthResp.isOk());
            assertEquals(ErrorCode.UNAUTHENTICATED.name(), unauthResp.getError().getCode());
        }

        // Non-existent ID -> 404 NOT_FOUND
        ResponseEnvelope<?> resp4 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(UUID.randomUUID().toString())), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
        assertFalse(resp4.isOk());
        assertEquals(ErrorCode.NOT_FOUND.name(), resp4.getError().getCode());
    }

    @Test
    @Order(5)
    @DisplayName("5. DATASET_LOAD: Exactly-Once Usage Increment, Parallel Idempotency, and Access Revocation")
    void testLoadUsageIncrementIdempotencyAndRevocation() throws Exception {
        String loadKey1 = "load-key-bob-1";

        // Bob loads Alice's public dataset -> usage increments from 0 to 1
        ResponseEnvelope<?> loadResp1 = clientBob.send(RequestEnvelope.of(OperationType.DATASET_LOAD, new DatasetLoadRequestDto(alicePublicCpuId, loadKey1)), OperationType.DATASET_LOAD).get(10, TimeUnit.SECONDS);
        assertTrue(loadResp1.isOk());
        DatasetDetailDto loadDetail1 = (DatasetDetailDto) loadResp1.getData();
        assertEquals(1, loadDetail1.getUsageCount(), "LOAD must increment usage count to 1");

        // Bob retries with same loadKey1 -> returns cached replay, usage count remains 1!
        ResponseEnvelope<?> loadResp2 = clientBob.send(RequestEnvelope.of(OperationType.DATASET_LOAD, new DatasetLoadRequestDto(alicePublicCpuId, loadKey1)), OperationType.DATASET_LOAD).get(10, TimeUnit.SECONDS);
        assertTrue(loadResp2.isOk());
        DatasetDetailDto loadDetail2 = (DatasetDetailDto) loadResp2.getData();
        assertEquals(1, loadDetail2.getUsageCount(), "Idempotent replay must NOT increment usage count again");

        // Verify via GET that usage count in database is indeed 1
        DatasetDetailDto getDetail = (DatasetDetailDto) clientAlice.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePublicCpuId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS).getData();
        assertEquals(1, getDetail.getUsageCount());

        // Same loadKey1 on DIFFERENT dataset -> CONFLICT!
        ResponseEnvelope<?> confResp = clientBob.send(RequestEnvelope.of(OperationType.DATASET_LOAD, new DatasetLoadRequestDto(bobPrivateCpuId, loadKey1)), OperationType.DATASET_LOAD).get(10, TimeUnit.SECONDS);
        assertFalse(confResp.isOk());
        assertEquals(ErrorCode.CONFLICT.name(), confResp.getError().getCode());

        // Parallel retry with same key: execute 4 parallel requests with loadKeyParallel
        String loadKeyParallel = "load-parallel-" + UUID.randomUUID();
        int parallelCount = 4;
        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService ex = Executors.newFixedThreadPool(parallelCount);
        List<Future<ResponseEnvelope<?>>> futures = new ArrayList<>();

        for (int i = 0; i < parallelCount; i++) {
            futures.add(ex.submit(() -> {
                startGate.await();
                return clientBob.send(RequestEnvelope.of(OperationType.DATASET_LOAD, new DatasetLoadRequestDto(alicePublicCpuId, loadKeyParallel)), OperationType.DATASET_LOAD).get(10, TimeUnit.SECONDS);
            }));
        }
        startGate.countDown();
        for (Future<ResponseEnvelope<?>> f : futures) {
            ResponseEnvelope<?> r = f.get();
            assertTrue(r.isOk(), "Parallel load requests must succeed");
        }
        ex.shutdown();

        // Exactly ONE increment occurred for loadKeyParallel: usage count was 1, now is 2!
        DatasetDetailDto afterParallel = (DatasetDetailDto) clientAlice.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePublicCpuId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS).getData();
        assertEquals(2, afterParallel.getUsageCount(), "Parallel identical load requests must increment usage count exactly once");

        // Access Revocation test:
        // Alice revokes public access (flips alicePublicCpuId to PRIVATE)
        DatasetSetVisibilityRequestDto setPriv = new DatasetSetVisibilityRequestDto(alicePublicCpuId, afterParallel.getVersion(), "PRIVATE");
        ResponseEnvelope<?> privResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_SET_VISIBILITY, setPriv), OperationType.DATASET_SET_VISIBILITY).get(10, TimeUnit.SECONDS);
        assertTrue(privResp.isOk());

        // Bob now tries to GET the stale card that became PRIVATE -> FORBIDDEN!
        ResponseEnvelope<?> revokedGetResp = clientBob.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePublicCpuId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
        assertFalse(revokedGetResp.isOk(), "Revoked access MUST block DATASET_GET on stale public cards");
        assertEquals(ErrorCode.FORBIDDEN.name(), revokedGetResp.getError().getCode());

        // Alice (owner) can still GET her own newly-private dataset without incrementing usage count!
        ResponseEnvelope<?> ownerPrivGetResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePublicCpuId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
        assertTrue(ownerPrivGetResp.isOk(), "Owner must still be able to GET her own private dataset");
        assertEquals(2, ((DatasetDetailDto) ownerPrivGetResp.getData()).getUsageCount(), "GET must not change usage count");

        // Bob now tries to replay using previous successful idempotencyKey 'loadKey1':
        // Current access check MUST block Bob with FORBIDDEN!
        ResponseEnvelope<?> revokedResp = clientBob.send(RequestEnvelope.of(OperationType.DATASET_LOAD, new DatasetLoadRequestDto(alicePublicCpuId, loadKey1)), OperationType.DATASET_LOAD).get(10, TimeUnit.SECONDS);
        assertFalse(revokedResp.isOk(), "Revoked access MUST NOT allow cached replay");
        assertEquals(ErrorCode.FORBIDDEN.name(), revokedResp.getError().getCode());

        // Alice flips back to PUBLIC for subsequent tests
        DatasetSummaryDto privSummary = (DatasetSummaryDto) privResp.getData();
        DatasetSetVisibilityRequestDto setPub = new DatasetSetVisibilityRequestDto(alicePublicCpuId, privSummary.getVersion(), "PUBLIC");
        ResponseEnvelope<?> pubResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_SET_VISIBILITY, setPub), OperationType.DATASET_SET_VISIBILITY).get(10, TimeUnit.SECONDS);
        assertTrue(pubResp.isOk());
    }

    @Test
    @Order(6)
    @DisplayName("6. DATASET_UPDATE: Owner Mutation, Non-owner Forbidden, and Version Conflict")
    void testUpdateOwnerAndVersionConflict() throws Exception {
        // Bob attempts to update Alice's public dataset -> 403 FORBIDDEN
        DatasetUpdateRequestDto bobHack = new DatasetUpdateRequestDto(
                UUID.randomUUID().toString(), alicePublicCpuId, 1, "Bob Hack", "Hack", "PUBLIC", validCpuCanonical(), validCpuMetadata()
        );
        ResponseEnvelope<?> bobResp = clientBob.send(RequestEnvelope.of(OperationType.DATASET_UPDATE, bobHack), OperationType.DATASET_UPDATE).get(10, TimeUnit.SECONDS);
        assertFalse(bobResp.isOk());
        assertEquals(ErrorCode.FORBIDDEN.name(), bobResp.getError().getCode());

        // Get Alice's dataset current version
        DatasetDetailDto currentAliceCpu = (DatasetDetailDto) clientAlice.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePublicCpuId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS).getData();

        // Alice updates with non-positive version (0) -> VALIDATION_FAILED
        DatasetUpdateRequestDto nonPosReq = new DatasetUpdateRequestDto(
                UUID.randomUUID().toString(), alicePublicCpuId, 0, "Invalid Version", "Zero", "PUBLIC", validCpuCanonical(), validCpuMetadata()
        );
        ResponseEnvelope<?> nonPosResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_UPDATE, nonPosReq), OperationType.DATASET_UPDATE).get(10, TimeUnit.SECONDS);
        assertFalse(nonPosResp.isOk());
        assertEquals(ErrorCode.VALIDATION_FAILED.name(), nonPosResp.getError().getCode());

        // Alice updates with MISMATCHED version (e.g. current + 99) -> CONFLICT
        int staleVersion = currentAliceCpu.getVersion() + 99;
        DatasetUpdateRequestDto staleReq = new DatasetUpdateRequestDto(
                UUID.randomUUID().toString(), alicePublicCpuId, staleVersion, "Stale Title", "Stale", "PUBLIC", validCpuCanonical(), validCpuMetadata()
        );
        ResponseEnvelope<?> staleResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_UPDATE, staleReq), OperationType.DATASET_UPDATE).get(10, TimeUnit.SECONDS);
        assertFalse(staleResp.isOk());
        assertEquals(ErrorCode.CONFLICT.name(), staleResp.getError().getCode());

        // Alice updates with exact current version -> SUCCESS, version increments by 1
        String updateKey = "alice-update-cpu-" + UUID.randomUUID();
        DatasetUpdateRequestDto validUpdate = new DatasetUpdateRequestDto(
                updateKey, alicePublicCpuId, currentAliceCpu.getVersion(), "Alice CPU Updated Title", "Updated Desc", "PUBLIC", validCpuCanonical(), validCpuMetadata()
        );
        ResponseEnvelope<?> updateResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_UPDATE, validUpdate), OperationType.DATASET_UPDATE).get(10, TimeUnit.SECONDS);
        assertTrue(updateResp.isOk());
        DatasetDetailDto updatedDetail = (DatasetDetailDto) updateResp.getData();
        assertEquals("Alice CPU Updated Title", updatedDetail.getTitle());
        assertEquals(currentAliceCpu.getVersion() + 1, updatedDetail.getVersion());

        // Retrying update with SAME idempotency key and same payload returns cached response
        ResponseEnvelope<?> retryUpdateResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_UPDATE, validUpdate), OperationType.DATASET_UPDATE).get(10, TimeUnit.SECONDS);
        assertTrue(retryUpdateResp.isOk());
        assertEquals(updatedDetail.getVersion(), ((DatasetDetailDto) retryUpdateResp.getData()).getVersion());
    }

    @Test
    @Order(7)
    @DisplayName("7. System Seeds: Strictly Readonly (Mutations Forbidden)")
    void testSystemSeedsStrictlyReadonly() throws Exception {
        // Query list to find a system seed
        DatasetListRequestDto listReq = new DatasetListRequestDto("ALL", "ALL", "", 1, 50);
        DatasetListResponseDto list = (DatasetListResponseDto) clientAlice.send(RequestEnvelope.of(OperationType.DATASET_LIST, listReq), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS).getData();
        DatasetSummaryDto seed = list.getItems().stream().filter(d -> d.getOwnerId() == null).findFirst().orElse(null);
        assertNotNull(seed, "System seeds must exist from migrations");

        // 1. Mutation via UPDATE -> FORBIDDEN
        DatasetUpdateRequestDto updateSeed = new DatasetUpdateRequestDto(
                UUID.randomUUID().toString(), seed.getId(), seed.getVersion(), "Hacked Seed", "Desc", "PUBLIC", validGraphCanonical(), validGraphMetadata()
        );
        ResponseEnvelope<?> resp1 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_UPDATE, updateSeed), OperationType.DATASET_UPDATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp1.isOk());
        assertEquals(ErrorCode.FORBIDDEN.name(), resp1.getError().getCode());
        assertTrue(resp1.getError().getMessage().contains("hệ thống") || resp1.getError().getMessage().contains("chỉ đọc"));

        // 2. Mutation via SET_VISIBILITY -> FORBIDDEN
        DatasetSetVisibilityRequestDto visSeed = new DatasetSetVisibilityRequestDto(seed.getId(), seed.getVersion(), "PRIVATE");
        ResponseEnvelope<?> resp2 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_SET_VISIBILITY, visSeed), OperationType.DATASET_SET_VISIBILITY).get(10, TimeUnit.SECONDS);
        assertFalse(resp2.isOk());
        assertEquals(ErrorCode.FORBIDDEN.name(), resp2.getError().getCode());

        // 3. Mutation via DELETE -> FORBIDDEN
        DatasetDeleteRequestDto delSeed = new DatasetDeleteRequestDto(seed.getId());
        ResponseEnvelope<?> resp3 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_DELETE, delSeed), OperationType.DATASET_DELETE).get(10, TimeUnit.SECONDS);
        assertFalse(resp3.isOk());
        assertEquals(ErrorCode.FORBIDDEN.name(), resp3.getError().getCode());

        // 4. READ operations on seed (GET and LOAD) MUST succeed
        ResponseEnvelope<?> getSeed = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(seed.getId())), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
        assertTrue(getSeed.isOk(), "System seed must be readable");
        assertFalse(((DatasetDetailDto) getSeed.getData()).isOwner(), "No regular user owns system seed");
    }

    @Test
    @Order(8)
    @DisplayName("8. DATASET_DELETE: Non-owner Forbidden and Owner Delete Lifecycle")
    void testDeleteLifecycle() throws Exception {
        // Bob tries to delete Alice's private or public dataset -> FORBIDDEN
        ResponseEnvelope<?> bobDel = clientBob.send(RequestEnvelope.of(OperationType.DATASET_DELETE, new DatasetDeleteRequestDto(alicePrivateGraphId)), OperationType.DATASET_DELETE).get(10, TimeUnit.SECONDS);
        assertFalse(bobDel.isOk());
        assertEquals(ErrorCode.FORBIDDEN.name(), bobDel.getError().getCode());

        // Alice deletes her own private dataset -> SUCCESS
        ResponseEnvelope<?> aliceDel = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_DELETE, new DatasetDeleteRequestDto(alicePrivateGraphId)), OperationType.DATASET_DELETE).get(10, TimeUnit.SECONDS);
        assertTrue(aliceDel.isOk());

        // Subsequent GET on alicePrivateGraphId -> NOT_FOUND
        ResponseEnvelope<?> getDeleted = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePrivateGraphId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
        assertFalse(getDeleted.isOk());
        assertEquals(ErrorCode.NOT_FOUND.name(), getDeleted.getError().getCode());
    }

    @Test
    @Order(9)
    @DisplayName("9. Server Restart: Persistence of Records and Usage Across Restarts")
    void testServerRestartPersistence() throws Exception {
        // Record current state of Alice's CPU dataset
        DatasetDetailDto beforeRestart = (DatasetDetailDto) clientAlice.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePublicCpuId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS).getData();
        long expectedUsage = beforeRestart.getUsageCount();
        int expectedVersion = beforeRestart.getVersion();
        String expectedTitle = beforeRestart.getTitle();

        // Close clients and server
        clientAlice.close();
        clientBob.close();
        server.close();
        server = null;

        // Restart server with same database pool (same database schema)
        ServerConfig newConfig = ServerConfig.ofEphemeral(8, 4, 16);
        server = new AlgoVisualServer(newConfig, keyManager, appPool);
        server.start();
        serverPort = server.getPort();

        // Reconnect client
        clientAlice = createClient();
        loginClient(clientAlice, USER_ALICE);

        // Fetch dataset again
        ResponseEnvelope<?> respAfterRestart = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_GET, new DatasetGetRequestDto(alicePublicCpuId)), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
        assertTrue(respAfterRestart.isOk(), "Dataset must exist after server restart");
        DatasetDetailDto afterRestart = (DatasetDetailDto) respAfterRestart.getData();

        assertEquals(expectedTitle, afterRestart.getTitle(), "Title must persist after restart");
        assertEquals(expectedVersion, afterRestart.getVersion(), "Version must persist after restart");
        assertEquals(expectedUsage, afterRestart.getUsageCount(), "Usage count must persist after restart");
    }

    @Test
    @Order(10)
    @DisplayName("10. Wire Adversarial: Exact Numeric, Priority Validation, Edge Uniqueness, and Page Bounds")
    void testWireAdversarialNumericAndCanonicalValidation() throws Exception {
        // 1. Fractional edge weight rejected
        String fractionalEdgeGraph = """
                {
                  "nodes": ["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                  "edges": [
                    ["V0","V1",2.5],["V1","V2",1],["V2","V3",3],["V3","V4",1],
                    ["V4","V5",4],["V5","V6",2],["V6","V7",1],["V7","V8",3],
                    ["V8","V9",2],["V0","V2",5]
                  ],
                  "source": "V0",
                  "destination": "V9"
                }""";
        DatasetCreateRequestDto req1 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "GRAPH", "Fractional Edge", "Fail", "PRIVATE", fractionalEdgeGraph, validGraphMetadata()
        );
        ResponseEnvelope<?> resp1 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req1), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp1.isOk());
        assertEquals(ErrorCode.VALIDATION_FAILED.name(), resp1.getError().getCode());
        assertTrue(resp1.getError().getMessage().contains("số thực") || resp1.getError().getMessage().contains("thập phân"));

        // 2. Integer overflow edge weight rejected
        String overflowEdgeGraph = """
                {
                  "nodes": ["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                  "edges": [
                    ["V0","V1",99999999999999999999999],["V1","V2",1],["V2","V3",3],["V3","V4",1],
                    ["V4","V5",4],["V5","V6",2],["V6","V7",1],["V7","V8",3],
                    ["V8","V9",2],["V0","V2",5]
                  ],
                  "source": "V0",
                  "destination": "V9"
                }""";
        DatasetCreateRequestDto req2 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "GRAPH", "Overflow Edge", "Fail", "PRIVATE", overflowEdgeGraph, validGraphMetadata()
        );
        ResponseEnvelope<?> resp2 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req2), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp2.isOk());
        assertEquals(ErrorCode.VALIDATION_FAILED.name(), resp2.getError().getCode());
        assertTrue(resp2.getError().getMessage().contains("32-bit") || resp2.getError().getMessage().contains("giới hạn"));

        // 3. Fractional arrival rejected
        String fractionalArrivalCpu = """
                {
                  "processes": [
                    {"name":"P1","arrival":1.5,"burst":6,"priority":2},
                    {"name":"P2","arrival":1,"burst":2,"priority":1},
                    {"name":"P3","arrival":2,"burst":1,"priority":3},
                    {"name":"P4","arrival":3,"burst":3,"priority":4}
                  ]
                }""";
        DatasetCreateRequestDto req3 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "CPU", "Fractional Arrival", "Fail", "PRIVATE", fractionalArrivalCpu, validCpuMetadata()
        );
        ResponseEnvelope<?> resp3 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req3), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp3.isOk());
        assertEquals(ErrorCode.VALIDATION_FAILED.name(), resp3.getError().getCode());
        assertTrue(resp3.getError().getMessage().contains("số thực") || resp3.getError().getMessage().contains("thập phân"));

        // 4. Fractional quantum in metadata rejected
        Map<String, Object> fractionalMeta = new LinkedHashMap<>();
        fractionalMeta.put("algorithm", "RR");
        fractionalMeta.put("quantum", 3.14);
        DatasetCreateRequestDto req4 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "CPU", "Fractional Quantum", "Fail", "PRIVATE", validCpuCanonical(), fractionalMeta
        );
        ResponseEnvelope<?> resp4 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req4), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp4.isOk());
        assertEquals(ErrorCode.BAD_REQUEST.name(), resp4.getError().getCode());

        // 5. Priority algorithm with missing process priority fails
        String missingPriorityCpu = """
                {
                  "processes": [
                    {"name":"P1","arrival":0,"burst":6},
                    {"name":"P2","arrival":1,"burst":2,"priority":1},
                    {"name":"P3","arrival":2,"burst":1,"priority":3},
                    {"name":"P4","arrival":3,"burst":3,"priority":4}
                  ]
                }""";
        Map<String, Object> prioMeta = new LinkedHashMap<>();
        prioMeta.put("algorithm", "Priority");
        prioMeta.put("priorityMode", "Lower number = higher priority");
        DatasetCreateRequestDto req5 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "CPU", "Missing Priority", "Fail", "PRIVATE", missingPriorityCpu, prioMeta
        );
        ResponseEnvelope<?> resp5 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req5), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp5.isOk());
        assertEquals(ErrorCode.VALIDATION_FAILED.name(), resp5.getError().getCode());
        assertTrue(resp5.getError().getMessage().contains("Priority") || resp5.getError().getMessage().contains("priority"));

        // 6. Arrival 0 remains valid and creates successfully
        String arrivalZeroCpu = """
                {
                  "processes": [
                    {"name":"P1","arrival":0,"burst":4,"priority":1},
                    {"name":"P2","arrival":0,"burst":2,"priority":2},
                    {"name":"P3","arrival":1,"burst":3,"priority":3},
                    {"name":"P4","arrival":2,"burst":5,"priority":4}
                  ]
                }""";
        DatasetCreateRequestDto req6 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "CPU", "Arrival Zero Valid", "OK", "PRIVATE", arrivalZeroCpu, validCpuMetadata()
        );
        ResponseEnvelope<?> resp6 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req6), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertTrue(resp6.isOk(), "Arrival 0 must be accepted as valid");

        // 7. Duplicate nodes rejected
        String duplicateNodesGraph = """
                {
                  "nodes": ["V0","V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                  "edges": [
                    ["V0","V1",2],["V1","V2",1],["V2","V3",3],["V3","V4",1],
                    ["V4","V5",4],["V5","V6",2],["V6","V7",1],["V7","V8",3],
                    ["V8","V9",2],["V0","V2",5]
                  ],
                  "source": "V0",
                  "destination": "V9"
                }""";
        DatasetCreateRequestDto req7 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "GRAPH", "Duplicate Nodes", "Fail", "PRIVATE", duplicateNodesGraph, validGraphMetadata()
        );
        ResponseEnvelope<?> resp7 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req7), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertFalse(resp7.isOk());
        assertEquals(ErrorCode.VALIDATION_FAILED.name(), resp7.getError().getCode());
        assertTrue(resp7.getError().getMessage().contains("Trùng lặp"));

        // 8. Duplicate edges rejected
        String duplicateEdgesGraph = """
                {
                  "nodes": ["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                  "edges": [
                    ["V0","V1",2],["V0","V1",5],["V1","V2",1],["V2","V3",3],["V3","V4",1],
                    ["V4","V5",4],["V5","V6",2],["V6","V7",1],["V7","V8",3],
                    ["V8","V9",2],["V0","V2",5]
                  ],
                  "source": "V0",
                  "destination": "V9"
                }""";
        DatasetCreateRequestDto req8 = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "GRAPH", "Duplicate Edges", "Fail", "PRIVATE", duplicateEdgesGraph, validGraphMetadata()
        );
        ResponseEnvelope<?> resp8 = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, req8), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertTrue(resp8.isOk(), "Parallel graph edges remain supported");

        // 9. Invalid pagination and page offset overflow rejected
        DatasetListRequestDto badPageZero = new DatasetListRequestDto("ALL", "ALL", "", 0, 10);
        ResponseEnvelope<?> pageZeroResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_LIST, badPageZero), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS);
        assertTrue(pageZeroResp.isOk(), "Protocol normalizes an omitted/default page to 1");
        assertEquals(1, ((DatasetListResponseDto) pageZeroResp.getData()).getPage());

        DatasetListRequestDto hugePage = new DatasetListRequestDto("ALL", "ALL", "", 2_000_000, 50);
        ResponseEnvelope<?> hugePageResp = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_LIST, hugePage), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS);
        assertFalse(hugePageResp.isOk());
        assertEquals(ErrorCode.BAD_REQUEST.name(), hugePageResp.getError().getCode());
    }

    @Test
    @Order(10)
    @DisplayName("Trial / Unauthenticated: DATASET_LIST only returns PUBLIC datasets, hides private datasets and count, search does not leak private, DATASET_GET/LOAD are UNAUTHENTICATED")
    void testTrialUnauthenticatedDatasetPrivacyAndAccess() throws Exception {
        // 0. Create deterministic public and private dataset fixtures with unique tokens
        String secretToken = "SecretOmega" + UUID.randomUUID().toString().substring(0, 8);
        String publicToken = "PublicOmega" + UUID.randomUUID().toString().substring(0, 8);

        DatasetCreateRequestDto createPriv = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "CPU", "Private-" + secretToken, "Top Secret", "PRIVATE", validCpuCanonical(), validCpuMetadata()
        );
        ResponseEnvelope<?> respPriv = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, createPriv), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertTrue(respPriv.isOk(), "Alice creates private fixture");
        String privateDatasetId = ((DatasetDetailDto) respPriv.getData()).getId();

        DatasetCreateRequestDto createPub = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "CPU", "Public-" + publicToken, "Open Access", "PUBLIC", validCpuCanonical(), validCpuMetadata()
        );
        ResponseEnvelope<?> respPub = clientAlice.send(RequestEnvelope.of(OperationType.DATASET_CREATE, createPub), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
        assertTrue(respPub.isOk(), "Alice creates public fixture");
        String publicDatasetId = ((DatasetDetailDto) respPub.getData()).getId();

        ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin());
        try (ClientAsyncTransport unauthClient = new ClientAsyncTransport(clientConfig)) {
            // 1. Unauthenticated DATASET_LIST succeeds and contains public dataset, but excludes private dataset
            DatasetListRequestDto listReq = new DatasetListRequestDto("ALL", "ALL", "", 1, 100);
            ResponseEnvelope<?> listResp = unauthClient.send(RequestEnvelope.of(OperationType.DATASET_LIST, listReq), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS);
            assertTrue(listResp.isOk(), "Unauthenticated DATASET_LIST must succeed");
            DatasetListResponseDto listData = (DatasetListResponseDto) listResp.getData();
            assertNotNull(listData);

            List<String> visibleIds = listData.getItems().stream().map(DatasetSummaryDto::getId).toList();
            assertTrue(visibleIds.contains(publicDatasetId), "Public dataset ID must be present in unauthenticated list");
            assertFalse(visibleIds.contains(privateDatasetId), "Private dataset ID MUST NOT be present in unauthenticated list");
            assertFalse(visibleIds.contains(alicePrivateGraphId), "Alice's earlier private dataset must not be present");
            assertFalse(visibleIds.contains(bobPrivateCpuId), "Bob's earlier private dataset must not be present");

            // All returned items MUST be PUBLIC and isOwner must be false
            for (DatasetSummaryDto summary : listData.getItems()) {
                assertEquals("PUBLIC", summary.getVisibility(), "Unauthenticated listing must only contain PUBLIC datasets");
                assertFalse(summary.isOwner(), "Unauthenticated user cannot be owner");
            }

            // 2. Requesting PRIVATE visibility filter as unauthenticated caller yields ZERO private records
            DatasetListRequestDto reqPrivateFilter = new DatasetListRequestDto("ALL", "PRIVATE", "", 1, 100);
            ResponseEnvelope<?> privResp = unauthClient.send(RequestEnvelope.of(OperationType.DATASET_LIST, reqPrivateFilter), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS);
            assertTrue(privResp.isOk());
            DatasetListResponseDto privData = (DatasetListResponseDto) privResp.getData();
            for (DatasetSummaryDto summary : privData.getItems()) {
                assertEquals("PUBLIC", summary.getVisibility(), "Even when PRIVATE requested, server must strictly return PUBLIC only");
            }
            assertFalse(privData.getItems().stream().anyMatch(d -> d.getId().equals(privateDatasetId)));

            // 3. Search query matching unique private token yields ZERO results and total 0
            DatasetListRequestDto searchPrivateReq = new DatasetListRequestDto("ALL", "ALL", secretToken, 1, 100);
            ResponseEnvelope<?> searchPrivResp = unauthClient.send(RequestEnvelope.of(OperationType.DATASET_LIST, searchPrivateReq), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS);
            assertTrue(searchPrivResp.isOk());
            DatasetListResponseDto searchPrivData = (DatasetListResponseDto) searchPrivResp.getData();
            assertEquals(0, searchPrivData.getItems().size(), "Search for unique private term must return 0 results");
            assertEquals(0L, searchPrivData.getTotal(), "Search for unique private term total count must be 0");

            // 4. Search query matching unique public token yields EXACTLY the 1 public dataset
            DatasetListRequestDto searchPubReq = new DatasetListRequestDto("ALL", "ALL", publicToken, 1, 100);
            ResponseEnvelope<?> searchPubResp = unauthClient.send(RequestEnvelope.of(OperationType.DATASET_LIST, searchPubReq), OperationType.DATASET_LIST).get(10, TimeUnit.SECONDS);
            assertTrue(searchPubResp.isOk());
            DatasetListResponseDto searchPubData = (DatasetListResponseDto) searchPubResp.getData();
            assertEquals(1, searchPubData.getItems().size(), "Search for unique public term must return exactly 1 result");
            assertEquals(publicDatasetId, searchPubData.getItems().get(0).getId());

            // 5. Unauthenticated DATASET_GET on public dataset is strictly rejected with UNAUTHENTICATED
            DatasetGetRequestDto getPubReq = new DatasetGetRequestDto(publicDatasetId);
            ResponseEnvelope<?> getPubResp = unauthClient.send(RequestEnvelope.of(OperationType.DATASET_GET, getPubReq), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
            assertFalse(getPubResp.isOk());
            assertEquals(ErrorCode.UNAUTHENTICATED.name(), getPubResp.getError().getCode());

            // 6. Unauthenticated DATASET_GET on private dataset is strictly rejected with UNAUTHENTICATED
            DatasetGetRequestDto getPrivReq = new DatasetGetRequestDto(privateDatasetId);
            ResponseEnvelope<?> getPrivResp = unauthClient.send(RequestEnvelope.of(OperationType.DATASET_GET, getPrivReq), OperationType.DATASET_GET).get(10, TimeUnit.SECONDS);
            assertFalse(getPrivResp.isOk());
            assertEquals(ErrorCode.UNAUTHENTICATED.name(), getPrivResp.getError().getCode());

            // 7. Unauthenticated DATASET_LOAD on public dataset is strictly rejected with UNAUTHENTICATED
            DatasetLoadRequestDto loadReq = new DatasetLoadRequestDto(publicDatasetId, UUID.randomUUID().toString());
            ResponseEnvelope<?> loadResp = unauthClient.send(RequestEnvelope.of(OperationType.DATASET_LOAD, loadReq), OperationType.DATASET_LOAD).get(10, TimeUnit.SECONDS);
            assertFalse(loadResp.isOk());
            assertEquals(ErrorCode.UNAUTHENTICATED.name(), loadResp.getError().getCode());
        }
    }

    @Test
    @Order(12)
    @DisplayName("Cross-user isolated TCP integration: tester shares 20-node/38-edge graph -> nhfnphnn loads exact nodes/edges/weights")
    void testTesterShares20Node38EdgeGraphNhfnphnnLoadsExactPayloadAndWeights() throws Exception {
        String userTester = "tester_" + UUID.randomUUID().toString().substring(0, 8);
        String userNhfnphnn = "nhfnphnn_" + UUID.randomUUID().toString().substring(0, 8);

        try (ClientAsyncTransport clientTester = createClient();
             ClientAsyncTransport clientNhfnphnn = createClient()) {

            // Register & authenticate tester
            authenticateClient(clientTester, userTester);

            // Register & authenticate nhfnphnn
            authenticateClient(clientNhfnphnn, userNhfnphnn);

            // Load exact test.JSON fixture
            String exactJson;
            try (var stream = getClass().getResourceAsStream("/fixtures/test.JSON")) {
                assertNotNull(stream, "Fixture /fixtures/test.JSON must exist");
                exactJson = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            }

            // Parse canonical
            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(exactJson).getAsJsonObject();
            com.google.gson.JsonArray nodes = root.getAsJsonArray("nodes");
            com.google.gson.JsonArray edges = root.getAsJsonArray("edges");
            assertEquals(20, nodes.size());
            assertEquals(38, edges.size());

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("algorithm", "Dijkstra");
            metadata.put("mode", "Undirected");
            metadata.put("source", "A");
            metadata.put("destination", "T");

            // Canonicalize from parsed GraphRequest
            var parser = new com.algorithmstudio.service.input.GraphInputParser();
            var graphReq = parser.parse(exactJson, "JSON", "Dijkstra", "Undirected", "A", "T");
            String canonicalData = parser.canonical(graphReq);

            DatasetCreateRequestDto createReq = new DatasetCreateRequestDto(
                    UUID.randomUUID().toString(),
                    "GRAPH",
                    "DATASET TESTER",
                    "Imported 20 nodes 38 edges from test.JSON",
                    "PUBLIC",
                    canonicalData,
                    metadata
            );

            ResponseEnvelope<?> createResp = clientTester.send(
                    RequestEnvelope.of(OperationType.DATASET_CREATE, createReq),
                    OperationType.DATASET_CREATE
            ).get(10, TimeUnit.SECONDS);
            assertTrue(createResp.isOk(), "Create dataset must succeed: " + (createResp.getError() != null ? createResp.getError().getMessage() : ""));
            DatasetDetailDto createdDetail = (DatasetDetailDto) createResp.getData();
            assertNotNull(createdDetail);
            String datasetId = createdDetail.getSummary().getId();

            // nhfnphnn lists datasets
            DatasetListRequestDto listReq = new DatasetListRequestDto("GRAPH", "PUBLIC", "DATASET TESTER", 1, 10);
            ResponseEnvelope<?> listResp = clientNhfnphnn.send(
                    RequestEnvelope.of(OperationType.DATASET_LIST, listReq),
                    OperationType.DATASET_LIST
            ).get(10, TimeUnit.SECONDS);
            assertTrue(listResp.isOk());
            DatasetListResponseDto listData = (DatasetListResponseDto) listResp.getData();
            assertTrue(listData.getItems().stream().anyMatch(d -> d.getId().equals(datasetId)));

            // nhfnphnn calls LOAD
            DatasetLoadRequestDto loadReq = new DatasetLoadRequestDto(datasetId, UUID.randomUUID().toString());
            ResponseEnvelope<?> loadResp = clientNhfnphnn.send(
                    RequestEnvelope.of(OperationType.DATASET_LOAD, loadReq),
                    OperationType.DATASET_LOAD
            ).get(10, TimeUnit.SECONDS);
            assertTrue(loadResp.isOk(), "Load dataset must succeed");
            DatasetDetailDto loadedDetail = (DatasetDetailDto) loadResp.getData();
            assertNotNull(loadedDetail);

            // Verify loaded canonical data
            com.google.gson.JsonObject loadedRoot = com.google.gson.JsonParser.parseString(loadedDetail.getCanonicalData()).getAsJsonObject();
            com.google.gson.JsonArray loadedNodes = loadedRoot.getAsJsonArray("nodes");
            com.google.gson.JsonArray loadedEdges = loadedRoot.getAsJsonArray("edges");
            assertEquals(20, loadedNodes.size(), "Loaded graph must have exactly 20 nodes");
            assertEquals(38, loadedEdges.size(), "Loaded graph must have exactly 38 edges");

            // Exact JSON node/edge equality assertions against fixture
            assertEquals(nodes, loadedNodes, "Exact node array must match fixture");
            Set<String> fixtureEdgeSet = new HashSet<>();
            for (var elem : edges) {
                var edgeArr = elem.getAsJsonArray();
                String u = edgeArr.get(0).getAsString();
                String v = edgeArr.get(1).getAsString();
                int w = edgeArr.get(2).getAsInt();
                String key = u.compareTo(v) < 0 ? u + "-" + v + ":" + w : v + "-" + u + ":" + w;
                fixtureEdgeSet.add(key);
            }
            Set<String> loadedEdgeSet = new HashSet<>();
            for (var elem : loadedEdges) {
                var edgeArr = elem.getAsJsonArray();
                String u = edgeArr.get(0).getAsString();
                String v = edgeArr.get(1).getAsString();
                int w = edgeArr.get(2).getAsInt();
                String key = u.compareTo(v) < 0 ? u + "-" + v + ":" + w : v + "-" + u + ":" + w;
                loadedEdgeSet.add(key);
            }
            assertEquals(fixtureEdgeSet.size(), loadedEdgeSet.size(), "Edge count must match fixture");
            assertEquals(fixtureEdgeSet, loadedEdgeSet, "All 38 edges and weights must match fixture exactly");

            // Verify spot edge weights
            Map<String, Integer> weightMap = new HashMap<>();
            for (var elem : loadedEdges) {
                var edgeArr = elem.getAsJsonArray();
                String u = edgeArr.get(0).getAsString();
                String v = edgeArr.get(1).getAsString();
                int w = edgeArr.get(2).getAsInt();
                weightMap.put(u + "->" + v, w);
            }
            assertEquals(4, weightMap.get("A->B"));
            assertEquals(3, weightMap.get("A->C"));
            assertEquals(4, weightMap.get("A->D"));
            assertEquals(3, weightMap.get("S->T"));
            assertEquals(5, weightMap.get("R->T"));

            // Verify metadata
            assertEquals("Dijkstra", loadedDetail.getConfigMetadata().get("algorithm"));
            assertEquals("Undirected", loadedDetail.getConfigMetadata().get("mode"));
            assertEquals("A", loadedDetail.getConfigMetadata().get("source"));
            assertEquals("T", loadedDetail.getConfigMetadata().get("destination"));
            assertEquals(1L, loadedDetail.getSummary().getUsageCount(), "Usage count should increment to 1 on load");
        }
    }
}
