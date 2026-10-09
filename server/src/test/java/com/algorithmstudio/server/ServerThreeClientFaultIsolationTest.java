package com.algorithmstudio.server;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto;
import com.algorithmstudio.protocol.dto.auth.EmptyPayloadDto;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.cpu.CpuInputDto;
import com.algorithmstudio.protocol.dto.cpu.CpuScheduleResponseDto;
import com.algorithmstudio.protocol.dto.cpu.ProcessInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphSolveResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BE-10 Concurrency and Fault Isolation Integration Test.
 *
 * Verifies:
 * 1. Three simultaneous encrypted socket clients with distinct authenticated principals.
 * 2. Distinct session keys, nonces, and session identities across all three clients.
 * 3. Simultaneous distinct requests (Graph Solve, CPU Schedule, Auth Me) receive correlated distinct responses.
 * 4. Fault isolation: one malformed or error request from one client does NOT break or affect other clients.
 * 5. Corrupted raw socket frames from a rogue client are isolated and cleanly closed without disturbing good clients.
 */
public class ServerThreeClientFaultIsolationTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static boolean ownSchemaCreated = false;
    private static DatabaseConnectionPool appPool;
    private static ServerKeyManager keyManager;

    @BeforeAll
    static void setUpAll() throws Exception {
        Path migPath = Files.exists(Paths.get("config/migration.properties"))
                ? Paths.get("config/migration.properties")
                : Paths.get("../config/migration.properties");
        migratorConfig = DatabaseConfig.loadMigrationConfig(migPath);

        Path srvPath = Files.exists(Paths.get("config/server.properties"))
                ? Paths.get("config/server.properties")
                : Paths.get("../config/server.properties");
        appConfig = DatabaseConfig.loadServerConfig(srvPath);

        migratorConn = DatabaseConfig.createConnection(migratorConfig);

        testSchema = "test_be10_concurrency_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        try (Statement stmt = migratorConn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                    " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
        }
        ownSchemaCreated = true;

        int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
        assertTrue(applied >= 1, "Migrations must be applied to test schema");

        DatabaseConfig isolatedConfig = appConfig.withSchema(testSchema).withPoolSize(2, 6);
        appPool = new DatabaseConnectionPool(isolatedConfig);

        KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
        kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
        KeyPair kp = kpg.generateKeyPair();
        keyManager = new ServerKeyManager("algovisual_be10_concurrency", kp.getPrivate(), kp.getPublic());
    }

    @AfterAll
    static void tearDownAll() {
        Throwable cleanupError = null;
        if (appPool != null) {
            try {
                appPool.close();
            } catch (Exception e) {
                cleanupError = e;
            }
        }
        if (migratorConn != null) {
            try {
                if (testSchema != null && ownSchemaCreated) {
                    try (Statement stmt = migratorConn.createStatement()) {
                        stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(testSchema) + " CASCADE");
                    }
                }
            } catch (Exception e) {
                if (cleanupError == null) cleanupError = e;
            } finally {
                try {
                    migratorConn.close();
                } catch (Exception e) {
                    if (cleanupError == null) cleanupError = e;
                }
            }
        }
        if (cleanupError != null) {
            fail("Cleanup failed: " + cleanupError.getMessage(), cleanupError);
        }
    }

    @Test
    @DisplayName("3 simultaneous encrypted socket clients: distinct authenticated principals, session keys, and concurrent responses")
    void testThreeSimultaneousClientsDistinctPrincipalsSessionKeysAndResponses() throws Exception {
        ServerConfig srvConfig = ServerConfig.ofEphemeral(8, 4, 16);
        com.algorithmstudio.server.dispatcher.OperationDispatcher dispatcher = new com.algorithmstudio.server.dispatcher.OperationDispatcher();
        try (AlgoVisualServer server = new AlgoVisualServer(srvConfig, keyManager, dispatcher, appPool)) {
            server.start();
            int serverPort = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin());

            try (ClientAsyncTransport client1 = new ClientAsyncTransport(clientConfig);
                 ClientAsyncTransport client2 = new ClientAsyncTransport(clientConfig);
                 ClientAsyncTransport client3 = new ClientAsyncTransport(clientConfig)) {

                // Register and authenticate 3 distinct principals
                String user1 = "alice_" + UUID.randomUUID().toString().substring(0, 6);
                String user2 = "bob_" + UUID.randomUUID().toString().substring(0, 6);
                String user3 = "carol_" + UUID.randomUUID().toString().substring(0, 6);
                String pass = "StrongPass123!";

                // Register all 3 users
                client1.send(RequestEnvelope.of(OperationType.AUTH_REGISTER, new RegisterRequestDto(user1, pass, "Alice User", "Nữ", "1995-05-15")), OperationType.AUTH_REGISTER).get(5, TimeUnit.SECONDS);
                client2.send(RequestEnvelope.of(OperationType.AUTH_REGISTER, new RegisterRequestDto(user2, pass, "Bob User", "Nam", "1994-04-14")), OperationType.AUTH_REGISTER).get(5, TimeUnit.SECONDS);
                client3.send(RequestEnvelope.of(OperationType.AUTH_REGISTER, new RegisterRequestDto(user3, pass, "Carol User", "Nữ", "1996-06-16")), OperationType.AUTH_REGISTER).get(5, TimeUnit.SECONDS);

                // Log in all 3 users
                ResponseEnvelope<?> login1 = client1.send(RequestEnvelope.of(OperationType.AUTH_LOGIN, new LoginRequestDto(user1, pass)), OperationType.AUTH_LOGIN).get(5, TimeUnit.SECONDS);
                ResponseEnvelope<?> login2 = client2.send(RequestEnvelope.of(OperationType.AUTH_LOGIN, new LoginRequestDto(user2, pass)), OperationType.AUTH_LOGIN).get(5, TimeUnit.SECONDS);
                ResponseEnvelope<?> login3 = client3.send(RequestEnvelope.of(OperationType.AUTH_LOGIN, new LoginRequestDto(user3, pass)), OperationType.AUTH_LOGIN).get(5, TimeUnit.SECONDS);

                assertTrue(login1.isOk(), "Login 1 must succeed");
                assertTrue(login2.isOk(), "Login 2 must succeed");
                assertTrue(login3.isOk(), "Login 3 must succeed");

                AuthProfileResponseDto prof1 = (AuthProfileResponseDto) login1.getData();
                AuthProfileResponseDto prof2 = (AuthProfileResponseDto) login2.getData();
                AuthProfileResponseDto prof3 = (AuthProfileResponseDto) login3.getData();

                // Verify distinct authenticated principals
                assertEquals(user1, prof1.getProfile().getUsername());
                assertEquals(user2, prof2.getProfile().getUsername());
                assertEquals(user3, prof3.getProfile().getUsername());
                Set<String> userIds = Set.of(prof1.getProfile().getUserId(), prof2.getProfile().getUserId(), prof3.getProfile().getUserId());
                assertEquals(3, userIds.size(), "All 3 authenticated user UUIDs must be mutually distinct");

                // Retrieve established active channels via test-side reflection helper (no production test API)
                com.algorithmstudio.protocol.crypto.EncryptedChannel ch1 = getActiveChannel(client1);
                com.algorithmstudio.protocol.crypto.EncryptedChannel ch2 = getActiveChannel(client2);
                com.algorithmstudio.protocol.crypto.EncryptedChannel ch3 = getActiveChannel(client3);
                assertNotNull(ch1);
                assertNotNull(ch2);
                assertNotNull(ch3);

                // Pairwise distinct session IDs
                assertNotEquals(ch1.getSessionId(), ch2.getSessionId());
                assertNotEquals(ch2.getSessionId(), ch3.getSessionId());
                assertNotEquals(ch1.getSessionId(), ch3.getSessionId());

                byte[] kSend1 = getSendKeyBytes(ch1);
                byte[] kSend2 = getSendKeyBytes(ch2);
                byte[] kSend3 = getSendKeyBytes(ch3);

                byte[] kRecv1 = getRecvKeyBytes(ch1);
                byte[] kRecv2 = getRecvKeyBytes(ch2);
                byte[] kRecv3 = getRecvKeyBytes(ch3);

                byte[] nSend1 = getSendNoncePrefix(ch1);
                byte[] nSend2 = getSendNoncePrefix(ch2);
                byte[] nSend3 = getSendNoncePrefix(ch3);

                byte[] nRecv1 = getRecvNoncePrefix(ch1);
                byte[] nRecv2 = getRecvNoncePrefix(ch2);
                byte[] nRecv3 = getRecvNoncePrefix(ch3);

                try {
                    // Pairwise distinct client-to-server (send) keys in-memory without logging material
                    assertFalse(Arrays.equals(kSend1, kSend2));
                    assertFalse(Arrays.equals(kSend2, kSend3));
                    assertFalse(Arrays.equals(kSend1, kSend3));

                    // Pairwise distinct server-to-client (recv) keys in-memory without logging material
                    assertFalse(Arrays.equals(kRecv1, kRecv2));
                    assertFalse(Arrays.equals(kRecv2, kRecv3));
                    assertFalse(Arrays.equals(kRecv1, kRecv3));

                    // Pairwise distinct client send nonce prefixes
                    assertFalse(Arrays.equals(nSend1, nSend2));
                    assertFalse(Arrays.equals(nSend2, nSend3));
                    assertFalse(Arrays.equals(nSend1, nSend3));

                    // Pairwise distinct server recv nonce prefixes
                    assertFalse(Arrays.equals(nRecv1, nRecv2));
                    assertFalse(Arrays.equals(nRecv2, nRecv3));
                    assertFalse(Arrays.equals(nRecv1, nRecv3));
                } finally {
                    // Wipe key and nonce byte copies promptly
                    Arrays.fill(kSend1, (byte) 0);
                    Arrays.fill(kSend2, (byte) 0);
                    Arrays.fill(kSend3, (byte) 0);
                    Arrays.fill(kRecv1, (byte) 0);
                    Arrays.fill(kRecv2, (byte) 0);
                    Arrays.fill(kRecv3, (byte) 0);
                    Arrays.fill(nSend1, (byte) 0);
                    Arrays.fill(nSend2, (byte) 0);
                    Arrays.fill(nSend3, (byte) 0);
                    Arrays.fill(nRecv1, (byte) 0);
                    Arrays.fill(nRecv2, (byte) 0);
                    Arrays.fill(nRecv3, (byte) 0);
                }

                // Verify 3 distinct active sessions in server registry
                assertEquals(3, server.getRegistry().getActiveCount(), "Server registry must track exactly 3 active sessions");
                assertEquals(user1, server.getRegistry().get(ch1.getSessionId()).getPrincipal().getUsername());
                assertEquals(user2, server.getRegistry().get(ch2.getSessionId()).getPrincipal().getUsername());
                assertEquals(user3, server.getRegistry().get(ch3.getSessionId()).getPrincipal().getUsername());

                // Build diverse requests:
                // Client 1: GRAPH_SOLVE (10 vertices minimum domain rule, 11 edges including parallel edge)
                List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J");
                List<GraphEdgeInputDto> edges = List.of(
                        new GraphEdgeInputDto("A", "B", 1),
                        new GraphEdgeInputDto("B", "C", 2),
                        new GraphEdgeInputDto("C", "D", 3),
                        new GraphEdgeInputDto("D", "E", 4),
                        new GraphEdgeInputDto("E", "F", 5),
                        new GraphEdgeInputDto("F", "G", 6),
                        new GraphEdgeInputDto("G", "H", 7),
                        new GraphEdgeInputDto("H", "I", 8),
                        new GraphEdgeInputDto("I", "J", 9),
                        new GraphEdgeInputDto("A", "C", 10), // alternative edge
                        new GraphEdgeInputDto("B", "C", 5)   // parallel edge B->C with higher weight
                );
                GraphInputDto graphInput = new GraphInputDto("Dijkstra", "Directed", "A", "J", nodes, edges);
                RequestEnvelope<GraphInputDto> req1 = RequestEnvelope.of(OperationType.GRAPH_SOLVE, graphInput);

                // Client 2: CPU_SCHEDULE (4 processes, arrival=0 allowed, burst > 0, FCFS)
                List<ProcessInputDto> processes = List.of(
                        new ProcessInputDto("P1", 0, 4, 2),
                        new ProcessInputDto("P2", 1, 2, 1),
                        new ProcessInputDto("P3", 2, 3, 3),
                        new ProcessInputDto("P4", 3, 1, 4)
                );
                CpuInputDto cpuInput = new CpuInputDto("FCFS", processes, 3, "Lower number = higher priority", 2, 4, 8, 20);
                RequestEnvelope<CpuInputDto> req2 = RequestEnvelope.of(OperationType.CPU_SCHEDULE, cpuInput);

                // Client 3: AUTH_ME
                RequestEnvelope<EmptyPayloadDto> req3 = RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto());

                // Deterministic concurrent admission barrier on server
                java.util.concurrent.CountDownLatch arriveBarrier = new java.util.concurrent.CountDownLatch(3);
                java.util.concurrent.CountDownLatch releaseBarrier = new java.util.concurrent.CountDownLatch(1);

                com.algorithmstudio.server.dispatcher.OperationHandler origGraph = dispatcher.getHandler(OperationType.GRAPH_SOLVE);
                com.algorithmstudio.server.dispatcher.OperationHandler origCpu = dispatcher.getHandler(OperationType.CPU_SCHEDULE);
                com.algorithmstudio.server.dispatcher.OperationHandler origAuthMe = dispatcher.getHandler(OperationType.AUTH_ME);

                dispatcher.registerHandler(OperationType.GRAPH_SOLVE, (req, ctx) -> {
                    arriveBarrier.countDown();
                    assertTrue(releaseBarrier.await(5, TimeUnit.SECONDS), "Barrier release timeout");
                    return origGraph.handle(req, ctx);
                });
                dispatcher.registerHandler(OperationType.CPU_SCHEDULE, (req, ctx) -> {
                    arriveBarrier.countDown();
                    assertTrue(releaseBarrier.await(5, TimeUnit.SECONDS), "Barrier release timeout");
                    return origCpu.handle(req, ctx);
                });
                dispatcher.registerHandler(OperationType.AUTH_ME, (req, ctx) -> {
                    arriveBarrier.countDown();
                    assertTrue(releaseBarrier.await(5, TimeUnit.SECONDS), "Barrier release timeout");
                    return origAuthMe.handle(req, ctx);
                });

                // Fire all 3 requests simultaneously!
                CompletableFuture<ResponseEnvelope<GraphSolveResponseDto>> f1 = client1.send(req1, OperationType.GRAPH_SOLVE);
                CompletableFuture<ResponseEnvelope<CpuScheduleResponseDto>> f2 = client2.send(req2, OperationType.CPU_SCHEDULE);
                CompletableFuture<ResponseEnvelope<AuthProfileResponseDto>> f3 = client3.send(req3, OperationType.AUTH_ME);

                // Deterministically assert that all 3 requests arrive concurrently before release
                assertTrue(arriveBarrier.await(5, TimeUnit.SECONDS), "All 3 requests must arrive and overlap concurrently on server");
                releaseBarrier.countDown();

                CompletableFuture.allOf(f1, f2, f3).get(10, TimeUnit.SECONDS);

                ResponseEnvelope<GraphSolveResponseDto> resp1 = f1.get();
                ResponseEnvelope<CpuScheduleResponseDto> resp2 = f2.get();
                ResponseEnvelope<AuthProfileResponseDto> resp3 = f3.get();

                // Restore original handlers
                dispatcher.registerHandler(OperationType.GRAPH_SOLVE, origGraph);
                dispatcher.registerHandler(OperationType.CPU_SCHEDULE, origCpu);
                dispatcher.registerHandler(OperationType.AUTH_ME, origAuthMe);

                // Verify Client 1 response: exact correlation, exact cost (45), exact path
                assertTrue(resp1.isOk(), "Graph Solve must be ok");
                assertEquals(req1.getRequestId(), resp1.getRequestId());
                assertEquals("Dijkstra", resp1.getData().getAlgorithm());
                assertEquals("J", resp1.getData().getDestination());
                assertEquals(List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J"), resp1.getData().getPath());
                assertEquals(45, resp1.getData().getTotalCost());

                // Verify Client 2 response: exact correlation, exact metrics
                assertTrue(resp2.isOk(), "CPU Schedule must be ok");
                assertEquals(req2.getRequestId(), resp2.getRequestId());
                assertEquals("FCFS", resp2.getData().getAlgorithm());
                assertEquals(4, resp2.getData().getMetrics().size());
                assertEquals(3.25, resp2.getData().getAvgWait(), 0.001);
                assertEquals(7.25, resp2.getData().getAvgCompletion(), 0.001);
                assertEquals(5.75, resp2.getData().getAvgTurnaround(), 0.001);
                assertEquals(0.4, resp2.getData().getThroughput(), 0.001);
                assertEquals(10, resp2.getData().getMakespan());

                // Verify Client 3 response: exact correlation, exact user
                assertTrue(resp3.isOk(), "Auth Me must be ok");
                assertEquals(req3.getRequestId(), resp3.getRequestId());
                assertEquals(user3, resp3.getData().getProfile().getUsername());

                // All request IDs are distinct
                Set<String> requestIds = Set.of(resp1.getRequestId(), resp2.getRequestId(), resp3.getRequestId());
                assertEquals(3, requestIds.size(), "Each response must have a unique request ID matching its envelope");
            }
        }
    }

    @Test
    @DisplayName("Fault isolation: malformed / error request on one client does not break other concurrent clients")
    void testFaultIsolationWhenOneClientSendsErrorRequest() throws Exception {
        ServerConfig srvConfig = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(srvConfig, keyManager, appPool)) {
            server.start();
            int serverPort = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin());

            try (ClientAsyncTransport client1 = new ClientAsyncTransport(clientConfig);
                 ClientAsyncTransport client2 = new ClientAsyncTransport(clientConfig);
                 ClientAsyncTransport client3 = new ClientAsyncTransport(clientConfig)) {

                String user1 = "iso_alice_" + UUID.randomUUID().toString().substring(0, 6);
                String user2 = "iso_bob_" + UUID.randomUUID().toString().substring(0, 6);
                String user3 = "iso_carol_" + UUID.randomUUID().toString().substring(0, 6);
                String pass = "StrongPass123!";

                client1.send(RequestEnvelope.of(OperationType.AUTH_REGISTER, new RegisterRequestDto(user1, pass, "Alice", "Nữ", "1995-01-01")), OperationType.AUTH_REGISTER).get(5, TimeUnit.SECONDS);
                client2.send(RequestEnvelope.of(OperationType.AUTH_REGISTER, new RegisterRequestDto(user2, pass, "Bob", "Nam", "1994-01-01")), OperationType.AUTH_REGISTER).get(5, TimeUnit.SECONDS);
                client3.send(RequestEnvelope.of(OperationType.AUTH_REGISTER, new RegisterRequestDto(user3, pass, "Carol", "Nữ", "1996-01-01")), OperationType.AUTH_REGISTER).get(5, TimeUnit.SECONDS);

                ResponseEnvelope<?> l1 = client1.send(RequestEnvelope.of(OperationType.AUTH_LOGIN, new LoginRequestDto(user1, pass)), OperationType.AUTH_LOGIN).get(5, TimeUnit.SECONDS);
                ResponseEnvelope<?> l2 = client2.send(RequestEnvelope.of(OperationType.AUTH_LOGIN, new LoginRequestDto(user2, pass)), OperationType.AUTH_LOGIN).get(5, TimeUnit.SECONDS);
                ResponseEnvelope<?> l3 = client3.send(RequestEnvelope.of(OperationType.AUTH_LOGIN, new LoginRequestDto(user3, pass)), OperationType.AUTH_LOGIN).get(5, TimeUnit.SECONDS);

                assertTrue(l1.isOk(), "Login 1 must succeed");
                assertTrue(l2.isOk(), "Login 2 must succeed");
                assertTrue(l3.isOk(), "Login 3 must succeed");

                // Client 1 sends valid Graph request (10 vertices minimum)
                List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J");
                List<GraphEdgeInputDto> edges = List.of(
                        new GraphEdgeInputDto("A", "B", 1), new GraphEdgeInputDto("B", "C", 2),
                        new GraphEdgeInputDto("C", "D", 3), new GraphEdgeInputDto("D", "E", 4),
                        new GraphEdgeInputDto("E", "F", 5), new GraphEdgeInputDto("F", "G", 6),
                        new GraphEdgeInputDto("G", "H", 7), new GraphEdgeInputDto("H", "I", 8),
                        new GraphEdgeInputDto("I", "J", 9)
                );
                GraphInputDto validGraph = new GraphInputDto("Dijkstra", "Directed", "A", "J", nodes, edges);
                RequestEnvelope<GraphInputDto> req1 = RequestEnvelope.of(OperationType.GRAPH_SOLVE, validGraph);

                // Client 2 sends INVALID Graph request: violates domain rule of minimum 10 vertices (only 3 vertices)
                GraphInputDto invalidGraph = new GraphInputDto("Dijkstra", "Directed", "A", "C",
                        List.of("A", "B", "C"),
                        List.of(new GraphEdgeInputDto("A", "B", 1), new GraphEdgeInputDto("B", "C", 2)));
                RequestEnvelope<GraphInputDto> req2 = RequestEnvelope.of(OperationType.GRAPH_SOLVE, invalidGraph);

                // Client 3 sends valid CPU request (4 processes, arrival=0 allowed)
                List<ProcessInputDto> processes = List.of(
                        new ProcessInputDto("P1", 0, 5, 1),
                        new ProcessInputDto("P2", 2, 3, 2),
                        new ProcessInputDto("P3", 3, 2, 3),
                        new ProcessInputDto("P4", 4, 1, 4)
                );
                CpuInputDto validCpu = new CpuInputDto("FCFS", processes, 3, "Lower number = higher priority", 2, 4, 8, 20);
                RequestEnvelope<CpuInputDto> req3 = RequestEnvelope.of(OperationType.CPU_SCHEDULE, validCpu);

                // Fire all 3 simultaneously!
                CompletableFuture<ResponseEnvelope<GraphSolveResponseDto>> f1 = client1.send(req1, OperationType.GRAPH_SOLVE);
                CompletableFuture<ResponseEnvelope<GraphSolveResponseDto>> f2 = client2.send(req2, OperationType.GRAPH_SOLVE);
                CompletableFuture<ResponseEnvelope<CpuScheduleResponseDto>> f3 = client3.send(req3, OperationType.CPU_SCHEDULE);

                CompletableFuture.allOf(f1, f2, f3).get(10, TimeUnit.SECONDS);

                ResponseEnvelope<GraphSolveResponseDto> resp1 = f1.get();
                ResponseEnvelope<GraphSolveResponseDto> resp2 = f2.get();
                ResponseEnvelope<CpuScheduleResponseDto> resp3 = f3.get();

                // Client 1 is completely healthy and succeeded!
                assertTrue(resp1.isOk(), "Client 1 must succeed despite Client 2 sending an invalid request");
                assertNotNull(resp1.getData());

                // Client 2 received an error response without crashing server
                assertFalse(resp2.isOk(), "Client 2 must receive error response for invalid graph constraints (< 10 vertices)");
                assertNotNull(resp2.getError());
                assertEquals(ErrorCode.VALIDATION_FAILED.name(), resp2.getError().getCode());

                // Client 3 is completely healthy and succeeded!
                assertTrue(resp3.isOk(), "Client 3 must succeed despite Client 2 sending an invalid request");
                assertNotNull(resp3.getData());

                // Client 2 can immediately recover and send a subsequent valid request
                RequestEnvelope<EmptyPayloadDto> meReq = RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto());
                ResponseEnvelope<?> meResp = client2.send(meReq, OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
                assertTrue(meResp.isOk(), "Client 2 can continue communicating after an error response");
                AuthProfileResponseDto meProf = (AuthProfileResponseDto) meResp.getData();
                assertEquals(user2, meProf.getProfile().getUsername());
            }
        }
    }

    @Test
    @DisplayName("Fault isolation: raw socket sending corrupted garbage frame is disconnected without affecting good clients")
    void testFaultIsolationWhenRogueSocketSendsCorruptedFrame() throws Exception {
        ServerConfig srvConfig = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(srvConfig, keyManager, appPool)) {
            server.start();
            int serverPort = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin());

            try (ClientAsyncTransport client1 = new ClientAsyncTransport(clientConfig);
                 ClientAsyncTransport client2 = new ClientAsyncTransport(clientConfig)) {

                String user1 = "rogue_safe_alice_" + UUID.randomUUID().toString().substring(0, 6);
                String user2 = "rogue_safe_bob_" + UUID.randomUUID().toString().substring(0, 6);
                String pass = "StrongPass123!";

                client1.send(RequestEnvelope.of(OperationType.AUTH_REGISTER, new RegisterRequestDto(user1, pass, "Alice", "Nữ", "1995-01-01")), OperationType.AUTH_REGISTER).get(5, TimeUnit.SECONDS);
                client2.send(RequestEnvelope.of(OperationType.AUTH_REGISTER, new RegisterRequestDto(user2, pass, "Bob", "Nam", "1994-01-01")), OperationType.AUTH_REGISTER).get(5, TimeUnit.SECONDS);
                client1.send(RequestEnvelope.of(OperationType.AUTH_LOGIN, new LoginRequestDto(user1, pass)), OperationType.AUTH_LOGIN).get(5, TimeUnit.SECONDS);
                client2.send(RequestEnvelope.of(OperationType.AUTH_LOGIN, new LoginRequestDto(user2, pass)), OperationType.AUTH_LOGIN).get(5, TimeUnit.SECONDS);

                // Connect a rogue unencrypted socket that immediately pumps corrupted garbage bytes
                try (Socket rogueSocket = new Socket("127.0.0.1", serverPort)) {
                    rogueSocket.setSoTimeout(3000);
                    OutputStream out = rogueSocket.getOutputStream();
                    out.write(new byte[]{0x00, 0x00, 0x00, 0x20}); // frame length 32
                    out.write(new byte[]{
                            (byte) 0xDE, (byte) 0xAD, (byte) 0xBE, (byte) 0xEF,
                            (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE,
                            1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16,
                            17, 18, 19, 20, 21, 22, 23, 24
                    });
                    out.flush();

                    // Read from rogue socket: drain any buffered bytes until EOF (-1)
                    InputStream in = rogueSocket.getInputStream();
                    byte[] buf = new byte[1024];
                    int total = 0;
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        total += n;
                        assertTrue(total < 64 * 1024, "Server must not send unbounded data");
                    }
                    // Loop terminates because in.read returned -1 (EOF), proving rogue socket was closed by server
                }

                // Both legitimate authenticated clients remain completely unaffected and functional!
                ResponseEnvelope<?> resp1 = client1.send(RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()), OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
                ResponseEnvelope<?> resp2 = client2.send(RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()), OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);

                assertTrue(resp1.isOk());
                assertTrue(resp2.isOk());
                AuthProfileResponseDto p1 = (AuthProfileResponseDto) resp1.getData();
                AuthProfileResponseDto p2 = (AuthProfileResponseDto) resp2.getData();
                assertEquals(user1, p1.getProfile().getUsername());
                assertEquals(user2, p2.getProfile().getUsername());
            }
        }
    }

    private static com.algorithmstudio.protocol.crypto.EncryptedChannel getActiveChannel(ClientAsyncTransport transport) throws Exception {
        java.lang.reflect.Field field = ClientAsyncTransport.class.getDeclaredField("activeChannel");
        field.setAccessible(true);
        return (com.algorithmstudio.protocol.crypto.EncryptedChannel) field.get(transport);
    }

    private static byte[] getSendKeyBytes(com.algorithmstudio.protocol.crypto.EncryptedChannel channel) throws Exception {
        java.lang.reflect.Field field = com.algorithmstudio.protocol.crypto.EncryptedChannel.class.getDeclaredField("sendKey");
        field.setAccessible(true);
        javax.crypto.SecretKey key = (javax.crypto.SecretKey) field.get(channel);
        return key.getEncoded().clone();
    }

    private static byte[] getRecvKeyBytes(com.algorithmstudio.protocol.crypto.EncryptedChannel channel) throws Exception {
        java.lang.reflect.Field field = com.algorithmstudio.protocol.crypto.EncryptedChannel.class.getDeclaredField("recvKey");
        field.setAccessible(true);
        javax.crypto.SecretKey key = (javax.crypto.SecretKey) field.get(channel);
        return key.getEncoded().clone();
    }

    private static byte[] getSendNoncePrefix(com.algorithmstudio.protocol.crypto.EncryptedChannel channel) throws Exception {
        java.lang.reflect.Field field = com.algorithmstudio.protocol.crypto.EncryptedChannel.class.getDeclaredField("sendNoncePrefix");
        field.setAccessible(true);
        byte[] arr = (byte[]) field.get(channel);
        return arr.clone();
    }

    private static byte[] getRecvNoncePrefix(com.algorithmstudio.protocol.crypto.EncryptedChannel channel) throws Exception {
        java.lang.reflect.Field field = com.algorithmstudio.protocol.crypto.EncryptedChannel.class.getDeclaredField("recvNoncePrefix");
        field.setAccessible(true);
        byte[] arr = (byte[]) field.get(channel);
        return arr.clone();
    }
}
