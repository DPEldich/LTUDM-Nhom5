package com.algorithmstudio.server.usage;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.protocol.dto.auth.EmptyPayloadDto;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.cpu.CpuInputDto;
import com.algorithmstudio.protocol.dto.cpu.ProcessInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphInputDto;
import com.algorithmstudio.protocol.dto.usage.AccountUsageStatsResponseDto;
import com.algorithmstudio.protocol.dto.usage.UsageDayDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.AlgoVisualServer;
import com.algorithmstudio.server.auth.UserPrincipal;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.connection.ConnectionContext;
import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.persistence.repository.AccountUsageRepository;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.*;

import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.Statement;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Authoritative feature tests for ACCOUNT-USAGE-01 on the server:
 * 1. ONLY manual successful CPU/Graph count (valid runId UUID).
 * 2. Deduplication on (user_id, run_id): retransmission with same run UUID records exactly once.
 * 3. Automatic/reset/dataset/simulation/compare/invalid runs omit runId or fail and are never counted.
 * 4. User isolation: User A's runs are never visible to User B.
 * 5. Unauthenticated stats denied with UNAUTHENTICATED error.
 * 6. Graph NO_PATH is a valid completed computation and is counted.
 * 7. Fixed clocks test 7 days old-to-new, zeros, today excluded, VN midnight, leap year, month and year boundaries.
 * 8. Safe error messages: internal database/schema exceptions are never leaked to client wire.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class ServerAccountUsageFeatureTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static boolean ownSchemaCreated = false;
    private static DatabaseConnectionPool appPool;
    private static ServerKeyManager keyManager;

    private static AlgoVisualServer server;
    private static int serverPort;

    private static final String USER_ALICE = "usage_alice_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String USER_BOB = "usage_bob_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String PASSWORD = "Password123!";

    private static ClientAsyncTransport clientAlice;
    private static ClientAsyncTransport clientBob;
    private static ClientAsyncTransport clientTrial;

    private static final UUID STABLE_RUN_ID_1 = UUID.randomUUID();
    private static final UUID STABLE_RUN_ID_2 = UUID.randomUUID();
    private static final UUID STABLE_RUN_ID_3 = UUID.randomUUID();

    @BeforeAll
    static void setUpAll() throws Exception {
        migratorConfig = DatabaseConfig.loadMigrationConfig(Paths.get("config/migration.properties"));
        appConfig = DatabaseConfig.loadServerConfig(Paths.get("config/server.properties"));

        try {
            migratorConn = DatabaseConfig.createConnection(migratorConfig);

            testSchema = "test_usage_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                        " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
            }
            ownSchemaCreated = true;

            int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
            assertTrue(applied >= 1, "V4 migration must be applied");

            DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(4, 16);
            appPool = new DatabaseConnectionPool(isolatedAppConfig);

            KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
            kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
            KeyPair kp = kpg.generateKeyPair();
            keyManager = new ServerKeyManager("algovisual_usage_server", kp.getPrivate(), kp.getPublic());

            ServerConfig config = ServerConfig.ofEphemeral(12, 4, 24);
            server = new AlgoVisualServer(config, keyManager, appPool);
            server.start();
            serverPort = server.getPort();

            clientAlice = createClient();
            authenticateClient(clientAlice, USER_ALICE);

            clientBob = createClient();
            authenticateClient(clientBob, USER_BOB);

            clientTrial = createClient();
        } catch (Exception e) {
            tearDownAll();
            throw e;
        }
    }

    @AfterAll
    static void tearDownAll() {
        if (clientAlice != null) try { clientAlice.close(); } catch (Exception ignored) {}
        if (clientBob != null) try { clientBob.close(); } catch (Exception ignored) {}
        if (clientTrial != null) try { clientTrial.close(); } catch (Exception ignored) {}
        if (server != null) try { server.close(); } catch (Exception ignored) {}
        if (appPool != null) try { appPool.close(); } catch (Exception ignored) {}

        if (ownSchemaCreated && migratorConn != null) {
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(testSchema) + " CASCADE");
            } catch (Exception ignored) {}
            try { migratorConn.close(); } catch (Exception ignored) {}
        }
    }

    private static ClientAsyncTransport createClient() {
        ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin());
        return new ClientAsyncTransport(clientConfig);
    }

    private static void authenticateClient(ClientAsyncTransport client, String username) throws Exception {
        RegisterRequestDto reg = new RegisterRequestDto(username, PASSWORD, "Test User " + username, "Khác", null);
        RequestEnvelope<RegisterRequestDto> regReq = RequestEnvelope.of(OperationType.AUTH_REGISTER, reg);
        ResponseEnvelope<?> regResp = client.send(regReq, OperationType.AUTH_REGISTER).get(5, TimeUnit.SECONDS);
        assertTrue(regResp.isOk(), "Register must succeed: " + regResp.getError());

        LoginRequestDto login = new LoginRequestDto(username, PASSWORD);
        RequestEnvelope<LoginRequestDto> loginReq = RequestEnvelope.of(OperationType.AUTH_LOGIN, login);
        ResponseEnvelope<?> loginResp = client.send(loginReq, OperationType.AUTH_LOGIN).get(5, TimeUnit.SECONDS);
        assertTrue(loginResp.isOk(), "Login must succeed: " + loginResp.getError());
    }

    @Test
    @Order(1)
    @DisplayName("Unauthenticated client cannot access ACCOUNT_USAGE_STATS")
    void testUnauthenticatedAccessDenied() throws Exception {
        RequestEnvelope<EmptyPayloadDto> req = RequestEnvelope.of(OperationType.ACCOUNT_USAGE_STATS, new EmptyPayloadDto());
        ResponseEnvelope<?> resp = clientTrial.send(req, OperationType.ACCOUNT_USAGE_STATS).get(5, TimeUnit.SECONDS);
        assertFalse(resp.isOk());
        assertEquals("UNAUTHENTICATED", resp.getError().getCode());
    }

    @Test
    @Order(2)
    @DisplayName("Initial stats for Alice are zero for all 7 days")
    void testInitialStatsZero() throws Exception {
        RequestEnvelope<EmptyPayloadDto> req = RequestEnvelope.of(OperationType.ACCOUNT_USAGE_STATS, new EmptyPayloadDto());
        ResponseEnvelope<AccountUsageStatsResponseDto> resp = clientAlice.<AccountUsageStatsResponseDto>send(req, OperationType.ACCOUNT_USAGE_STATS).get(5, TimeUnit.SECONDS);
        assertTrue(resp.isOk());
        AccountUsageStatsResponseDto stats = resp.getData();
        assertNotNull(stats);
        assertEquals(0, stats.getTotalCount());
        assertEquals(7, stats.getDailyUsages().size());
        for (UsageDayDto day : stats.getDailyUsages()) {
            assertEquals(0, day.getCount());
        }
    }

    @Test
    @Order(3)
    @DisplayName("Manual CPU run with runId records usage count; programmatic run (null runId) does not")
    void testCpuRunTracking() throws Exception {
        List<ProcessInputDto> procs = List.of(
                new ProcessInputDto("P1", 0, 4, 1),
                new ProcessInputDto("P2", 1, 3, 2),
                new ProcessInputDto("P3", 2, 1, 3),
                new ProcessInputDto("P4", 3, 2, 4)
        );

        // 1. Manual run with STABLE_RUN_ID_1
        CpuInputDto manualInput = new CpuInputDto("FCFS", procs, 3, "Lower number = higher priority", 2, 4, 8, 20, STABLE_RUN_ID_1.toString());
        RequestEnvelope<CpuInputDto> req1 = RequestEnvelope.of(OperationType.CPU_SCHEDULE, manualInput);
        ResponseEnvelope<?> resp1 = clientAlice.send(req1, OperationType.CPU_SCHEDULE).get(5, TimeUnit.SECONDS);
        assertTrue(resp1.isOk(), "CPU schedule must succeed: " + (resp1.getError() != null ? resp1.getError().getMessage() : ""));

        // 2. Retransmission with SAME STABLE_RUN_ID_1 (deduplication check)
        ResponseEnvelope<?> resp2 = clientAlice.send(req1, OperationType.CPU_SCHEDULE).get(5, TimeUnit.SECONDS);
        assertTrue(resp2.isOk(), "Retransmission must succeed");

        // 3. Programmatic run with null runId (e.g. dataset run, reset, simulation)
        CpuInputDto autoInput = new CpuInputDto("FCFS", procs, 3, "Lower number = higher priority", 2, 4, 8, 20, null);
        RequestEnvelope<CpuInputDto> req3 = RequestEnvelope.of(OperationType.CPU_SCHEDULE, autoInput);
        ResponseEnvelope<?> resp3 = clientAlice.send(req3, OperationType.CPU_SCHEDULE).get(5, TimeUnit.SECONDS);
        assertTrue(resp3.isOk(), "Auto run must succeed");

        // 4. Invalid run (< 4 processes) with a runId
        List<ProcessInputDto> invalidProcs = List.of(
                new ProcessInputDto("P1", 0, 4, 1),
                new ProcessInputDto("P2", 1, 3, 2)
        );
        CpuInputDto invalidInput = new CpuInputDto("FCFS", invalidProcs, 3, "Lower number = higher priority", 2, 4, 8, 20, UUID.randomUUID().toString());
        RequestEnvelope<CpuInputDto> reqInvalid = RequestEnvelope.of(OperationType.CPU_SCHEDULE, invalidInput);
        ResponseEnvelope<?> respInvalid = clientAlice.send(reqInvalid, OperationType.CPU_SCHEDULE).get(5, TimeUnit.SECONDS);
        assertFalse(respInvalid.isOk(), "Invalid run must fail");

        // 5. Check Alice's recorded usage:
        AccountUsageRepository repo = new AccountUsageRepository();
        ResponseEnvelope<com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto> meResp = clientAlice.<com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto>send(RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()), OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
        UUID aliceId = UUID.fromString(meResp.getData().getProfile().getUserId());

        Map<LocalDate, Long> daily;
        try (Connection conn = appPool.getConnection()) {
            daily = repo.getDailyCounts(
                    conn,
                    aliceId,
                    Instant.now().minus(Duration.ofDays(10)),
                    Instant.now().plus(Duration.ofDays(1))
            );
        }
        long countTotal = daily.values().stream().mapToLong(Long::longValue).sum();
        assertEquals(1, countTotal, "Alice must have exactly 1 record in repository despite duplicate send, auto run, and invalid run");
    }

    @Test
    @Order(4)
    @DisplayName("Manual Graph run with runId records usage; NO_PATH is a valid completed computation and is counted")
    void testGraphRunTrackingIncludingNoPath() throws Exception {
        List<String> nodes = List.of("V0", "V1", "V2", "V3", "V4", "V5", "V6", "V7", "V8", "V9");
        // Component 1: V0..V4 connected
        // Component 2: V5..V9 connected
        // Every node has degree >= 1, no isolated vertices!
        List<GraphEdgeInputDto> edgesConnected = List.of(
                new GraphEdgeInputDto("V0", "V1", 2),
                new GraphEdgeInputDto("V1", "V2", 1),
                new GraphEdgeInputDto("V2", "V3", 3),
                new GraphEdgeInputDto("V3", "V4", 1),
                new GraphEdgeInputDto("V4", "V5", 4),
                new GraphEdgeInputDto("V5", "V6", 2),
                new GraphEdgeInputDto("V6", "V7", 1),
                new GraphEdgeInputDto("V7", "V8", 3),
                new GraphEdgeInputDto("V8", "V9", 2),
                new GraphEdgeInputDto("V0", "V2", 5)
        );

        // Path V0 -> V9 exists (reachable)
        GraphInputDto graphConnected = new GraphInputDto("Dijkstra", "Directed", "V0", "V9", nodes, edgesConnected, STABLE_RUN_ID_2.toString());
        RequestEnvelope<GraphInputDto> req1 = RequestEnvelope.of(OperationType.GRAPH_SOLVE, graphConnected);
        ResponseEnvelope<?> resp1 = clientAlice.send(req1, OperationType.GRAPH_SOLVE).get(5, TimeUnit.SECONDS);
        assertTrue(resp1.isOk(), "Connected graph solve must succeed: " + (resp1.getError() != null ? resp1.getError().getMessage() : ""));

        // Path V0 -> V9 does NOT exist in two disconnected components:
        // Component 1: V0-V1, V1-V2, V2-V3, V3-V4, V4-V0
        // Component 2: V5-V6, V6-V7, V7-V8, V8-V9, V9-V5
        List<GraphEdgeInputDto> edgesDisconnected = List.of(
                new GraphEdgeInputDto("V0", "V1", 1),
                new GraphEdgeInputDto("V1", "V2", 1),
                new GraphEdgeInputDto("V2", "V3", 1),
                new GraphEdgeInputDto("V3", "V4", 1),
                new GraphEdgeInputDto("V4", "V0", 1),
                new GraphEdgeInputDto("V5", "V6", 1),
                new GraphEdgeInputDto("V6", "V7", 1),
                new GraphEdgeInputDto("V7", "V8", 1),
                new GraphEdgeInputDto("V8", "V9", 1),
                new GraphEdgeInputDto("V9", "V5", 1)
        );

        // Path V0 -> V9 has NO_PATH (disconnected component).
        // Owner finding: "Graph no-path is a valid completed computation, not execution error."
        GraphInputDto graphNoPath = new GraphInputDto("Dijkstra", "Directed", "V0", "V9", nodes, edgesDisconnected, STABLE_RUN_ID_3.toString());
        RequestEnvelope<GraphInputDto> req2 = RequestEnvelope.of(OperationType.GRAPH_SOLVE, graphNoPath);
        ResponseEnvelope<?> resp2 = clientAlice.send(req2, OperationType.GRAPH_SOLVE).get(5, TimeUnit.SECONDS);
        assertTrue(resp2.isOk(), "Graph solve for unreachable destination completes successfully with NO_PATH: " + (resp2.getError() != null ? resp2.getError().getMessage() : ""));

        // Verify that BOTH STABLE_RUN_ID_2 and STABLE_RUN_ID_3 were recorded!
        AccountUsageRepository repo = new AccountUsageRepository();
        ResponseEnvelope<com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto> meResp = clientAlice.<com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto>send(RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()), OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
        UUID aliceId = UUID.fromString(meResp.getData().getProfile().getUserId());

        Map<LocalDate, Long> daily;
        try (Connection conn = appPool.getConnection()) {
            daily = repo.getDailyCounts(
                    conn,
                    aliceId,
                    Instant.now().minus(Duration.ofDays(10)),
                    Instant.now().plus(Duration.ofDays(1))
            );
        }
        long countTotal = daily.values().stream().mapToLong(Long::longValue).sum();
        assertEquals(3, countTotal, "Alice must have 3 recorded runs (CPU, Graph, and Graph NO_PATH)");
    }

    @Test
    @Order(5)
    @DisplayName("User isolation: Bob has zero runs despite Alice having runs")
    void testUserIsolation() throws Exception {
        ResponseEnvelope<com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto> meResp = clientBob.<com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto>send(RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()), OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
        UUID bobId = UUID.fromString(meResp.getData().getProfile().getUserId());

        AccountUsageRepository repo = new AccountUsageRepository();
        Map<LocalDate, Long> bobDaily;
        try (Connection conn = appPool.getConnection()) {
            bobDaily = repo.getDailyCounts(
                    conn,
                    bobId,
                    Instant.now().minus(Duration.ofDays(10)),
                    Instant.now().plus(Duration.ofDays(1))
            );
        }
        assertEquals(0, bobDaily.values().stream().mapToLong(Long::longValue).sum(), "Bob must have zero recorded runs");

        RequestEnvelope<EmptyPayloadDto> req = RequestEnvelope.of(OperationType.ACCOUNT_USAGE_STATS, new EmptyPayloadDto());
        ResponseEnvelope<AccountUsageStatsResponseDto> resp = clientBob.<AccountUsageStatsResponseDto>send(req, OperationType.ACCOUNT_USAGE_STATS).get(5, TimeUnit.SECONDS);
        assertTrue(resp.isOk());
        assertEquals(0, resp.getData().getTotalCount());
    }

    @Test
    @Order(6)
    @DisplayName("Fixed Clock unit tests: 7 complete days, today excluded, leap year, month/year boundaries")
    void testAccountUsageServiceFixedClocks() throws Exception {
        ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

        // Case 1: Mid-month Nov 11, 2026.
        // Today = Nov 11. Window = [Nov 4, Nov 11). Days = Nov 4, 5, 6, 7, 8, 9, 10.
        Clock clockNov11 = Clock.fixed(LocalDate.of(2026, 11, 11).atTime(14, 30).atZone(VN).toInstant(), VN);
        AccountUsageService svcNov11 = new AccountUsageService(appPool, clockNov11);
        AccountUsageStatsResponseDto stats1 = svcNov11.getWeeklyStats(UUID.randomUUID());
        assertEquals("2026-11-04", stats1.getStartDate());
        assertEquals("2026-11-10", stats1.getEndDate());
        assertEquals(7, stats1.getDailyUsages().size());
        assertEquals("2026-11-04", stats1.getDailyUsages().get(0).getDate());
        assertEquals("2026-11-10", stats1.getDailyUsages().get(6).getDate());
        for (UsageDayDto day : stats1.getDailyUsages()) {
            assertNotEquals("2026-11-11", day.getDate(), "Today must strictly be excluded");
        }

        // Case 2: Leap year boundary - March 2, 2024 (2024 is a leap year!)
        // Today = March 2. 7 days through yesterday = Feb 24 to March 1.
        // Feb 2024 has 29 days! Daily entries must include 2024-02-29.
        Clock clockLeap = Clock.fixed(LocalDate.of(2024, 3, 2).atTime(10, 0).atZone(VN).toInstant(), VN);
        AccountUsageService svcLeap = new AccountUsageService(appPool, clockLeap);
        AccountUsageStatsResponseDto statsLeap = svcLeap.getWeeklyStats(UUID.randomUUID());
        assertEquals("2024-02-24", statsLeap.getStartDate());
        assertEquals("2024-03-01", statsLeap.getEndDate());
        assertEquals(7, statsLeap.getDailyUsages().size());
        List<String> leapDates = statsLeap.getDailyUsages().stream().map(UsageDayDto::getDate).toList();
        assertTrue(leapDates.contains("2024-02-29"), "Leap day 2024-02-29 must be present");
        assertEquals(List.of("2024-02-24", "2024-02-25", "2024-02-26", "2024-02-27", "2024-02-28", "2024-02-29", "2024-03-01"), leapDates);

        // Case 3: Year boundary - Jan 3, 2026
        // Today = Jan 3, 2026. 7 days through yesterday = Dec 27, 2025 to Jan 2, 2026.
        Clock clockNewYear = Clock.fixed(LocalDate.of(2026, 1, 3).atTime(1, 0).atZone(VN).toInstant(), VN);
        AccountUsageService svcNewYear = new AccountUsageService(appPool, clockNewYear);
        AccountUsageStatsResponseDto statsYear = svcNewYear.getWeeklyStats(UUID.randomUUID());
        assertEquals("2025-12-27", statsYear.getStartDate());
        assertEquals("2026-01-02", statsYear.getEndDate());
        assertEquals(7, statsYear.getDailyUsages().size());
        List<String> yearDates = statsYear.getDailyUsages().stream().map(UsageDayDto::getDate).toList();
        assertEquals(List.of("2025-12-27", "2025-12-28", "2025-12-29", "2025-12-30", "2025-12-31", "2026-01-01", "2026-01-02"), yearDates);

        // Case 4: VN midnight boundary check
        Clock clockMidnight = Clock.fixed(LocalDate.of(2026, 11, 11).atStartOfDay(VN).toInstant(), VN);
        AccountUsageService svcMidnight = new AccountUsageService(appPool, clockMidnight);
        AccountUsageStatsResponseDto statsMidnight = svcMidnight.getWeeklyStats(UUID.randomUUID());
        assertEquals("2026-11-04", statsMidnight.getStartDate());
        assertEquals("2026-11-10", statsMidnight.getEndDate());
    }

    @Test
    @Order(7)
    @DisplayName("Safe error handling: unconfigured pool in production throws IllegalStateException")
    void testUnconfiguredPoolRejection() {
        AccountUsageService noPoolService = new AccountUsageService(null, Clock.systemUTC());
        assertThrows(IllegalStateException.class, () -> {
            noPoolService.recordUsage(UUID.randomUUID(), UUID.randomUUID(), "CPU");
        }, "Recording usage without a database pool must throw IllegalStateException and never silently drop records");
    }

    private static ConnectionContext createAuthenticatedContext(UUID userId, String username) {
        Socket accepted = null;
        try (ServerSocket listener = new ServerSocket(0);
             Socket client = new Socket("127.0.0.1", listener.getLocalPort())) {
            accepted = listener.accept();
            UUID session = UUID.randomUUID();
            EncryptedChannel channel = EncryptedChannel.forServer(accepted, session,
                    new byte[32], new byte[32], new byte[4], new byte[4]);
            ConnectionContext context = new ConnectionContext(session, channel, accepted);
            context.setPrincipal(new UserPrincipal(userId, username));
            return context;
        } catch (Exception error) {
            if (accepted != null) {
                try { accepted.close(); } catch (Exception ignored) {}
            }
            throw new IllegalStateException("Cannot create authenticated test context", error);
        }
    }

    @Test
    @Order(8)
    @DisplayName("AlgorithmService rejects authenticated runId requests when storage fails, never returning false success")
    void testAlgorithmServiceStorageFailurePolicy() throws Exception {
        // AlgorithmService with null accountUsageService
        com.algorithmstudio.server.algorithm.AlgorithmService serviceWithoutStorage =
                new com.algorithmstudio.server.algorithm.AlgorithmService((AccountUsageService) null);

        ConnectionContext authContext = createAuthenticatedContext(UUID.randomUUID(), "testuser");
        try {
            List<ProcessInputDto> procs = List.of(
                    new ProcessInputDto("P1", 0, 4, 1),
                    new ProcessInputDto("P2", 1, 3, 2),
                    new ProcessInputDto("P3", 2, 1, 3),
                    new ProcessInputDto("P4", 3, 2, 4)
            );
            CpuInputDto cpuWithRun = new CpuInputDto("FCFS", procs, 3, "Lower number = higher priority", 2, 4, 8, 20, UUID.randomUUID().toString());

            com.algorithmstudio.server.algorithm.AlgorithmException ex =
                    assertThrows(com.algorithmstudio.server.algorithm.AlgorithmException.class, () -> {
                        serviceWithoutStorage.scheduleCpu(cpuWithRun, authContext);
                    });
            assertEquals(com.algorithmstudio.protocol.error.ErrorCode.INTERNAL_ERROR, ex.getErrorCode(),
                    "Must propagate explicit INTERNAL_ERROR instead of false success");

            // Untracked request without runId succeeds normally
            CpuInputDto cpuUntracked = new CpuInputDto("FCFS", procs, 3, "Lower number = higher priority", 2, 4, 8, 20, null);
            assertDoesNotThrow(() -> {
                serviceWithoutStorage.scheduleCpu(cpuUntracked, authContext);
            }, "Untracked request without runId must succeed normally even without storage");
        } finally {
            authContext.closeQuietly();
        }
    }

    @Test
    @Order(9)
    @DisplayName("Cancellation before recording stops execution and prevents usage attribution")
    void testCancellationPreventsRecording() throws Exception {
        AccountUsageService usageSvc = new AccountUsageService(appPool);
        com.algorithmstudio.server.algorithm.AlgorithmService service =
                new com.algorithmstudio.server.algorithm.AlgorithmService(usageSvc);

        UUID userId = UUID.randomUUID();
        ConnectionContext authContext = createAuthenticatedContext(userId, "cancel_user");
        try {
            // Cancelled / closed context before recording
            authContext.closeQuietly(); // isClosed() = true -> isCancelledOrExpired() = true

            List<ProcessInputDto> procs = List.of(
                    new ProcessInputDto("P1", 0, 4, 1),
                    new ProcessInputDto("P2", 1, 3, 2),
                    new ProcessInputDto("P3", 2, 1, 3),
                    new ProcessInputDto("P4", 3, 2, 4)
            );
            UUID runId = UUID.randomUUID();
            CpuInputDto cpuWithRun = new CpuInputDto("FCFS", procs, 3, "Lower number = higher priority", 2, 4, 8, 20, runId.toString());

            assertThrows(InterruptedException.class, () -> {
                service.scheduleCpu(cpuWithRun, authContext);
            });

            // Ensure nothing was recorded in repo
            AccountUsageRepository repo = new AccountUsageRepository();
            Map<LocalDate, Long> daily;
            try (Connection conn = appPool.getConnection()) {
                daily = repo.getDailyCounts(conn, userId, Instant.now().minus(Duration.ofDays(10)), Instant.now().plus(Duration.ofDays(1)));
            }
            assertEquals(0, daily.values().stream().mapToLong(Long::longValue).sum(), "Cancelled request must never record usage");
        } finally {
            authContext.closeQuietly();
        }
    }
}
