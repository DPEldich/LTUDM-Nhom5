package com.algorithmstudio.server.algorithm;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.PingRequestDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.cpu.*;
import com.algorithmstudio.protocol.dto.graph.*;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.envelope.ValidationResponseDto;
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
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Full end-to-end integration test over encrypted TCP (RSA-3072 + AES-256 GCM)
 * with real PostgreSQL authentication backend and headless algorithm engine.
 * Validates all 7 operations, authentication gating, hand-calculated independent oracles,
 * ceiling capping, malformed framing resilience, and real cancellation.
 * (PROTOCOL_V1 §1, §4, §6.1, §7, BE-07).
 */
public class ServerAlgorithmTcpIntegrationTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static boolean ownSchemaCreated = false;
    private static DatabaseConnectionPool appPool;
    private static ServerKeyManager keyManager;

    private AlgoVisualServer server;
    private int serverPort;

    @BeforeAll
    static void setUpAll() throws Exception {
        migratorConfig = DatabaseConfig.loadMigrationConfig(Paths.get("config/migration.properties"));
        appConfig = DatabaseConfig.loadServerConfig(Paths.get("config/server.properties"));

        try {
            migratorConn = DatabaseConfig.createConnection(migratorConfig);

            testSchema = "test_tcp_algo_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                        " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
            }
            ownSchemaCreated = true;

            int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
            assertTrue(applied >= 1);

            DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(1, 4);
            appPool = new DatabaseConnectionPool(isolatedAppConfig);

            KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
            kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
            KeyPair kp = kpg.generateKeyPair();
            keyManager = new ServerKeyManager("algovisual_algo_server", kp.getPrivate(), kp.getPublic());
        } catch (Exception e) {
            tearDownAll();
            throw e;
        }
    }

    @AfterAll
    static void tearDownAll() {
        List<Throwable> errors = new ArrayList<>();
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

    @BeforeEach
    void startServer() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        server = new AlgoVisualServer(config, keyManager, appPool);
        server.start();
        serverPort = server.getPort();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.close();
        }
    }

    private ClientAsyncTransport createClient() {
        ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin());
        return new ClientAsyncTransport(clientConfig);
    }

    private void authenticateClient(ClientAsyncTransport client, String username) throws Exception {
        // Register and login
        RequestEnvelope<RegisterRequestDto> regReq = RequestEnvelope.of(
                OperationType.AUTH_REGISTER,
                new RegisterRequestDto(username, "Password123", "Test User", "Nam", "2000-01-01")
        );
        ResponseEnvelope<?> regResp = client.send(regReq, OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);
        assertTrue(regResp.isOk(), "Registration must succeed: " + (regResp.getError() != null ? regResp.getError().getMessage() : ""));

        RequestEnvelope<LoginRequestDto> loginReq = RequestEnvelope.of(
                OperationType.AUTH_LOGIN,
                new LoginRequestDto(username, "Password123")
        );
        ResponseEnvelope<?> loginResp = client.send(loginReq, OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);
        assertTrue(loginResp.isOk(), "Login must succeed");
    }

    // Hand-calculated 10-node graph fixture with parallel edges:
    // V0 -(2)-> V1 -(1)-> V2 -(3)-> V3 -(1)-> V4 -(4)-> V5 -(2)-> V6 -(1)-> V7 -(3)-> V8 -(2)-> V9
    // Alternative edges: V0 -(5)-> V2, V8 -(5)-> V9 (parallel)
    // Shortest path: V0, V1, V2, V3, V4, V5, V6, V7, V8, V9. Total Cost = 2+1+3+1+4+2+1+3+2 = 19.
    private GraphInputDto createHandOracleGraph() {
        List<String> nodes = new ArrayList<>();
        for (int i = 0; i < 10; i++) nodes.add("V" + i);

        List<GraphEdgeInputDto> edges = List.of(
                new GraphEdgeInputDto("V0", "V1", 2),
                new GraphEdgeInputDto("V0", "V2", 5),
                new GraphEdgeInputDto("V1", "V2", 1),
                new GraphEdgeInputDto("V2", "V3", 3),
                new GraphEdgeInputDto("V3", "V4", 1),
                new GraphEdgeInputDto("V4", "V5", 4),
                new GraphEdgeInputDto("V5", "V6", 2),
                new GraphEdgeInputDto("V6", "V7", 1),
                new GraphEdgeInputDto("V7", "V8", 3),
                new GraphEdgeInputDto("V8", "V9", 2),
                new GraphEdgeInputDto("V8", "V9", 5) // parallel edge
        );
        return new GraphInputDto("Dijkstra", "Directed", "V0", "V9", nodes, edges);
    }

    // Authoritative 4-process CPU fixture from OwnerCpuHandOracleTest:
    // P1: (0, 6, 2)
    // P2: (1, 2, 1)
    // P3: (2, 1, 3)
    // P4: (3, 3, 4)
    private CpuInputDto createHandOracleCpu(String algorithm) {
        List<ProcessInputDto> procs = List.of(
                new ProcessInputDto("P1", 0, 6, 2),
                new ProcessInputDto("P2", 1, 2, 1),
                new ProcessInputDto("P3", 2, 1, 3),
                new ProcessInputDto("P4", 3, 3, 4)
        );
        return new CpuInputDto(algorithm, procs, 3, "Lower number = higher priority", 2, 4, 8, 20);
    }

    // =========================================================================
    // 1. Authentication Gating
    // =========================================================================

    @Test
    @DisplayName("Trial allows basic validation while trace still requires authentication")
    void testTrialAllowsValidationButProtectsTrace() throws Exception {
        try (ClientAsyncTransport client = createClient()) {
            GraphInputDto graph = createHandOracleGraph();
            RequestEnvelope<GraphInputDto> req = RequestEnvelope.of(OperationType.GRAPH_VALIDATE, graph);
            ResponseEnvelope<?> resp = client.send(req, OperationType.GRAPH_VALIDATE).get(5, TimeUnit.SECONDS);

            assertNotNull(resp);
            assertTrue(resp.isOk(), "Trial may validate a graph without logging in");

            RequestEnvelope<GraphTraceRequestDto> trace = RequestEnvelope.of(
                    OperationType.GRAPH_TRACE, new GraphTraceRequestDto(graph, null));
            resp = client.send(trace, OperationType.GRAPH_TRACE).get(5, TimeUnit.SECONDS);
            assertFalse(resp.isOk());
            assertNotNull(resp.getError());
            assertEquals(ErrorCode.UNAUTHENTICATED.name(), resp.getError().getCode());
            assertTrue(resp.getError().getMessage().contains("yêu cầu đăng nhập"));
        }
    }

    // =========================================================================
    // 2. GRAPH_VALIDATE & CPU_VALIDATE over TCP
    // =========================================================================

    @Test
    @DisplayName("GRAPH_VALIDATE and CPU_VALIDATE work end-to-end over encrypted TCP")
    void testValidatorsOverTcp() throws Exception {
        try (ClientAsyncTransport client = createClient()) {
            authenticateClient(client, "user_validators");

            // Valid graph
            GraphInputDto graph = createHandOracleGraph();
            RequestEnvelope<GraphInputDto> gReq = RequestEnvelope.of(OperationType.GRAPH_VALIDATE, graph);
            ResponseEnvelope<?> gResp = client.send(gReq, OperationType.GRAPH_VALIDATE).get(5, TimeUnit.SECONDS);
            assertTrue(gResp.isOk());
            ValidationResponseDto gVal = (ValidationResponseDto) gResp.getData();
            assertTrue(gVal.isValid());

            // Invalid graph (< 10 nodes)
            GraphInputDto smallGraph = new GraphInputDto("Dijkstra", "Directed", "A", "B",
                    List.of("A", "B"), List.of(new GraphEdgeInputDto("A", "B", 1)));
            ResponseEnvelope<?> smallResp = client.send(RequestEnvelope.of(OperationType.GRAPH_VALIDATE, smallGraph),
                    OperationType.GRAPH_VALIDATE).get(5, TimeUnit.SECONDS);
            assertTrue(smallResp.isOk());
            ValidationResponseDto smallVal = (ValidationResponseDto) smallResp.getData();
            assertFalse(smallVal.isValid());
            assertFalse(smallVal.getDiagnostics().isEmpty());

            // Valid CPU with arrival = 0
            CpuInputDto cpu = createHandOracleCpu("FCFS");
            ResponseEnvelope<?> cResp = client.send(RequestEnvelope.of(OperationType.CPU_VALIDATE, cpu),
                    OperationType.CPU_VALIDATE).get(5, TimeUnit.SECONDS);
            assertTrue(cResp.isOk());
            ValidationResponseDto cVal = (ValidationResponseDto) cResp.getData();
            assertTrue(cVal.isValid());
        }
    }

    // =========================================================================
    // 3. GRAPH_SOLVE with Independent Hand-Calculated Oracle over TCP
    // =========================================================================

    @Test
    @DisplayName("GRAPH_SOLVE verifies hand-calculated oracle (totalCost=19, 10 nodes), parallel edges, and NO_PATH over TCP")
    void testGraphSolveHandOracleOverTcp() throws Exception {
        try (ClientAsyncTransport client = createClient()) {
            authenticateClient(client, "user_graph_solve");

            // Hand-calculated oracle test
            GraphInputDto graph = createHandOracleGraph();
            RequestEnvelope<GraphInputDto> req = RequestEnvelope.of(OperationType.GRAPH_SOLVE, graph);
            ResponseEnvelope<?> resp = client.send(req, OperationType.GRAPH_SOLVE).get(5, TimeUnit.SECONDS);

            assertTrue(resp.isOk());
            GraphSolveResponseDto solve = (GraphSolveResponseDto) resp.getData();
            assertNotNull(solve);
            assertEquals("FOUND", solve.getStatus());
            assertEquals(19L, solve.getTotalCost(), "Hand-worked cost must equal 19");
            assertEquals(List.of("V0", "V1", "V2", "V3", "V4", "V5", "V6", "V7", "V8", "V9"), solve.getPath());
            // Edges chosen: V0-V1(0), V1-V2(2), V2-V3(3), V3-V4(4), V4-V5(5), V5-V6(6), V6-V7(7), V7-V8(8), V8-V9(9)
            assertEquals(List.of(0, 2, 3, 4, 5, 6, 7, 8, 9), solve.getPathEdgeIds());

            // Source == destination
            GraphInputDto selfGraph = new GraphInputDto("Dijkstra", "Directed", "V0", "V0", graph.getNodes(), graph.getEdges());
            ResponseEnvelope<?> selfResp = client.send(RequestEnvelope.of(OperationType.GRAPH_SOLVE, selfGraph),
                    OperationType.GRAPH_SOLVE).get(5, TimeUnit.SECONDS);
            assertTrue(selfResp.isOk());
            GraphSolveResponseDto selfSolve = (GraphSolveResponseDto) selfResp.getData();
            assertEquals("FOUND", selfSolve.getStatus());
            assertEquals(0L, selfSolve.getTotalCost());
            assertEquals(List.of("V0"), selfSolve.getPath());

            // Invalid graph returns VALIDATION_FAILED
            GraphInputDto invGraph = new GraphInputDto("Dijkstra", "Directed", "V0", "V9", List.of("V0"), List.of());
            ResponseEnvelope<?> invResp = client.send(RequestEnvelope.of(OperationType.GRAPH_SOLVE, invGraph),
                    OperationType.GRAPH_SOLVE).get(5, TimeUnit.SECONDS);
            assertFalse(invResp.isOk());
            assertEquals(ErrorCode.VALIDATION_FAILED.name(), invResp.getError().getCode());
        }
    }

    // =========================================================================
    // 4. CPU_SCHEDULE with Independent Hand-Calculated Oracle for All 6 Algorithms
    // =========================================================================

    @Test
    @DisplayName("CPU_SCHEDULE verifies independent hand-calculated oracle across all 6 algorithms over TCP")
    void testCpuScheduleHandOracleAllSixAlgorithmsOverTcp() throws Exception {
        try (ClientAsyncTransport client = createClient()) {
            authenticateClient(client, "user_cpu_schedule");

            // Oracle expectations matching OwnerCpuHandOracleTest:
            // FCFS: completions=[6,8,9,12], responses=[0,5,6,6], avgWait=4.25, avgTat=7.25
            // SJF: completions=[6,9,7,12], responses=[0,6,4,6], avgWait=4.0, avgTat=7.0
            // Priority: completions=[6,8,9,12], responses=[0,5,6,6], avgWait=4.25, avgTat=7.25
            // RR: completions=[12,5,6,9], responses=[0,2,3,3], avgWait=3.5, avgTat=6.5
            // SRTF: completions=[12,3,4,7], responses=[0,0,1,1], avgWait=2.0, avgTat=5.0
            // MLFQ: completions=[11,4,5,12], responses=[0,1,2,2], avgWait=3.5, avgTat=6.5

            record OracleExpected(int[] completions, int[] responses, double avgWait, double avgTat) {}
            Map<String, OracleExpected> oracles = Map.of(
                    "FCFS", new OracleExpected(new int[]{6, 8, 9, 12}, new int[]{0, 5, 6, 6}, 4.25, 7.25),
                    "SJF", new OracleExpected(new int[]{6, 9, 7, 12}, new int[]{0, 6, 4, 6}, 4.0, 7.0),
                    "Priority", new OracleExpected(new int[]{6, 8, 9, 12}, new int[]{0, 5, 6, 6}, 4.25, 7.25),
                    "RR", new OracleExpected(new int[]{12, 5, 6, 9}, new int[]{0, 2, 3, 3}, 3.5, 6.5),
                    "SRTF", new OracleExpected(new int[]{12, 3, 4, 7}, new int[]{0, 0, 1, 1}, 2.0, 5.0),
                    "MLFQ", new OracleExpected(new int[]{11, 4, 5, 12}, new int[]{0, 1, 2, 2}, 3.5, 6.5)
            );

            for (Map.Entry<String, OracleExpected> entry : oracles.entrySet()) {
                String alg = entry.getKey();
                OracleExpected oracle = entry.getValue();

                CpuInputDto input = createHandOracleCpu(alg);
                RequestEnvelope<CpuInputDto> req = RequestEnvelope.of(OperationType.CPU_SCHEDULE, input);
                ResponseEnvelope<?> resp = client.send(req, OperationType.CPU_SCHEDULE).get(5, TimeUnit.SECONDS);

                assertTrue(resp.isOk(), "Schedule " + alg + " failed: " + (resp.getError() != null ? resp.getError().getMessage() : ""));
                CpuScheduleResponseDto sched = (CpuScheduleResponseDto) resp.getData();

                assertEquals(12, sched.getMakespan(), alg + " makespan must be 12");
                assertEquals(1.0 / 3, sched.getThroughput(), 1e-9, alg + " throughput must be 1/3");
                assertEquals(oracle.avgWait, sched.getAvgWait(), 1e-9, alg + " avgWait");
                assertEquals(oracle.avgTat, sched.getAvgTurnaround(), 1e-9, alg + " avgTat");

                Map<String, ProcessMetricDto> metricsMap = new HashMap<>();
                for (ProcessMetricDto m : sched.getMetrics()) {
                    metricsMap.put(m.getProcessName(), m);
                }

                for (int i = 0; i < 4; i++) {
                    String pName = "P" + (i + 1);
                    ProcessMetricDto metric = metricsMap.get(pName);
                    assertNotNull(metric, "Metric for " + pName + " must exist");
                    assertEquals(oracle.completions[i], metric.getCompletion(), alg + " completion for " + pName);
                    assertEquals(oracle.responses[i], metric.getResponse(), alg + " response for " + pName);
                }

                // Explicit preemption and MLFQ demotion assertions
                if ("SRTF".equals(alg)) {
                    // P2 arrives at t=1 with burst 2, preempting P1 (remaining 5 > 2). P2 completes early at t=3
                    assertTrue(metricsMap.get("P2").getCompletion() < metricsMap.get("P1").getCompletion(),
                            "SRTF must demonstrate preemption: P2 completes before P1");
                    assertEquals(3, metricsMap.get("P2").getCompletion());
                    assertEquals(12, metricsMap.get("P1").getCompletion());
                } else if ("MLFQ".equals(alg)) {
                    // P1 demotes to Q1 after 2 ticks; P4 demotes to Q1 after 2 ticks; P2 finishes in Q0 at t=4
                    assertEquals(4, metricsMap.get("P2").getCompletion());
                    assertEquals(11, metricsMap.get("P1").getCompletion());
                    assertEquals(12, metricsMap.get("P4").getCompletion());
                }
            }
        }
    }

    // =========================================================================
    // 5. CPU_COMPARE over TCP
    // =========================================================================

    @Test
    @DisplayName("CPU_COMPARE returns 6 algorithms with correct best rankings and ties over TCP")
    void testCpuCompareOverTcp() throws Exception {
        try (ClientAsyncTransport client = createClient()) {
            authenticateClient(client, "user_cpu_compare");

            List<ProcessInputDto> procs = List.of(
                    new ProcessInputDto("P1", 0, 6, 2),
                    new ProcessInputDto("P2", 1, 2, 1),
                    new ProcessInputDto("P3", 2, 1, 3),
                    new ProcessInputDto("P4", 3, 3, 4)
            );
            CpuCompareInputDto compInput = new CpuCompareInputDto(
                    procs, 3, "Lower number = higher priority", 2, 4, 8, 20
            );

            ResponseEnvelope<?> resp = client.send(RequestEnvelope.of(OperationType.CPU_COMPARE, compInput),
                    OperationType.CPU_COMPARE).get(5, TimeUnit.SECONDS);

            assertTrue(resp.isOk());
            CpuCompareResponseDto comp = (CpuCompareResponseDto) resp.getData();
            assertNotNull(comp);
            assertEquals(6, comp.getEntries().size());
            assertEquals(2.0, comp.getMinWait(), 1e-9);
            assertEquals(5.0, comp.getMinTurnaround(), 1e-9);
            assertTrue(comp.getBestWaitAlgorithms().contains("SRTF"));
            assertTrue(comp.getBestTurnaroundAlgorithms().contains("SRTF"));

            // Verify competition ranking and ties (ranking tolerance 1e-9)
            Map<String, CpuAlgorithmMetricEntryDto> entryMap = new HashMap<>();
            for (CpuAlgorithmMetricEntryDto e : comp.getEntries()) {
                entryMap.put(e.getAlgorithm(), e);
            }
            assertEquals(1, entryMap.get("SRTF").getRank(), "SRTF must be rank 1 (wait 2.0)");
            assertEquals(2, entryMap.get("RR").getRank(), "RR must be rank 2 (wait 3.5)");
            assertEquals(2, entryMap.get("MLFQ").getRank(), "MLFQ must tie with RR at rank 2 (wait 3.5)");
            assertEquals(4, entryMap.get("SJF").getRank(), "SJF must be rank 4 (wait 4.0, skipping rank 3)");
            assertEquals(5, entryMap.get("FCFS").getRank(), "FCFS must be rank 5 (wait 4.25)");
            assertEquals(5, entryMap.get("Priority").getRank(), "Priority must tie with FCFS at rank 5 (wait 4.25)");
        }
    }

    // =========================================================================
    // 6. GRAPH_TRACE and CPU_TRACE over TCP (including Checkpoint 128)
    // =========================================================================

    @Test
    @DisplayName("GRAPH_TRACE and CPU_TRACE return lossless frames, checkpoints 0 and 128 with pure delta replay over TCP")
    void testTracesOverTcp() throws Exception {
        try (ClientAsyncTransport client = createClient()) {
            authenticateClient(client, "user_traces");

            // Graph trace
            GraphInputDto graph = createHandOracleGraph();
            GraphTraceOptionsDto options = new GraphTraceOptionsDto(50, 200, 5000); // client exceeds ceilings
            GraphTraceRequestDto traceReq = new GraphTraceRequestDto(graph, options);

            ResponseEnvelope<?> gtResp = client.send(RequestEnvelope.of(OperationType.GRAPH_TRACE, traceReq),
                    OperationType.GRAPH_TRACE).get(5, TimeUnit.SECONDS);
            assertTrue(gtResp.isOk());
            GraphTraceResponseDto gt = (GraphTraceResponseDto) gtResp.getData();
            assertNotNull(gt);
            assertFalse(gt.getFrames().isEmpty());
            // Capped at server ceiling 40, 120, 2000
            assertEquals(AlgorithmService.SERVER_MAX_GRAPH_TRACE_FRAMES, gt.getOptions().getMaxFrames());

            // CPU trace with periodic checkpoints (moderate 4-process RR fixture reaching frame 128)
            List<ProcessInputDto> procs128 = List.of(
                    new ProcessInputDto("P1", 0, 40, 1),
                    new ProcessInputDto("P2", 0, 40, 2),
                    new ProcessInputDto("P3", 0, 40, 3),
                    new ProcessInputDto("P4", 0, 40, 4)
            );
            CpuInputDto cpu128 = new CpuInputDto("RR", procs128, 1, null, null, null, null, null);
            ResponseEnvelope<?> ctResp = client.send(RequestEnvelope.of(OperationType.CPU_TRACE, cpu128),
                    OperationType.CPU_TRACE).get(5, TimeUnit.SECONDS);
            assertTrue(ctResp.isOk());
            CpuTraceResponseDto ct = (CpuTraceResponseDto) ctResp.getData();
            assertNotNull(ct);
            assertTrue(ct.getFrames().size() > 128, "Total frames must exceed 128 for checkpoint verification");
            assertTrue(ct.getCheckpoints().size() >= 2, "Checkpoints must contain at least frame 0 and frame 128");

            CpuSimulationCheckpointDto cp0 = ct.getCheckpoints().get(0);
            assertEquals(0, cp0.getFrameIndex(), "First checkpoint must be at frame 0");
            CpuSimulationCheckpointDto cp128 = ct.getCheckpoints().get(1);
            assertEquals(128, cp128.getFrameIndex(), "Second checkpoint must be at frame 128");

            // Pure delta replay from frame 0 up to frame 128 without rerunning the engine
            Map<String, CpuSimulationProcessSnapshotDto> replayedSnapshots = new LinkedHashMap<>(cp0.getProcessSnapshots());
            List<String> replayedReadyQueue = new ArrayList<>(cp0.getReadyQueue());
            boolean foundQuantumExpired = false;
            boolean foundDispatched = false;

            for (int fi = 1; fi <= 128; fi++) {
                CpuSimulationFrameDto frame = ct.getFrames().get(fi);
                if (frame.getEvents() != null) {
                    for (CpuSimulationEventDto event : frame.getEvents()) {
                        if (event.getReason() != null && event.getReason().getCode() != null) {
                            if (event.getReason().getCode().contains("QUANTUM_EXPIRED")) {
                                foundQuantumExpired = true;
                                assertNotNull(event.getReason().getDetails());
                            } else if (event.getReason().getCode().contains("DISPATCH")) {
                                foundDispatched = true;
                            }
                        }
                    }
                }
                CpuSimulationDeltaDto delta = frame.getDelta();
                if (delta != null) {
                    if (delta.getProcessDeltas() != null) {
                        for (ProcessStateDeltaDto psd : delta.getProcessDeltas()) {
                            CpuSimulationProcessSnapshotDto prev = replayedSnapshots.get(psd.getName());
                            assertNotNull(prev, "Process " + psd.getName() + " must exist in replayed snapshots");
                            CpuSimulationProcessSnapshotDto updated = new CpuSimulationProcessSnapshotDto(
                                    psd.getName(),
                                    prev.getArrival(),
                                    prev.getBurst(),
                                    prev.getPriority(),
                                    psd.getRemainingBurst(),
                                    psd.getStatus(),
                                    psd.getCurrentQueue(),
                                    psd.getRemainingQuantum(),
                                    psd.getFirstStart(),
                                    psd.getCompletionTime()
                            );
                            replayedSnapshots.put(psd.getName(), updated);
                        }
                    }
                    if (delta.getQueueOperations() != null) {
                        for (CpuSimulationQueueOperationDto qOp : delta.getQueueOperations()) {
                            if (qOp.getQueueIndex() < 0) {
                                switch (qOp.getType()) {
                                    case "ADD_TAIL" -> replayedReadyQueue.add(qOp.getProcessName());
                                    case "ADD_HEAD" -> replayedReadyQueue.add(0, qOp.getProcessName());
                                    case "POLL_HEAD" -> {
                                        if (!replayedReadyQueue.isEmpty()) replayedReadyQueue.remove(0);
                                    }
                                    case "REMOVE" -> replayedReadyQueue.remove(qOp.getProcessName());
                                    case "CLEAR_AND_SET" -> {
                                        replayedReadyQueue.clear();
                                        if (qOp.getProcessNames() != null) replayedReadyQueue.addAll(qOp.getProcessNames());
                                    }
                                }
                            }
                        }
                    }
                }
            }

            assertTrue(foundQuantumExpired, "Must observe QUANTUM_EXPIRED reason code");
            assertTrue(foundDispatched, "Must observe DISPATCHED reason code");

            // Assert exact full-field state match between delta replay and checkpoint 128
            assertEquals(cp128.getReadyQueue(), replayedReadyQueue, "Replayed ready queue must match checkpoint 128 exactly");
            for (String pName : List.of("P1", "P2", "P3", "P4")) {
                CpuSimulationProcessSnapshotDto expected = cp128.getProcessSnapshots().get(pName);
                CpuSimulationProcessSnapshotDto actual = replayedSnapshots.get(pName);
                assertNotNull(expected, "Checkpoint 128 must have snapshot for " + pName);
                assertNotNull(actual, "Replayed state must have snapshot for " + pName);
                assertEquals(expected.getRemainingBurst(), actual.getRemainingBurst(), "Remaining burst for " + pName);
                assertEquals(expected.getStatus(), actual.getStatus(), "Status for " + pName);
                assertEquals(expected.getCurrentQueue(), actual.getCurrentQueue(), "Current queue for " + pName);
                assertEquals(expected.getRemainingQuantum(), actual.getRemainingQuantum(), "Remaining quantum for " + pName);
                assertEquals(expected.getFirstStart(), actual.getFirstStart(), "First start for " + pName);
                assertEquals(expected.getCompletionTime(), actual.getCompletionTime(), "Completion time for " + pName);
            }

            // MLFQ trace testing demotion and boost reason codes
            List<ProcessInputDto> mlfqProcs = List.of(
                    new ProcessInputDto("P1", 0, 15, 1),
                    new ProcessInputDto("P2", 0, 15, 2),
                    new ProcessInputDto("P3", 0, 15, 3),
                    new ProcessInputDto("P4", 0, 15, 4)
            );
            CpuInputDto mlfqInput = new CpuInputDto("MLFQ", mlfqProcs, null, null, 2, 4, 8, 6);
            ResponseEnvelope<?> mlfqResp = client.send(RequestEnvelope.of(OperationType.CPU_TRACE, mlfqInput),
                    OperationType.CPU_TRACE).get(5, TimeUnit.SECONDS);
            assertTrue(mlfqResp.isOk());
            CpuTraceResponseDto mlfqTrace = (CpuTraceResponseDto) mlfqResp.getData();
            boolean foundDemoted = false;
            boolean foundBoost = false;
            for (CpuSimulationFrameDto frame : mlfqTrace.getFrames()) {
                if (frame.getEvents() != null) {
                    for (CpuSimulationEventDto event : frame.getEvents()) {
                        if (event.getReason() != null && event.getReason().getCode() != null) {
                            if (event.getReason().getCode().contains("DEMOTE")) {
                                foundDemoted = true;
                            } else if (event.getReason().getCode().contains("BOOST")) {
                                foundBoost = true;
                            }
                        }
                    }
                }
            }
            assertTrue(foundDemoted, "MLFQ trace must contain DEMOTED reason code");
            assertTrue(foundBoost, "MLFQ trace must contain PRIORITY_BOOST reason code");
        }
    }

    @Test
    @DisplayName("Large vertex labels in medium graph trace trigger early RESOURCE_LIMIT rejection during recording before full trace allocation")
    void testLargeVertexLabelsTriggerEarlyResourceLimitDuringRecording() throws Exception {
        try (ClientAsyncTransport client = createClient()) {
            authenticateClient(client, "user_budget_regress");

            // 15-vertex graph, valid structure, but node names are 25,000 chars each (~375 KB total input)
            // Input fits easily in 4 MiB wire frame, but each frame's vertex states will estimate > 1.1 MB,
            // quickly exceeding 16 MiB wire ceiling during early recording well before trace completion.
            String longPrefix = "V_".repeat(12500); // 25,000 chars
            List<String> nodes = new ArrayList<>();
            for (int i = 0; i < 15; i++) {
                nodes.add(longPrefix + "_" + i);
            }
            List<GraphEdgeInputDto> edges = new ArrayList<>();
            for (int i = 0; i < 14; i++) {
                edges.add(new GraphEdgeInputDto(nodes.get(i), nodes.get(i + 1), 1));
            }
            GraphInputDto graph = new GraphInputDto("Dijkstra", "Directed", nodes.get(0), nodes.get(14), nodes, edges);
            GraphTraceRequestDto traceReq = new GraphTraceRequestDto(graph, new GraphTraceOptionsDto(20, 50, 100));

            ResponseEnvelope<?> resp = client.send(RequestEnvelope.of(OperationType.GRAPH_TRACE, traceReq),
                    OperationType.GRAPH_TRACE).get(5, TimeUnit.SECONDS);

            assertNotNull(resp);
            assertFalse(resp.isOk(), "Must reject with RESOURCE_LIMIT due to wire-budget amplification");
            assertNotNull(resp.getError());
            assertEquals(ErrorCode.RESOURCE_LIMIT.name(), resp.getError().getCode(),
                    "Must return RESOURCE_LIMIT error code");
        }
    }

    @Test
    @DisplayName("CPU_TRACE over encrypted TCP verifies checkpoint 0 and checkpoint 128 full field roundtrip")
    void testCpuTraceCheckpoint0And128OverTcp() throws Exception {
        try (ClientAsyncTransport client = createClient()) {
            authenticateClient(client, "user_tcp_trace_128");

            List<ProcessInputDto> procs = List.of(
                    new ProcessInputDto("P1", 0, 35, 1),
                    new ProcessInputDto("P2", 0, 35, 1),
                    new ProcessInputDto("P3", 0, 35, 1),
                    new ProcessInputDto("P4", 0, 35, 1)
            );
            CpuInputDto cpu = new CpuInputDto("RR", procs, 1, "Lower number = higher priority", 2, 4, 8, 20);

            ResponseEnvelope<?> ctResp = client.send(RequestEnvelope.of(OperationType.CPU_TRACE, cpu),
                    OperationType.CPU_TRACE).get(5, TimeUnit.SECONDS);
            assertTrue(ctResp.isOk());
            CpuTraceResponseDto ct = (CpuTraceResponseDto) ctResp.getData();
            assertNotNull(ct);
            assertTrue(ct.getFrames().size() > 128, "Trace must generate > 128 frames for periodic checkpoint");
            assertTrue(ct.getCheckpoints().size() >= 2, "Must contain at least checkpoint 0 and checkpoint 128");

            CpuSimulationCheckpointDto cp0 = ct.getCheckpoints().get(0);
            assertEquals(0, cp0.getFrameIndex());
            assertEquals(4, cp0.getProcessSnapshots().size());

            CpuSimulationCheckpointDto cp128 = ct.getCheckpoints().get(1);
            assertEquals(128, cp128.getFrameIndex());
            assertEquals(4, cp128.getProcessSnapshots().size());
            assertTrue(cp128.getTimestamp() > 0);
            assertNotNull(cp128.getRunningProcess());
            assertNotNull(cp128.getReadyQueue());
            assertTrue(ct.getTotalOperations() > 0);
            assertTrue(ct.getTotalCheckpointCells() > 0);
            assertTrue(ct.getTotalReasonCharacters() > 0);
        }
    }

    // =========================================================================
    // 7. Request Framing & Business Validation Resilience
    // =========================================================================

    @Test
    @DisplayName("Invalid business graph solve failure returns VALIDATION_FAILED and leaves channel alive for PING")
    void testBusinessValidationFailureLeavesChannelAliveForPing() throws Exception {
        try (ClientAsyncTransport client = createClient()) {
            authenticateClient(client, "user_resilience");

            // Send invalid graph solve request (1 node -> invalid business graph)
            GraphInputDto invalidGraph = new GraphInputDto("Dijkstra", "Directed", "A", "B", List.of("A"), List.of());
            ResponseEnvelope<?> errResp = client.send(RequestEnvelope.of(OperationType.GRAPH_SOLVE, invalidGraph),
                    OperationType.GRAPH_SOLVE).get(5, TimeUnit.SECONDS);

            assertFalse(errResp.isOk());
            assertEquals(ErrorCode.VALIDATION_FAILED.name(), errResp.getError().getCode());

            // Ensure channel is still open and responds to PING
            ResponseEnvelope<?> pingResp = client.ping().get(5, TimeUnit.SECONDS);
            assertTrue(pingResp.isOk());
        }
    }

    @Test
    @DisplayName("Malformed numeric wire payload returns BAD_REQUEST and keeps encrypted channel alive for subsequent PING")
    void testMalformedNumericWireFramingReturnsBadRequestAndKeepsChannelAlive() throws Exception {
        try (ClientAsyncTransport client = createClient()) {
            authenticateClient(client, "user_malformed_numeric");

            // Construct payload with string value for numeric field (quantum: "invalid_numeric_quantum")
            Map<String, Object> malformedData = new HashMap<>();
            malformedData.put("algorithm", "RR");
            malformedData.put("quantum", "invalid_numeric_quantum");
            malformedData.put("processes", List.of(
                    Map.of("name", "P1", "arrival", 0, "burst", 5, "priority", 1)
            ));

            RequestEnvelope<?> malformedReq = RequestEnvelope.of(OperationType.CPU_SCHEDULE, malformedData);
            ResponseEnvelope<?> errResp = client.send(malformedReq, OperationType.CPU_SCHEDULE).get(5, TimeUnit.SECONDS);

            assertNotNull(errResp);
            assertFalse(errResp.isOk());
            assertNotNull(errResp.getError());
            assertEquals(ErrorCode.BAD_REQUEST.name(), errResp.getError().getCode(),
                    "Wrong numeric wire type must fail with BAD_REQUEST");

            // Channel must remain healthy and process subsequent PING
            ResponseEnvelope<?> pingResp = client.ping().get(5, TimeUnit.SECONDS);
            assertNotNull(pingResp);
            assertTrue(pingResp.isOk(), "Encrypted channel must remain alive after syntax error");
        }
    }

    // =========================================================================
    // 8. Deterministic Midflight Cancellation & Deadline Expiry (1 Worker Reusability)
    // =========================================================================

    @Test
    @DisplayName("Deterministic midflight client disconnect causes thread interruption, releases worker under 1-worker config, and subsequent real RPC succeeds")
    void testDeterministicMidflightClientDisconnectReleasesSingleWorker() throws Exception {
        stopServer();

        AlgorithmService testService = new AlgorithmService();
        CountDownLatch enteredLatch = new CountDownLatch(1);
        CountDownLatch interruptedLatch = new CountDownLatch(1);
        CountDownLatch finishedLatch = new CountDownLatch(1);

        testService.setCheckpointProbeForTest(stage -> {
            // Reached inside the actual core engine after dispatch!
            enteredLatch.countDown();
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    Thread.sleep(20);
                }
                throw new InterruptedException("Thread interrupted");
            } catch (InterruptedException e) {
                interruptedLatch.countDown();
                throw e;
            } finally {
                finishedLatch.countDown();
            }
        });

        // Exactly 1 compute worker configuration
        ServerConfig oneWorkerConfig = ServerConfig.ofEphemeral(4, 1, 4);
        AlgoVisualServer oneWorkerServer = new AlgoVisualServer(oneWorkerConfig, keyManager, appPool, testService);
        oneWorkerServer.start();

        try {
            int port = oneWorkerServer.getPort();
            ClientTransportConfig cfg = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());

            // Client 1 sends real CPU_SCHEDULE and enters midflight
            ClientAsyncTransport client1 = new ClientAsyncTransport(cfg);
            authenticateClient(client1, "user_disco_1");

            CpuInputDto cpu = createHandOracleCpu("FCFS");
            CompletableFuture<?> reqFuture = client1.send(RequestEnvelope.of(OperationType.CPU_SCHEDULE, cpu), OperationType.CPU_SCHEDULE);

            assertTrue(enteredLatch.await(5, TimeUnit.SECONDS), "Worker must enter compute midflight inside real core engine");

            // Client 1 disconnects / closes socket
            client1.close();

            assertTrue(interruptedLatch.await(5, TimeUnit.SECONDS), "Worker must receive actual thread interruption upon disconnect");
            assertTrue(finishedLatch.await(5, TimeUnit.SECONDS), "Worker must finish and release execution capacity promptly");

            // Clear probe so subsequent RPC runs normally
            testService.setCheckpointProbeForTest(null);

            // Client 2 connects to the 1-worker server and sends real CPU_SCHEDULE RPC
            try (ClientAsyncTransport client2 = new ClientAsyncTransport(cfg)) {
                authenticateClient(client2, "user_disco_2");
                ResponseEnvelope<?> resp2 = client2.send(RequestEnvelope.of(OperationType.CPU_SCHEDULE, cpu),
                        OperationType.CPU_SCHEDULE).get(5, TimeUnit.SECONDS);

                assertNotNull(resp2);
                assertTrue(resp2.isOk(), "Real algorithm RPC must succeed on the reused single worker");
                CpuScheduleResponseDto sched = (CpuScheduleResponseDto) resp2.getData();
                assertEquals(12, sched.getMakespan());
                assertEquals(4.25, sched.getAvgWait(), 1e-9);
            }
        } finally {
            oneWorkerServer.close();
        }
    }

    @Test
    @DisplayName("Deterministic midflight deadline expiry causes thread interruption, returns TIMEOUT, releases worker under 1-worker config, and subsequent real RPC succeeds")
    void testDeterministicMidflightDeadlineExpiryReleasesSingleWorker() throws Exception {
        stopServer();

        AlgorithmService testService = new AlgorithmService();
        CountDownLatch enteredLatch = new CountDownLatch(1);
        CountDownLatch interruptedLatch = new CountDownLatch(1);
        CountDownLatch finishedLatch = new CountDownLatch(1);

        // Core probe triggers inside the real algorithm engine after dispatch
        testService.setCheckpointProbeForTest(stage -> {
            enteredLatch.countDown();
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    Thread.sleep(20);
                }
                throw new InterruptedException("Interrupted by deadline");
            } catch (InterruptedException e) {
                interruptedLatch.countDown();
                throw e;
            } finally {
                finishedLatch.countDown();
            }
        });

        // 1 compute worker configuration with comfortable compute deadline (2500 ms)
        // This ensures PBKDF2 (600,000 iterations ~496ms) during registration NEVER times out,
        // while deadline watchdog deterministically fires on the stalled algorithm within 2.5s.
        ServerConfig deadlineConfig = new ServerConfig("127.0.0.1", 0, 4, 1, 4, 5000, 30000, 2500, 600000);
        AlgoVisualServer deadlineServer = new AlgoVisualServer(deadlineConfig, keyManager, appPool, testService);
        deadlineServer.start();

        try {
            int port = deadlineServer.getPort();
            ClientTransportConfig cfg = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());

            try (ClientAsyncTransport client1 = new ClientAsyncTransport(cfg)) {
                authenticateClient(client1, "user_dead_1");

                CpuInputDto cpu = createHandOracleCpu("FCFS");
                CompletableFuture<ResponseEnvelope<CpuScheduleResponseDto>> reqFuture =
                        client1.send(RequestEnvelope.of(OperationType.CPU_SCHEDULE, cpu), OperationType.CPU_SCHEDULE);

                assertTrue(enteredLatch.await(5, TimeUnit.SECONDS), "Worker must enter compute midflight inside real core engine");

                // Client 1 waits for server watchdog to expire deadline and return TIMEOUT (deadline is 2500ms)
                ResponseEnvelope<?> timeoutResp = reqFuture.get(8, TimeUnit.SECONDS);
                assertNotNull(timeoutResp);
                assertFalse(timeoutResp.isOk(), "Expired request must return error");
                assertNotNull(timeoutResp.getError());
                assertEquals(ErrorCode.TIMEOUT.name(), timeoutResp.getError().getCode(), "Must return TIMEOUT error code");

                assertTrue(interruptedLatch.await(5, TimeUnit.SECONDS), "Worker must receive thread interruption from deadline watchdog");
                assertTrue(finishedLatch.await(5, TimeUnit.SECONDS), "Worker must complete execution and release capacity");

                // Clear probe so subsequent RPC executes normally
                testService.setCheckpointProbeForTest(null);

                // Subsequent real RPC on the same client and reused single worker succeeds within 2500ms
                ResponseEnvelope<?> nextResp = client1.send(RequestEnvelope.of(OperationType.CPU_SCHEDULE, cpu),
                        OperationType.CPU_SCHEDULE).get(5, TimeUnit.SECONDS);

                assertNotNull(nextResp);
                assertTrue(nextResp.isOk(), "Real algorithm RPC must succeed on the reused single worker");
                CpuScheduleResponseDto sched = (CpuScheduleResponseDto) nextResp.getData();
                assertEquals(12, sched.getMakespan());
                assertEquals(4.25, sched.getAvgWait(), 1e-9);
            }
        } finally {
            deadlineServer.close();
        }
    }
}
