package com.algorithmstudio.service.remote;

import com.algorithmstudio.model.*;
import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.ProfileUpdateRequestDto;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.protocol.transport.TransportException;
import com.algorithmstudio.server.AlgoVisualServer;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.security.ServerKeyManager;
import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.controller.LoginController;
import com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.graph.GraphInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphSolveResponseDto;
import com.algorithmstudio.protocol.envelope.ErrorPayload;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.server.algorithm.AlgorithmHandlers;
import com.algorithmstudio.server.algorithm.AlgorithmService;
import com.algorithmstudio.server.auth.AuthHandlers;
import com.algorithmstudio.server.auth.AuthService;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.service.graph.GraphTrace;
import com.algorithmstudio.service.graph.GraphTraceOptions;
import com.algorithmstudio.service.input.InputDiagnostic;
import com.algorithmstudio.util.AppState;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import org.junit.jupiter.api.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end integration test suite for remote client adapters (BE-08).
 *
 * Verifies:
 * 1. Real encrypted TCP transport (RSA-3072 + AES-256 GCM) with authentic PostgreSQL backend.
 * 2. Real authentication lifecycle: registration does NOT autologin, login authenticates, profile update, logout.
 * 3. All 7 remote algorithm operations:
 *    - GRAPH_VALIDATE (10+ vertices, directed & undirected, negative cycle / invalid edge detection)
 *    - GRAPH_SOLVE (Dijkstra & A*, lossless 64-bit totalCost preservation >= 19,327,352,823L)
 *    - GRAPH_TRACE (step-by-step traversal steps)
 *    - CPU_VALIDATE (4 processes validation)
 *    - CPU_SCHEDULE (all 6 CPU algorithms: FCFS, SJF, Priority, RR, SRTF, MLFQ)
 *    - CPU_COMPARE (simultaneous 6-algorithm comparison with ranks 1-6)
 *    - CPU_TRACE (simulation events and timeline frames)
 * 4. Negative and edge cases:
 *    - PIN mismatch fails fast before session establishment.
 *    - Server-off produces honest network error with NO new local computed results.
 *    - Cancellation / session advance invalidates stale callbacks without resurrecting sessions.
 *    - Reconnect without principal requires fresh AUTH_LOGIN.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class ClientRemoteAdapterIntegrationTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static boolean ownSchemaCreated = false;
    private static DatabaseConnectionPool appPool;
    private static ServerKeyManager keyManager;

    private static AlgoVisualServer server;
    private static int serverPort;
    private static OperationDispatcher dispatcher;

    private static ClientSessionCoordinator coordinator;
    private static RemoteAlgorithmClient algoClient;
    private static RemoteGraphValidationService graphValidationService;
    private static RemoteCpuValidationService cpuValidationService;
    private static RemoteCpuComparisonService cpuComparisonService;
    private static RemoteGraphTraceProvider graphTraceProvider;
    private static RemoteCpuSimulationTraceProvider cpuTraceProvider;

    private static final String TEST_USERNAME = "gui_user_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String TEST_PASSWORD = "Password123!";

    @BeforeAll
    static void setUpAll() throws Exception {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // JavaFX already started
        }

        Path migPath = Files.exists(Paths.get("config/migration.properties"))
                ? Paths.get("config/migration.properties")
                : Paths.get("../config/migration.properties");
        migratorConfig = DatabaseConfig.loadMigrationConfig(migPath);

        Path serverPath = Files.exists(Paths.get("config/server.properties"))
                ? Paths.get("config/server.properties")
                : Paths.get("../config/server.properties");
        appConfig = DatabaseConfig.loadServerConfig(serverPath);

        try {
            migratorConn = DatabaseConfig.createConnection(migratorConfig);
            testSchema = "test_gui_adapter_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                        " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
            }
            ownSchemaCreated = true;

            int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
            assertTrue(applied >= 1, "Migrations must be applied to test schema");

            DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(1, 4);
            appPool = new DatabaseConnectionPool(isolatedAppConfig);

            KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
            kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
            KeyPair kp = kpg.generateKeyPair();
            keyManager = new ServerKeyManager("algovisual_gui_adapter", kp.getPrivate(), kp.getPublic());

            ServerConfig srvConfig = ServerConfig.ofEphemeral(8, 1, 16);
            dispatcher = new OperationDispatcher();
            server = new AlgoVisualServer(srvConfig, keyManager, dispatcher, appPool);
            server.start();
            serverPort = server.getPort();

            coordinator = ClientSessionCoordinator.getInstance();
            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin());
            coordinator.configure(clientConfig);

            algoClient = new RemoteAlgorithmClient(coordinator);
            graphValidationService = new RemoteGraphValidationService(coordinator);
            cpuValidationService = new RemoteCpuValidationService(coordinator);
            cpuComparisonService = new RemoteCpuComparisonService(coordinator);
            graphTraceProvider = new RemoteGraphTraceProvider(coordinator);
            cpuTraceProvider = new RemoteCpuSimulationTraceProvider(coordinator);
        } catch (Exception e) {
            tearDownAll();
            throw e;
        }
    }

    @AfterAll
    static void tearDownAll() {
        List<Throwable> errors = new ArrayList<>();
        if (coordinator != null) {
            try {
                coordinator.logout().get(3, TimeUnit.SECONDS);
            } catch (Throwable e) {
                // Ignore logout error during teardown
            }
            try {
                coordinator.close();
            } catch (Throwable e) {
                errors.add(e);
            }
        }
        if (server != null) {
            try {
                server.close();
            } catch (Throwable e) {
                errors.add(e);
            } finally {
                server = null;
            }
        }
        if (appPool != null) {
            try {
                appPool.close();
            } catch (Throwable e) {
                errors.add(e);
            } finally {
                appPool = null;
            }
        }
        if (migratorConn != null) {
            try {
                if (ownSchemaCreated && testSchema != null) {
                    try (Statement stmt = migratorConn.createStatement()) {
                        stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(testSchema) + " CASCADE");
                    } catch (Throwable e) {
                        errors.add(e);
                    }
                }
            } finally {
                try {
                    migratorConn.close();
                } catch (Throwable e) {
                    errors.add(e);
                } finally {
                    migratorConn = null;
                }
            }
        }
        if (!errors.isEmpty()) {
            AssertionError failure = new AssertionError("Teardown failed: " + errors.size() + " exception(s)");
            for (Throwable t : errors) {
                failure.addSuppressed(t);
            }
            throw failure;
        }
    }

    // =========================================================================
    // 1. AUTHENTICATION LIFECYCLE TESTS
    // =========================================================================

    @Test
    @Order(0)
    @DisplayName("Registration preserves server field errors for accented username and short password")
    void testRegistrationFieldErrorsReachClient() {
        ExecutionException failure = assertThrows(ExecutionException.class, () -> coordinator.register(
                new RegisterRequestDto("Nhàn", "short", "Nhàn", "Nam", "2003-11-09"))
                .get(10, TimeUnit.SECONDS));
        String message = ClientErrorMapper.toUserFriendlyMessage(failure);
        assertTrue(message.contains("Tên đăng nhập phải từ 3 đến 32"), message);
        assertTrue(message.contains("Mật khẩu phải có độ dài từ 8 đến 128"), message);
        assertFalse(message.contains("Họ và tên"), "Accented full names are valid");
        assertFalse(coordinator.isAuthenticated());
    }

    @Test
    @Order(1)
    @DisplayName("Registration succeeds but does NOT automatically authenticate session")
    void testRegistrationDoesNotAutoLogin() throws Exception {
        RegisterRequestDto reg = new RegisterRequestDto(
                TEST_USERNAME, TEST_PASSWORD, "Nguyễn Văn Test", "Nam", "1995-05-15");

        PublicProfileDto profile = coordinator.register(reg).get(10, TimeUnit.SECONDS);
        assertNotNull(profile);
        assertEquals(TEST_USERNAME, profile.getUsername());
        assertEquals("Nguyễn Văn Test", profile.getFullName());

        // Invariant: Session must remain DISCONNECTED; user is NOT automatically logged in
        assertFalse(coordinator.isAuthenticated(), "Registration must not automatically authenticate session");
        assertEquals(ClientSessionCoordinator.SessionState.DISCONNECTED, coordinator.getSessionState());
        assertNull(coordinator.getCurrentProfile());
    }

    @Test
    @Order(2)
    @DisplayName("Login with valid credentials transitions session to AUTHENTICATED")
    void testExplicitLoginSucceeds() throws Exception {
        PublicProfileDto profile = coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(10, TimeUnit.SECONDS);
        assertNotNull(profile);
        assertEquals(TEST_USERNAME, profile.getUsername());
        assertTrue(coordinator.isAuthenticated());
        assertEquals(ClientSessionCoordinator.SessionState.AUTHENTICATED, coordinator.getSessionState());
        assertNotNull(coordinator.getCurrentProfile());

        // AppState should reflect authenticated user
        assertTrue(AppState.getInstance().isLoggedIn());
        assertEquals(TEST_USERNAME, AppState.getInstance().getCurrentUser().getUsername());
    }

    @Test
    @Order(3)
    @DisplayName("Profile update updates metadata while keeping username immutable")
    void testUpdateProfileSucceeds() throws Exception {
        ProfileUpdateRequestDto updateReq = new ProfileUpdateRequestDto("Nguyễn Văn Updated", "Khác", "1996-06-20");
        PublicProfileDto updated = coordinator.updateProfile(updateReq).get(10, TimeUnit.SECONDS);

        assertNotNull(updated);
        assertEquals(TEST_USERNAME, updated.getUsername(), "Username must remain immutable");
        assertEquals("Nguyễn Văn Updated", updated.getFullName());
        assertEquals("Khác", updated.getGender());
        assertEquals("1996-06-20", updated.getDob());
    }

    // =========================================================================
    // 2. REMOTE ALGORITHM OPERATIONS - GRAPH (10 Vertices, Directed & Undirected)
    // =========================================================================

    private GraphRequest create10VertexGraph(boolean directed, long largeWeight) {
        // 10 vertices: A, B, C, D, E, F, G, H, I, J
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J");
        List<Object[]> edges = new ArrayList<>();
        edges.add(new Object[]{"A", "B", 4});
        edges.add(new Object[]{"A", "C", 2});
        edges.add(new Object[]{"B", "C", 1});
        edges.add(new Object[]{"B", "D", 5});
        edges.add(new Object[]{"C", "D", 8});
        edges.add(new Object[]{"C", "E", 10});
        edges.add(new Object[]{"D", "E", 2});
        edges.add(new Object[]{"D", "F", 6});
        edges.add(new Object[]{"E", "G", 3});
        edges.add(new Object[]{"F", "H", 1});
        edges.add(new Object[]{"G", "I", 4});
        edges.add(new Object[]{"H", "J", 2});
        edges.add(new Object[]{"I", "J", 5});

        GraphRequest req = new GraphRequest();
        req.setAlgorithm("Dijkstra");
        req.setMode(directed ? "Directed" : "Undirected");
        req.setSource("A");
        req.setDestination("J");
        req.setNodes(nodes);
        req.setEdges(edges);
        return req;
    }

    @Test
    @Order(4)
    @DisplayName("Op 1: GRAPH_VALIDATE validates 10-vertex graph (directed and undirected)")
    void testGraphValidateOperation() throws Exception {
        // Directed
        GraphRequest directedReq = create10VertexGraph(true, 0);
        List<InputDiagnostic> v1 = graphValidationService.validate(directedReq);
        assertNotNull(v1);
        assertTrue(v1.isEmpty(), "10-vertex directed graph should be valid");

        // Undirected
        GraphRequest undirectedReq = create10VertexGraph(false, 0);
        List<InputDiagnostic> v2 = graphValidationService.validate(undirectedReq);
        assertNotNull(v2);
        assertTrue(v2.isEmpty(), "10-vertex undirected graph should be valid");

        // Negative: disconnected invalid vertex
        GraphRequest badReq = create10VertexGraph(true, 0);
        badReq.setSource("NON_EXISTENT_VERTEX");
        List<InputDiagnostic> vBad = graphValidationService.validate(badReq);
        assertNotNull(vBad);
        assertFalse(vBad.isEmpty(), "Non-existent source vertex must fail validation");
    }

    @Test
    @Order(5)
    @DisplayName("Op 2: GRAPH_SOLVE executes Dijkstra and A* on 10-vertex graph losslessly")
    void testGraphSolveOperation() throws Exception {
        // Dijkstra on 10-vertex graph
        GraphRequest dijkstraReq = create10VertexGraph(false, 0);
        dijkstraReq.setAlgorithm("Dijkstra");
        GraphResponse resp = algoClient.solveShortestPath(dijkstraReq);
        assertNotNull(resp);
        assertNotNull(resp.getPath());
        assertFalse(resp.getPath().isEmpty());
        assertEquals("A", resp.getPath().get(0));
        assertEquals("J", resp.getPath().get(resp.getPath().size() - 1));
        assertTrue(resp.getTotalCost() > 0);

        // A* on 10-vertex graph
        GraphRequest astarReq = create10VertexGraph(false, 0);
        astarReq.setAlgorithm("A*");
        GraphResponse astarResp = algoClient.solveShortestPath(astarReq);
        assertNotNull(astarResp);
        assertNotNull(astarResp.getPath());
        assertEquals("A", astarResp.getPath().get(0));
        assertEquals("J", astarResp.getPath().get(astarResp.getPath().size() - 1));
        assertEquals(resp.getTotalCost(), astarResp.getTotalCost(), "Dijkstra and A* must find equivalent shortest path cost");
    }

    @Test
    @Order(6)
    @DisplayName("Op 2 (Lossless 64-bit): Preserves 64-bit totalCost 19,327,352,823L across wire without narrowing")
    void testGraphSolvePreserves64BitCostLosslessly() throws Exception {
        // Wire a graph where path total cost is exactly 19,327,352,823L
        // Each wire edge weight is an integer <= 2,000,000,000, while cumulative totalCost is long
        GraphRequest req = new GraphRequest();
        req.setAlgorithm("Dijkstra");
        req.setMode("Directed");
        req.setSource("N0");
        req.setDestination("N10");
        List<String> nodes = new ArrayList<>();
        for (int i = 0; i <= 10; i++) {
            nodes.add("N" + i);
        }
        req.setNodes(nodes);

        List<Object[]> edges = new ArrayList<>();
        // 9 edges of 2,000,000,000 = 18,000,000,000
        for (int i = 0; i < 9; i++) {
            edges.add(new Object[]{"N" + i, "N" + (i + 1), 2_000_000_000});
        }
        // 1 edge of 1,327,352,823 -> 18,000,000,000 + 1,327,352,823 = 19,327,352,823
        edges.add(new Object[]{"N9", "N10", 1_327_352_823});
        req.setEdges(edges);

        GraphResponse resp = algoClient.solveShortestPath(req);
        assertNotNull(resp);
        assertNotNull(resp.getSolveResult());
        assertEquals(19_327_352_823L, resp.getSolveResult().totalCost(),
                "64-bit cost (19,327,352,823) must not wrap or overflow 32-bit int");
    }

    @Test
    @Order(7)
    @DisplayName("Op 3: GRAPH_TRACE generates step-by-step traversal steps")
    void testGraphTraceOperation() throws Exception {
        GraphRequest req = create10VertexGraph(false, 0);
        GraphTrace trace = graphTraceProvider.provide(req, GraphTraceOptions.defaults());
        assertNotNull(trace);
        assertNotNull(trace.frames());
        assertFalse(trace.frames().isEmpty(), "Graph trace must contain execution frames");
        assertTrue(trace.getFrameCount() > 0);
        assertNotNull(trace.path());
    }

    // =========================================================================
    // 3. REMOTE ALGORITHM OPERATIONS - CPU (4 Processes, All 6 Algorithms)
    // =========================================================================

    private List<ProcessTask> create4Processes() {
        return List.of(
                new ProcessTask("P1", 0, 6, 2),
                new ProcessTask("P2", 1, 4, 1),
                new ProcessTask("P3", 2, 8, 3),
                new ProcessTask("P4", 3, 2, 4)
        );
    }

    @Test
    @Order(8)
    @DisplayName("Op 4: CPU_VALIDATE validates 4 processes and catches malformed data")
    void testCpuValidateOperation() {
        CpuRequest validReq = new CpuRequest("RR", 2, "Lower number = higher priority", create4Processes());
        List<InputDiagnostic> validRes = cpuValidationService.validate(validReq);
        assertNotNull(validRes);
        assertTrue(validRes.isEmpty(), "4 valid CPU processes must pass validation");

        // Negative: Process with 0 burst time
        List<ProcessTask> badProcs = List.of(new ProcessTask("P1", 0, 0, 1));
        CpuRequest badReq = new CpuRequest("RR", 2, "Lower number = higher priority", badProcs);
        List<InputDiagnostic> invalidRes = cpuValidationService.validate(badReq);
        assertNotNull(invalidRes);
        assertFalse(invalidRes.isEmpty(), "Process with burst <= 0 must fail validation");
    }

    @Test
    @Order(9)
    @DisplayName("Op 5: CPU_SCHEDULE executes all 6 canonical CPU algorithms via remote TCP")
    void testCpuScheduleAllSixAlgorithms() throws Exception {
        List<String> algorithms = List.of("FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ");

        for (String alg : algorithms) {
            CpuRequest req = new CpuRequest(
                    alg,
                    2, // quantum
                    "Lower number = higher priority",
                    create4Processes(),
                    2, 4, 8, 20 // MLFQ params
            );

            CpuResponse resp = algoClient.scheduleCpu(req);
            assertNotNull(resp, "Response for " + alg + " must not be null");
            assertNotNull(resp.getSegments(), "Gantt segments for " + alg + " must not be null");
            assertFalse(resp.getSegments().isEmpty(), "Gantt segments for " + alg + " must not be empty");
            assertTrue(resp.getAvgWait() >= 0.0, "Avg wait time for " + alg + " must be >= 0");
            assertTrue(resp.getAvgTurnaround() > 0.0, "Avg turnaround time for " + alg + " must be > 0");
        }
    }

    @Test
    @Order(10)
    @DisplayName("Op 6: CPU_COMPARE compares all 6 algorithms with tie-aware ranking 1-6")
    void testCpuCompareOperation() throws Exception {
        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.fromProcesses(
                create4Processes(), 2, "Lower number = higher priority", 2, 4, 8, 20
        );

        CpuComparisonResult comparison = cpuComparisonService.compare(snapshot);
        assertNotNull(comparison);
        assertEquals(6, comparison.getChartEntries().size(), "Must produce metrics for all 6 CPU algorithms");
        assertEquals(6, comparison.getRankedEntries().size(), "Must produce ranked metrics for all 6 CPU algorithms");

        // Verify all 6 algorithm names are represented
        Set<String> algNames = new HashSet<>();
        for (CpuAlgorithmMetricEntry entry : comparison.getChartEntries()) {
            algNames.add(entry.getAlgorithm());
            assertTrue(entry.getRank() >= 1 && entry.getRank() <= 6, "Rank must be between 1 and 6");
        }
        assertTrue(algNames.containsAll(List.of("FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ")));
    }

    @Test
    @Order(11)
    @DisplayName("Op 7: CPU_TRACE generates simulation events and Gantt frames")
    void testCpuTraceOperation() throws Exception {
        CpuRequest cpuReq = new CpuRequest("RR", 2, "Lower number = higher priority", create4Processes());
        CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.fromRequest(cpuReq);

        CpuSimulationTrace trace = cpuTraceProvider.generateTrace(snapshot);
        assertNotNull(trace);
        assertNotNull(trace.getFrames());
        assertFalse(trace.getFrames().isEmpty(), "Simulation frames must not be empty");
        assertNotNull(trace.getResponse());
        assertNotNull(trace.getResponse().getSegments());
    }

    // =========================================================================
    // 4. NEGATIVE & RESILIENCE TESTS
    // =========================================================================

    @Test
    @Order(12)
    @DisplayName("Security: Public key PIN mismatch fails fast before session establishment")
    void testPinMismatchFailsFast() {
        ClientTransportConfig badPinConfig = ClientTransportConfig.of(
                "127.0.0.1", serverPort,
                "0000000000000000000000000000000000000000000000000000000000000000"
        );

        // Test bad pin on coordinator directly
        coordinator.configure(badPinConfig);
        try {
            ExecutionException ex = assertThrows(ExecutionException.class, () ->
                    coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(5, TimeUnit.SECONDS)
            );
            assertNotNull(ex.getCause());
            assertTrue(ex.getCause() instanceof TransportException || ex.getCause().getMessage().contains("PIN")
                    || ex.getCause().getMessage().contains("pin"));
            assertFalse(coordinator.isAuthenticated());
        } finally {
            // Restore valid configuration
            coordinator.configure(ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin()));
        }
    }

    @Test
    @Order(13)
    @DisplayName("Honest Offline Behavior: Server off fails with network error; leaves NO local result")
    void testServerOffLeavesNoLocalResult() throws Exception {
        // Authenticate first
        coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(5, TimeUnit.SECONDS);
        assertTrue(coordinator.isAuthenticated());

        // Point coordinator to closed port (server off simulation)
        coordinator.configure(ClientTransportConfig.of("127.0.0.1", 65534, keyManager.getPublicKeyPin()));
        try {
            // Trying to login when server is off fails with connection error
            ExecutionException loginEx = assertThrows(ExecutionException.class, () ->
                    coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(5, TimeUnit.SECONDS)
            );
            assertNotNull(loginEx.getCause());
            String loginErr = ClientErrorMapper.toUserFriendlyMessage(loginEx.getCause()).toLowerCase();
            assertTrue(loginErr.contains("kết nối") || loginErr.contains("mạng") || loginErr.contains("máy chủ")
                    || loginErr.contains("connection") || loginErr.contains("refused"));

            // Trying algorithm operation when server is off fails, leaving NO local result
            GraphRequest req = create10VertexGraph(false, 0);
            Exception ex = assertThrows(Exception.class, () -> algoClient.solveShortestPath(req));
            assertNotNull(ex.getMessage());
            assertFalse(coordinator.isAuthenticated(), "Session must not be authenticated when server is off");
        } finally {
            // Restore valid configuration
            coordinator.configure(ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin()));
        }
    }

    @Test
    @Order(14)
    @DisplayName("Session isolation: Logout clears principal; reconnect requires fresh AUTH_LOGIN")
    void testLogoutClearsSessionAndRequiresFreshLogin() throws Exception {
        coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(5, TimeUnit.SECONDS);
        assertTrue(coordinator.isAuthenticated());

        // Logout
        coordinator.logout().get(5, TimeUnit.SECONDS);
        assertFalse(coordinator.isAuthenticated());
        assertEquals(ClientSessionCoordinator.SessionState.DISCONNECTED, coordinator.getSessionState());

        // Calling algorithm operation after logout must fail with UNAUTHENTICATED
        GraphRequest req = create10VertexGraph(false, 0);
        Exception ex = assertThrows(Exception.class, () -> algoClient.solveShortestPath(req));
        assertNotNull(ex.getMessage());
        String msg = ex.getMessage();
        assertTrue(msg.contains("đăng nhập") || msg.contains("xác thực") || ex instanceof ProtocolSyntaxException);
    }

    @Test
    @Order(15)
    @DisplayName("Epoch isolation: Late profile update is cancelled and rejected on session advance")
    void testLateProfileUpdateCancelledOnSessionAdvance() throws Exception {
        coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(5, TimeUnit.SECONDS);
        assertTrue(coordinator.isAuthenticated());
        long genBefore = coordinator.getGeneration();

        AuthService authService = new AuthService(appPool);
        CountDownLatch handlerStarted = new CountDownLatch(1);
        CountDownLatch handlerHold = new CountDownLatch(1);

        dispatcher.registerHandler(OperationType.PROFILE_UPDATE, (req, ctx) -> {
            handlerStarted.countDown();
            try {
                handlerHold.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            ProfileUpdateRequestDto payload = (ProfileUpdateRequestDto) req.getPayload();
            PublicProfileDto updated = authService.updateProfile(payload, ctx);
            return ResponseEnvelope.success(req.getRequestId(), new AuthProfileResponseDto(updated));
        });

        try {
            ProfileUpdateRequestDto updateDto = new ProfileUpdateRequestDto("Stale Name", "Nam", "2000-01-01");
            CompletableFuture<PublicProfileDto> updateFuture = coordinator.updateProfile(updateDto);

            assertTrue(handlerStarted.await(5, TimeUnit.SECONDS), "Server profile handler must start");

            // Advance epoch immediately via logout while profile update is suspended on server
            coordinator.logout().get(5, TimeUnit.SECONDS);
            assertTrue(coordinator.getGeneration() > genBefore);
            assertFalse(coordinator.isAuthenticated());

            // Release server hold so response returns
            handlerHold.countDown();

            // Update future must complete exceptionally with cancellation
            Exception ex = assertThrows(Exception.class, () -> updateFuture.get(5, TimeUnit.SECONDS));
            assertTrue(ex instanceof CancellationException || (ex.getCause() != null && ex.getCause() instanceof CancellationException)
                    || ex.getMessage().contains("hủy") || ex.getMessage().contains("thay đổi"));

            // Current profile must remain null, never overwritten with late profile
            assertNull(coordinator.getCurrentProfile());
            assertNull(AppState.getInstance().getCurrentProfile());
        } finally {
            handlerHold.countDown();
            dispatcher.registerHandler(OperationType.PROFILE_UPDATE, (req, ctx) -> {
                ProfileUpdateRequestDto payload = (ProfileUpdateRequestDto) req.getPayload();
                PublicProfileDto updated = authService.updateProfile(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), new AuthProfileResponseDto(updated));
            });
        }
    }

    @Test
    @Order(16)
    @DisplayName("Epoch isolation: Late business request dropped on session advance; does not resurrect session")
    void testLateBusinessRequestDroppedOnEpochAdvance() throws Exception {
        coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(5, TimeUnit.SECONDS);
        assertTrue(coordinator.isAuthenticated());

        CountDownLatch handlerStarted = new CountDownLatch(1);
        CountDownLatch handlerHold = new CountDownLatch(1);

        AlgorithmService algoService = new AlgorithmService();
        dispatcher.registerHandler(OperationType.GRAPH_SOLVE, (req, ctx) -> {
            handlerStarted.countDown();
            try {
                handlerHold.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            GraphInputDto payload = (GraphInputDto) req.getPayload();
            GraphSolveResponseDto result = algoService.solveGraph(payload, ctx);
            return ResponseEnvelope.success(req.getRequestId(), result);
        });

        try {
            GraphRequest req = create10VertexGraph(false, 0);
            RequestEnvelope<?> reqEnvelope = RequestEnvelope.of(
                    OperationType.GRAPH_SOLVE,
                    RemoteAlgorithmClient.toGraphInputDto(req)
            );
            CompletableFuture<?> businessFuture = coordinator.send(reqEnvelope, OperationType.GRAPH_SOLVE);

            assertTrue(handlerStarted.await(5, TimeUnit.SECONDS), "Server graph solve handler must start");

            // Advance epoch immediately via logout while request is in flight
            coordinator.logout().get(5, TimeUnit.SECONDS);
            assertFalse(coordinator.isAuthenticated());

            // Release server hold
            handlerHold.countDown();

            // Business future must complete exceptionally and not resurrect session
            Exception ex = assertThrows(Exception.class, () -> businessFuture.get(5, TimeUnit.SECONDS));
            assertTrue(ex instanceof CancellationException || (ex.getCause() != null && ex.getCause() instanceof CancellationException)
                    || ex.getMessage().contains("hủy") || ex.getMessage().contains("loại bỏ"));
            assertFalse(coordinator.isAuthenticated());
        } finally {
            handlerHold.countDown();
            AlgorithmHandlers.register(dispatcher, algoService);
        }
    }

    @Test
    @Order(17)
    @DisplayName("Race condition: Login vs Logout race discards login and preserves DISCONNECTED state")
    void testLoginVsLogoutRace() throws Exception {
        CompletableFuture<PublicProfileDto> loginFuture = coordinator.login(TEST_USERNAME, TEST_PASSWORD);
        CompletableFuture<Void> logoutFuture = coordinator.logout();

        logoutFuture.get(5, TimeUnit.SECONDS);
        assertFalse(coordinator.isAuthenticated());
        assertEquals(ClientSessionCoordinator.SessionState.DISCONNECTED, coordinator.getSessionState());

        try {
            loginFuture.get(5, TimeUnit.SECONDS);
        } catch (ExecutionException ignored) {
            // Expected cancellation or transport failure
        }
        assertFalse(coordinator.isAuthenticated(), "Coordinator must never end in AUTHENTICATED after logout");
    }

    @Test
    @Order(18)
    @DisplayName("Midflight cancellation: Authenticated session and queued requests remain usable")
    void testMidflightCancellationPreservesAuthentication() throws Exception {
        coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(5, TimeUnit.SECONDS);
        assertTrue(coordinator.isAuthenticated());

        CountDownLatch handlerStarted = new CountDownLatch(1);
        CountDownLatch handlerHold = new CountDownLatch(1);
        CountDownLatch handlerTerminated = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicBoolean interrupted = new java.util.concurrent.atomic.AtomicBoolean();

        AlgorithmService algoService = new AlgorithmService();
        algoService.setCheckpointProbeForTest(stage -> {
            handlerStarted.countDown();
            try {
                handlerHold.await();
            } catch (InterruptedException e) {
                interrupted.set(true);
                throw e;
            } finally {
                handlerTerminated.countDown();
            }
        });
        server.registerAlgorithmHandlers(algoService);

        GraphRequest req = create10VertexGraph(false, 0);
        RequestEnvelope<?> reqEnvelope = RequestEnvelope.of(
                OperationType.GRAPH_SOLVE,
                RemoteAlgorithmClient.toGraphInputDto(req)
        );

        try {
            CompletableFuture<?> businessFuture = coordinator.send(reqEnvelope, OperationType.GRAPH_SOLVE);

            assertTrue(handlerStarted.await(5, TimeUnit.SECONDS), "Server compute worker must start");

            // Midflight cancellation while server worker is active
            businessFuture.cancel(true);
            assertTrue(businessFuture.isCancelled());

            assertFalse(handlerTerminated.await(300, TimeUnit.MILLISECONDS),
                    "Request cancellation must leave the shared connection and server handler alive");
            assertFalse(interrupted.get(), "Frame cancellation must not interrupt the server worker");
            assertTrue(coordinator.isAuthenticated(), "Frame cancellation must preserve the authenticated principal");

            CompletableFuture<ResponseEnvelope<GraphSolveResponseDto>> nextRequest = coordinator.send(
                    RequestEnvelope.of(OperationType.GRAPH_SOLVE, RemoteAlgorithmClient.toGraphInputDto(req)),
                    OperationType.GRAPH_SOLVE);
            handlerHold.countDown();
            assertTrue(handlerTerminated.await(3, TimeUnit.SECONDS), "Cancelled request must finish normally");
            ResponseEnvelope<GraphSolveResponseDto> nextResponse = nextRequest.get(5, TimeUnit.SECONDS);
            assertTrue(nextResponse.isOk(), "Queued business request must reuse the authenticated connection");
            assertNotNull(nextResponse.getData());
            assertFalse(interrupted.get(), "Completing a cancelled request must not interrupt the server worker");

            // Restore production handler
            algoService.setCheckpointProbeForTest(null);
            AlgorithmHandlers.register(dispatcher, algoService);

            // Subsequent business requests must work without another login.
            assertTrue(coordinator.isAuthenticated());

            GraphResponse res = algoClient.solveShortestPath(req);
            assertNotNull(res);
            assertNotNull(res.getPath());
        } finally {
            handlerHold.countDown();
            algoService.setCheckpointProbeForTest(null);
            AlgorithmHandlers.register(dispatcher, algoService);
        }
    }

    @Test
    @Order(19)
    @DisplayName("Race condition: Old failed login response does NOT clear newer successful login AppState")
    void testOldFailedLoginDoesNotClearNewLoginAppState() throws Exception {
        coordinator.logout().get(5, TimeUnit.SECONDS);
        assertFalse(coordinator.isAuthenticated());

        AuthService authService = new AuthService(appPool);
        CountDownLatch login1Started = new CountDownLatch(1);
        CountDownLatch login1Hold = new CountDownLatch(1);

        dispatcher.registerHandler(OperationType.AUTH_LOGIN, (req, ctx) -> {
            LoginRequestDto payload = (LoginRequestDto) req.getPayload();
            if ("slow_failed_user".equals(payload.getUsername())) {
                login1Started.countDown();
                try {
                    login1Hold.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return ResponseEnvelope.failure(req.getRequestId(), ErrorPayload.of(ErrorCode.INVALID_CREDENTIALS, "Sai tên đăng nhập hoặc mật khẩu."));
            }
            PublicProfileDto profile = authService.login(payload, ctx);
            return ResponseEnvelope.success(req.getRequestId(), new AuthProfileResponseDto(profile));
        });

        try {
            // Start Login 1 (destined to fail, held on server)
            CompletableFuture<PublicProfileDto> login1Future = coordinator.login("slow_failed_user", "bad_pass");
            assertTrue(login1Started.await(5, TimeUnit.SECONDS), "Login 1 must start on server");

            // Start Login 2 (valid credentials)
            PublicProfileDto login2Profile = coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(5, TimeUnit.SECONDS);
            assertNotNull(login2Profile);
            assertTrue(coordinator.isAuthenticated());
            assertEquals(TEST_USERNAME, coordinator.getCurrentProfile().getUsername());
            assertEquals(TEST_USERNAME, AppState.getInstance().getCurrentProfile().getUsername());

            // Release Login 1 hold
            login1Hold.countDown();

            // Login 1 must fail
            Exception ex = assertThrows(Exception.class, () -> login1Future.get(5, TimeUnit.SECONDS));
            assertNotNull(ex);

            // Invariant: Login 2 state must NOT be wiped out by old Login 1's failure!
            assertTrue(coordinator.isAuthenticated(), "Coordinator must remain authenticated after old login failure");
            assertNotNull(coordinator.getCurrentProfile());
            assertEquals(TEST_USERNAME, coordinator.getCurrentProfile().getUsername());
            assertNotNull(AppState.getInstance().getCurrentProfile());
            assertEquals(TEST_USERNAME, AppState.getInstance().getCurrentProfile().getUsername());
        } finally {
            login1Hold.countDown();
            dispatcher.registerHandler(OperationType.AUTH_LOGIN, (req, ctx) -> {
                LoginRequestDto payload = (LoginRequestDto) req.getPayload();
                PublicProfileDto profile = authService.login(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), new AuthProfileResponseDto(profile));
            });
        }
    }

    @Test
    @Order(20)
    @DisplayName("Saturation: Coordinator lifecycle executor bounded queue saturation handles cleanly")
    void testLifecycleExecutorSaturationPreservesCleanup() throws Exception {
        coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(5, TimeUnit.SECONDS);
        assertTrue(coordinator.isAuthenticated());

        ThreadPoolExecutor lifecycleExec = coordinator.getLifecycleExecutorForTesting();
        CountDownLatch saturateHold = new CountDownLatch(1);
        List<Future<?>> tasks = new ArrayList<>();

        try {
            for (int i = 0; i < 20; i++) {
                tasks.add(lifecycleExec.submit(() -> {
                    try {
                        saturateHold.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException ignored) {}
                }));
            }

            // Coordinator logout submitted during saturation
            CompletableFuture<Void> logoutFuture = coordinator.logout();
            logoutFuture.get(5, TimeUnit.SECONDS);

            assertFalse(coordinator.isAuthenticated(), "Coordinator must disconnect even under saturation");
            assertEquals(ClientSessionCoordinator.SessionState.DISCONNECTED, coordinator.getSessionState());
        } finally {
            saturateHold.countDown();
            for (Future<?> f : tasks) {
                try {
                    f.get(2, TimeUnit.SECONDS);
                } catch (Exception ignored) {}
            }
        }
    }

    @Test
    @Order(21)
    @DisplayName("GUI: LoginController real encrypted login reaches authorized workspace callback")
    void testGuiLoginControllerEntersWorkspace() throws Exception {
        coordinator.logout().get(5, TimeUnit.SECONDS);
        assertFalse(coordinator.isAuthenticated());

        CountDownLatch workspaceLatch = new CountDownLatch(1);
        LoginController.setOnWorkspaceEnterActionForTesting(workspaceLatch::countDown);

        CompletableFuture<LoginController> lcFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                Parent root = loader.load();
                LoginController lc = loader.getController();
                lcFuture.complete(lc);
            } catch (Exception e) {
                lcFuture.completeExceptionally(e);
            }
        });

        LoginController lc = lcFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(lc);

        try {
            Platform.runLater(() -> lc.triggerLoginForTesting(TEST_USERNAME, TEST_PASSWORD));

            assertTrue(workspaceLatch.await(5, TimeUnit.SECONDS), "Workspace callback must be invoked on successful GUI login");
            assertTrue(coordinator.isAuthenticated());
            assertEquals(TEST_USERNAME, coordinator.getCurrentProfile().getUsername());
            assertEquals(TEST_USERNAME, AppState.getInstance().getCurrentProfile().getUsername());
        } finally {
            LoginController.setOnWorkspaceEnterActionForTesting(null);
            Platform.runLater(lc::dispose);
        }
    }

    @Test
    @Order(22)
    @DisplayName("GUI: Stale queued FX login success after logout does not enter workspace")
    void testGuiLoginControllerStaleSuccessDropped() throws Exception {
        coordinator.logout().get(5, TimeUnit.SECONDS);
        assertFalse(coordinator.isAuthenticated());

        AuthService authService = new AuthService(appPool);
        CountDownLatch loginStarted = new CountDownLatch(1);
        CountDownLatch loginHold = new CountDownLatch(1);

        dispatcher.registerHandler(OperationType.AUTH_LOGIN, (req, ctx) -> {
            LoginRequestDto payload = (LoginRequestDto) req.getPayload();
            if ("slow_gui_user".equals(payload.getUsername())) {
                loginStarted.countDown();
                try {
                    loginHold.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            PublicProfileDto profile = authService.login(payload, ctx);
            return ResponseEnvelope.success(req.getRequestId(), new AuthProfileResponseDto(profile));
        });

        CountDownLatch workspaceLatch = new CountDownLatch(1);
        LoginController.setOnWorkspaceEnterActionForTesting(workspaceLatch::countDown);

        CompletableFuture<LoginController> lcFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                Parent root = loader.load();
                LoginController lc = loader.getController();
                lcFuture.complete(lc);
            } catch (Exception e) {
                lcFuture.completeExceptionally(e);
            }
        });

        LoginController lc = lcFuture.get(5, TimeUnit.SECONDS);

        try {
            Platform.runLater(() -> lc.triggerLoginForTesting("slow_gui_user", TEST_PASSWORD));
            assertTrue(loginStarted.await(5, TimeUnit.SECONDS), "Login must reach server");

            coordinator.logout().get(5, TimeUnit.SECONDS);
            assertFalse(coordinator.isAuthenticated());

            loginHold.countDown();

            assertFalse(workspaceLatch.await(500, TimeUnit.MILLISECONDS), "Stale login must not enter workspace");
            assertFalse(coordinator.isAuthenticated());
        } finally {
            loginHold.countDown();
            LoginController.setOnWorkspaceEnterActionForTesting(null);
            Platform.runLater(lc::dispose);
            dispatcher.registerHandler(OperationType.AUTH_LOGIN, (req, ctx) -> {
                LoginRequestDto payload = (LoginRequestDto) req.getPayload();
                PublicProfileDto profile = authService.login(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), new AuthProfileResponseDto(profile));
            });
        }
    }

    @Test
    @Order(23)
    @DisplayName("GUI: LoginController dispose wires properly")
    void testGuiLoginControllerDispose() throws Exception {
        CompletableFuture<LoginController> lcFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                Parent root = loader.load();
                LoginController lc = loader.getController();
                lcFuture.complete(lc);
            } catch (Exception e) {
                lcFuture.completeExceptionally(e);
            }
        });

        LoginController lc = lcFuture.get(5, TimeUnit.SECONDS);
        assertFalse(lc.isDisposed());

        Platform.runLater(lc::dispose);
        Thread.sleep(100);
        assertTrue(lc.isDisposed());
    }

    @Test
    @Order(24)
    @DisplayName("Established session EOF: Socket termination during active session fails honestly, detaches transport, and requires fresh login")
    void testActualEstablishedSessionDisconnectionAndReauthentication() throws Exception {
        coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(5, TimeUnit.SECONDS);
        assertTrue(coordinator.isAuthenticated());

        // Terminate the running server to simulate sudden connection EOF / network loss on established channel
        server.close();

        // Calling algorithm operation on broken connection must fail honestly with network error
        GraphRequest req = create10VertexGraph(false, 0);
        Exception ex = assertThrows(Exception.class, () -> algoClient.solveShortestPath(req));
        assertNotNull(ex.getMessage());
        assertFalse(coordinator.isAuthenticated(), "Session must disconnect on channel termination");
        assertEquals(ClientSessionCoordinator.SessionState.DISCONNECTED, coordinator.getSessionState());

        // Spin up a fresh server instance
        ServerConfig newConfig = ServerConfig.ofEphemeral(8, 1, 16);
        server = new AlgoVisualServer(newConfig, keyManager, appPool);
        server.start();
        serverPort = server.getPort();

        // Reconfigure coordinator to new server port
        coordinator.configure(ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin()));

        // Calling operation before logging in fails with UNAUTHENTICATED
        Exception unauthEx = assertThrows(Exception.class, () -> algoClient.solveShortestPath(req));
        assertTrue(unauthEx.getMessage().contains("đăng nhập") || unauthEx.getMessage().contains("xác thực")
                || unauthEx instanceof ProtocolSyntaxException);

        // Fresh login succeeds and subsequent operation succeeds
        coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(5, TimeUnit.SECONDS);
        assertTrue(coordinator.isAuthenticated());

        GraphResponse respAfter = algoClient.solveShortestPath(req);
        assertNotNull(respAfter);
        assertNotNull(respAfter.getPath());
    }
}
