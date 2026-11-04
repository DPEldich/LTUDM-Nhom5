package com.algorithmstudio.server.dataset;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.dto.dataset.*;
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
import com.google.gson.JsonParser;
import org.junit.jupiter.api.*;

import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Durable Server & PostgreSQL Restart Persistence Test (DATASET-PERSIST-01).
 *
 * Verifies that when a user updates their Graph or CPU dataset with new canonical data
 * and configuration metadata (e.g. algorithm, quantum, MLFQ parameters):
 * 1. The changes are durably persisted to PostgreSQL.
 * 2. Full server shutdown and database connection pool termination.
 * 3. Fresh server and fresh client restart with the same database schema restores the exact updated
 *    canonical data and configuration metadata on DATASET_LOAD / DATASET_GET.
 */
public class ServerDatasetDurablePersistenceTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static boolean ownSchemaCreated = false;
    private static DatabaseConnectionPool appPool;
    private static ServerKeyManager keyManager;

    private static AlgoVisualServer server;
    private static int serverPort;

    private static final String USERNAME = "persist_user_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String PASSWORD = "PersistPassword123!";

    @BeforeAll
    static void setUpAll() throws Exception {
        migratorConfig = DatabaseConfig.loadMigrationConfig(Paths.get("config/migration.properties"));
        appConfig = DatabaseConfig.loadServerConfig(Paths.get("config/server.properties"));

        try {
            migratorConn = DatabaseConfig.createConnection(migratorConfig);
            testSchema = "test_persist_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);

            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                        " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
            }
            ownSchemaCreated = true;

            int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
            assertTrue(applied >= 1, "Migrations must be applied successfully");

            DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(2, 8);
            appPool = new DatabaseConnectionPool(isolatedAppConfig);

            KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
            kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
            KeyPair kp = kpg.generateKeyPair();
            keyManager = new ServerKeyManager("algovisual_persist_server", kp.getPrivate(), kp.getPublic());

            ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
            server = new AlgoVisualServer(config, keyManager, appPool);
            server.start();
            serverPort = server.getPort();
        } catch (Exception e) {
            tearDownAll();
            throw e;
        }
    }

    @AfterAll
    static void tearDownAll() {
        if (server != null) {
            try { server.close(); } catch (Exception ignored) {}
        }
        if (appPool != null) {
            try { appPool.close(); } catch (Exception ignored) {}
        }
        if (migratorConn != null) {
            if (ownSchemaCreated && testSchema != null) {
                try (Statement stmt = migratorConn.createStatement()) {
                    stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(testSchema) + " CASCADE");
                } catch (Exception ignored) {}
            }
            try { migratorConn.close(); } catch (Exception ignored) {}
        }
    }

    private static ClientAsyncTransport createClient(int port) {
        ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
        return new ClientAsyncTransport(clientConfig);
    }

    private static void authenticateUser(ClientAsyncTransport client, String user, String pass) throws Exception {
        RegisterRequestDto reg = new RegisterRequestDto(user, pass, "Persist User", "Nam", "2000-01-01");
        client.send(RequestEnvelope.of(OperationType.AUTH_REGISTER, reg), OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);

        LoginRequestDto login = new LoginRequestDto(user, pass);
        ResponseEnvelope<?> loginResp = client.send(RequestEnvelope.of(OperationType.AUTH_LOGIN, login), OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);
        assertTrue(loginResp.isOk(), "Login must succeed");
    }

    private static void loginUser(ClientAsyncTransport client, String user, String pass) throws Exception {
        LoginRequestDto login = new LoginRequestDto(user, pass);
        ResponseEnvelope<?> loginResp = client.send(RequestEnvelope.of(OperationType.AUTH_LOGIN, login), OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);
        assertTrue(loginResp.isOk(), "Login must succeed");
    }

    private static String validGraphCanonicalV1() {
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

    private static String validGraphCanonicalV2() {
        return """
                {
                  "nodes": ["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9","V10"],
                  "edges": [
                    ["V0","V1",4],["V1","V2",2],["V2","V3",6],["V3","V4",2],
                    ["V4","V5",8],["V5","V6",4],["V6","V7",2],["V7","V8",6],
                    ["V8","V9",4],["V9","V10",3],["V0","V2",10]
                  ],
                  "source": "V0",
                  "destination": "V10"
                }""";
    }

    private static String validCpuCanonicalV1() {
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

    private static String validCpuCanonicalV2() {
        return """
                {
                  "processes": [
                    {"name":"P1","arrival":0,"burst":8,"priority":2},
                    {"name":"P2","arrival":2,"burst":4,"priority":1},
                    {"name":"P3","arrival":3,"burst":2,"priority":3},
                    {"name":"P4","arrival":4,"burst":5,"priority":4},
                    {"name":"P5","arrival":5,"burst":3,"priority":5}
                  ]
                }""";
    }

    @Test
    void testBothGraphAndCpuDurablePersistenceAcrossServerRestart() throws Exception {
        String graphDatasetId;
        String cpuDatasetId;

        // 1. Initial connection & dataset creation
        try (ClientAsyncTransport client = createClient(serverPort)) {
            authenticateUser(client, USERNAME, PASSWORD);

            // Create Graph dataset (v1)
            DatasetCreateRequestDto createGraph = new DatasetCreateRequestDto(
                    UUID.randomUUID().toString(),
                    "GRAPH",
                    "Initial Graph Dataset",
                    "Graph v1 description",
                    "PRIVATE",
                    validGraphCanonicalV1(),
                    Map.of("algorithm", "Dijkstra", "mode", "Undirected", "source", "V0", "destination", "V9")
            );
            ResponseEnvelope<?> graphCreateResp = client.send(RequestEnvelope.of(OperationType.DATASET_CREATE, createGraph), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
            assertTrue(graphCreateResp.isOk(), "Graph creation must succeed: " + (graphCreateResp.getError() != null ? graphCreateResp.getError().getMessage() : ""));
            DatasetDetailDto graphDetail = (DatasetDetailDto) graphCreateResp.getData();
            graphDatasetId = graphDetail.getId();
            assertEquals(1, graphDetail.getVersion());

            // Create CPU dataset (v1)
            DatasetCreateRequestDto createCpu = new DatasetCreateRequestDto(
                    UUID.randomUUID().toString(),
                    "CPU",
                    "Initial CPU Dataset",
                    "CPU v1 description",
                    "PRIVATE",
                    validCpuCanonicalV1(),
                    Map.of("algorithm", "FCFS")
            );
            ResponseEnvelope<?> cpuCreateResp = client.send(RequestEnvelope.of(OperationType.DATASET_CREATE, createCpu), OperationType.DATASET_CREATE).get(10, TimeUnit.SECONDS);
            assertTrue(cpuCreateResp.isOk(), "CPU creation must succeed: " + (cpuCreateResp.getError() != null ? cpuCreateResp.getError().getMessage() : ""));
            DatasetDetailDto cpuDetail = (DatasetDetailDto) cpuCreateResp.getData();
            cpuDatasetId = cpuDetail.getId();
            assertEquals(1, cpuDetail.getVersion());

            // 2. Update Graph dataset with new canonical data and new config metadata (v2)
            Map<String, Object> updatedGraphMeta = new LinkedHashMap<>();
            updatedGraphMeta.put("algorithm", "A*");
            updatedGraphMeta.put("mode", "Directed");
            updatedGraphMeta.put("source", "V0");
            updatedGraphMeta.put("destination", "V10");

            DatasetUpdateRequestDto updateGraph = new DatasetUpdateRequestDto(
                    UUID.randomUUID().toString(),
                    graphDatasetId,
                    1,
                    "Initial Graph Dataset",
                    "Graph v1 description",
                    "PRIVATE",
                    validGraphCanonicalV2(),
                    updatedGraphMeta
            );
            ResponseEnvelope<?> graphUpdateResp = client.send(RequestEnvelope.of(OperationType.DATASET_UPDATE, updateGraph), OperationType.DATASET_UPDATE).get(10, TimeUnit.SECONDS);
            assertTrue(graphUpdateResp.isOk(), "Graph update must succeed: " + (graphUpdateResp.getError() != null ? graphUpdateResp.getError().getMessage() : ""));
            DatasetDetailDto updatedGraph = (DatasetDetailDto) graphUpdateResp.getData();
            assertEquals(2, updatedGraph.getVersion());

            // 3. Update CPU dataset with new canonical data and complex RR/MLFQ metadata (v2)
            Map<String, Object> updatedCpuMeta = new LinkedHashMap<>();
            updatedCpuMeta.put("algorithm", "MLFQ");
            updatedCpuMeta.put("quantum", 4);
            updatedCpuMeta.put("priorityMode", "Lower number = higher priority");
            updatedCpuMeta.put("mlfqQ0", 2);
            updatedCpuMeta.put("mlfqQ1", 5);
            updatedCpuMeta.put("mlfqQ2", 10);
            updatedCpuMeta.put("mlfqBoost", 25);

            DatasetUpdateRequestDto updateCpu = new DatasetUpdateRequestDto(
                    UUID.randomUUID().toString(),
                    cpuDatasetId,
                    1,
                    "Initial CPU Dataset",
                    "CPU v1 description",
                    "PRIVATE",
                    validCpuCanonicalV2(),
                    updatedCpuMeta
            );
            ResponseEnvelope<?> cpuUpdateResp = client.send(RequestEnvelope.of(OperationType.DATASET_UPDATE, updateCpu), OperationType.DATASET_UPDATE).get(10, TimeUnit.SECONDS);
            assertTrue(cpuUpdateResp.isOk(), "CPU update must succeed: " + (cpuUpdateResp.getError() != null ? cpuUpdateResp.getError().getMessage() : ""));
            DatasetDetailDto updatedCpu = (DatasetDetailDto) cpuUpdateResp.getData();
            assertEquals(2, updatedCpu.getVersion());
        }

        // 4. FULL SERVER AND CONNECTION POOL SHUTDOWN
        server.close();
        server = null;
        appPool.close();
        appPool = null;

        // 5. RESTART FRESH CONNECTION POOL AND FRESH SERVER (ON SAME POSTGRESQL SCHEMA)
        DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(2, 8);
        appPool = new DatabaseConnectionPool(isolatedAppConfig);

        ServerConfig newServerConfig = ServerConfig.ofEphemeral(8, 4, 16);
        server = new AlgoVisualServer(newServerConfig, keyManager, appPool);
        server.start();
        int newPort = server.getPort();

        // 6. CONNECT FRESH CLIENT AND VERIFY DURABLE RESTORATION
        try (ClientAsyncTransport freshClient = createClient(newPort)) {
            loginUser(freshClient, USERNAME, PASSWORD);

            // Verify Graph dataset loaded after restart
            ResponseEnvelope<?> loadGraphResp = freshClient.send(
                    RequestEnvelope.of(OperationType.DATASET_LOAD, new DatasetLoadRequestDto(graphDatasetId, UUID.randomUUID().toString())),
                    OperationType.DATASET_LOAD
            ).get(10, TimeUnit.SECONDS);
            assertTrue(loadGraphResp.isOk(), "Graph dataset must load successfully after server restart: " + (loadGraphResp.getError() != null ? loadGraphResp.getError().getMessage() : ""));
            DatasetDetailDto loadedGraph = (DatasetDetailDto) loadGraphResp.getData();

            assertEquals(2, loadedGraph.getVersion(), "Graph version 2 must persist across restart");
            assertEquals(
                    JsonParser.parseString(validGraphCanonicalV2()),
                    JsonParser.parseString(loadedGraph.getCanonicalData()),
                    "Graph canonical JSON structure must match across restart"
            );
            assertNotNull(loadedGraph.getConfigMetadata());
            assertEquals("A*", loadedGraph.getConfigMetadata().get("algorithm"));
            assertEquals("Directed", loadedGraph.getConfigMetadata().get("mode"));
            assertEquals("V0", loadedGraph.getConfigMetadata().get("source"));
            assertEquals("V10", loadedGraph.getConfigMetadata().get("destination"));

            // Verify CPU dataset loaded after restart
            ResponseEnvelope<?> loadCpuResp = freshClient.send(
                    RequestEnvelope.of(OperationType.DATASET_LOAD, new DatasetLoadRequestDto(cpuDatasetId, UUID.randomUUID().toString())),
                    OperationType.DATASET_LOAD
            ).get(10, TimeUnit.SECONDS);
            assertTrue(loadCpuResp.isOk(), "CPU dataset must load successfully after server restart: " + (loadCpuResp.getError() != null ? loadCpuResp.getError().getMessage() : ""));
            DatasetDetailDto loadedCpu = (DatasetDetailDto) loadCpuResp.getData();

            assertEquals(2, loadedCpu.getVersion(), "CPU version 2 must persist across restart");
            assertEquals(
                    JsonParser.parseString(validCpuCanonicalV2()),
                    JsonParser.parseString(loadedCpu.getCanonicalData()),
                    "CPU canonical JSON structure must match across restart"
            );
            assertNotNull(loadedCpu.getConfigMetadata());
            assertEquals("MLFQ", loadedCpu.getConfigMetadata().get("algorithm"));
            assertEquals(4, ((Number) loadedCpu.getConfigMetadata().get("quantum")).intValue());
            assertEquals(2, ((Number) loadedCpu.getConfigMetadata().get("mlfqQ0")).intValue());
            assertEquals(5, ((Number) loadedCpu.getConfigMetadata().get("mlfqQ1")).intValue());
            assertEquals(10, ((Number) loadedCpu.getConfigMetadata().get("mlfqQ2")).intValue());
            assertEquals(25, ((Number) loadedCpu.getConfigMetadata().get("mlfqBoost")).intValue());
        }
    }
}
