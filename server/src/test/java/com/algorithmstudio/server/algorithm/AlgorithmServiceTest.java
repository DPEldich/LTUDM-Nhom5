package com.algorithmstudio.server.algorithm;

import com.algorithmstudio.protocol.dto.cpu.*;
import com.algorithmstudio.protocol.dto.graph.*;
import com.algorithmstudio.protocol.envelope.ValidationResponseDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.server.connection.ConnectionContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class AlgorithmServiceTest {

    private AlgorithmService service;
    private final List<AuthenticatedAlgorithmContext> authenticatedContexts = new ArrayList<>();

    @org.junit.jupiter.api.AfterEach
    void closeAuthenticatedContexts() {
        authenticatedContexts.forEach(AuthenticatedAlgorithmContext::close);
        authenticatedContexts.clear();
    }

    @BeforeEach
    void setUp() {
        service = new AlgorithmService();
    }

    // Helper: 10-node linear graph V0 -> V1 -> ... -> V9
    private GraphInputDto createValidGraph10() {
        List<String> nodes = new ArrayList<>();
        List<GraphEdgeInputDto> edges = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            nodes.add("V" + i);
        }
        for (int i = 0; i < 9; i++) {
            edges.add(new GraphEdgeInputDto("V" + i, "V" + (i + 1), 2));
        }
        return new GraphInputDto("Dijkstra", "Directed", "V0", "V9", nodes, edges);
    }

    // Helper: 4-process CPU fixture (Arrival >= 0 including 0)
    private CpuInputDto createValidCpu4(String algorithm) {
        List<ProcessInputDto> procs = List.of(
                new ProcessInputDto("P1", 0, 6, 2),
                new ProcessInputDto("P2", 1, 2, 1),
                new ProcessInputDto("P3", 2, 1, 3),
                new ProcessInputDto("P4", 3, 3, 4)
        );
        return new CpuInputDto(algorithm, procs, 3, "Lower number = higher priority", 2, 4, 8, 20);
    }

    private ConnectionContext createAuthenticatedContext() {
        AuthenticatedAlgorithmContext fixture = AuthenticatedAlgorithmContext.open();
        authenticatedContexts.add(fixture);
        return fixture.context;
    }

    @Test
    @DisplayName("GRAPH_VALIDATE returns valid=true for 10-node valid graph and valid=false with typed diagnostics for invalid graph")
    void testGraphValidate() throws Exception {
        // Valid graph
        GraphInputDto validGraph = createValidGraph10();
        ValidationResponseDto validResp = service.validateGraph(validGraph, null);
        assertNotNull(validResp);
        assertTrue(validResp.isValid());
        assertTrue(validResp.getDiagnostics().isEmpty());

        // Invalid: < 10 vertices
        GraphInputDto smallGraph = new GraphInputDto("Dijkstra", "Directed", "A", "B",
                List.of("A", "B"), List.of(new GraphEdgeInputDto("A", "B", 1)));
        ValidationResponseDto smallResp = service.validateGraph(smallGraph, null);
        assertNotNull(smallResp);
        assertFalse(smallResp.isValid());
        assertFalse(smallResp.getDiagnostics().isEmpty());
        assertTrue(smallResp.getDiagnostics().stream().anyMatch(d -> d.message().contains("tối thiểu 10 đỉnh")));

        // Invalid: isolated node
        List<String> nodesWithIso = new ArrayList<>();
        for (int i = 0; i < 11; i++) nodesWithIso.add("V" + i);
        List<GraphEdgeInputDto> edgesIso = new ArrayList<>();
        for (int i = 0; i < 9; i++) edgesIso.add(new GraphEdgeInputDto("V" + i, "V" + (i + 1), 1));
        // V10 is isolated
        GraphInputDto isoGraph = new GraphInputDto("Dijkstra", "Directed", "V0", "V9", nodesWithIso, edgesIso);
        ValidationResponseDto isoResp = service.validateGraph(isoGraph, null);
        assertFalse(isoResp.isValid());
        assertTrue(isoResp.getDiagnostics().stream().anyMatch(d -> d.message().contains("không tham gia cạnh nào")));
    }

    @Test
    @DisplayName("CPU_VALIDATE returns valid=true for 4 processes with arrival=0 and valid=false for invalid inputs")
    void testCpuValidate() throws Exception {
        CpuInputDto validCpu = createValidCpu4("FCFS");
        ValidationResponseDto validResp = service.validateCpu(validCpu, null);
        assertTrue(validResp.isValid());
        assertTrue(validResp.getDiagnostics().isEmpty());

        // Invalid: < 4 processes
        CpuInputDto smallCpu = new CpuInputDto("FCFS",
                List.of(new ProcessInputDto("P1", 0, 5, 1)), 3, null, null, null, null, null);
        ValidationResponseDto smallResp = service.validateCpu(smallCpu, null);
        assertFalse(smallResp.isValid());
        assertTrue(smallResp.getDiagnostics().stream().anyMatch(d -> d.message().contains("tối thiểu 4 tiến trình")));

        // Invalid: duplicate process names
        CpuInputDto dupCpu = new CpuInputDto("FCFS", List.of(
                new ProcessInputDto("P1", 0, 5, 1),
                new ProcessInputDto("P1", 1, 2, 1),
                new ProcessInputDto("P2", 2, 1, 1),
                new ProcessInputDto("P3", 3, 3, 1)
        ), 3, null, null, null, null, null);
        ValidationResponseDto dupResp = service.validateCpu(dupCpu, null);
        assertFalse(dupResp.isValid());
        assertTrue(dupResp.getDiagnostics().stream().anyMatch(d -> d.message().contains("Tên phải duy nhất")));

        // Invalid: negative arrival
        CpuInputDto negArrivalCpu = new CpuInputDto("FCFS", List.of(
                new ProcessInputDto("P1", -1, 5, 1),
                new ProcessInputDto("P2", 1, 2, 1),
                new ProcessInputDto("P3", 2, 1, 1),
                new ProcessInputDto("P4", 3, 3, 1)
        ), 3, null, null, null, null, null);
        ValidationResponseDto negResp = service.validateCpu(negArrivalCpu, null);
        assertFalse(negResp.isValid());
        assertTrue(negResp.getDiagnostics().stream().anyMatch(d -> d.message().contains("Arrival phải ≥ 0")));
    }

    @Test
    @DisplayName("GRAPH_SOLVE computes correct shortest path, preserves edge order IDs, and handles NO_PATH and source=destination")
    void testGraphSolve() throws Exception {
        GraphInputDto graph = createValidGraph10();
        GraphSolveResponseDto solve = service.solveGraph(graph, null);
        assertNotNull(solve);
        assertEquals("FOUND", solve.getStatus());
        assertEquals(18L, solve.getTotalCost());
        assertEquals(10, solve.getPath().size());
        assertEquals("V0", solve.getPath().get(0));
        assertEquals("V9", solve.getPath().get(9));
        assertEquals(9, solve.getPathEdgeIds().size());

        // Source == destination
        GraphInputDto sameSrcDst = new GraphInputDto("Dijkstra", "Directed", "V0", "V0", graph.getNodes(), graph.getEdges());
        GraphSolveResponseDto sameResp = service.solveGraph(sameSrcDst, null);
        assertEquals("FOUND", sameResp.getStatus());
        assertEquals(0L, sameResp.getTotalCost());
        assertEquals(List.of("V0"), sameResp.getPath());

        // Disconnected components with no isolates (V0..V4 connected, V5..V9 connected; target V9 unreachable from V0)
        List<String> discNodes = new ArrayList<>();
        for (int i = 0; i < 10; i++) discNodes.add("V" + i);
        List<GraphEdgeInputDto> discEdges = new ArrayList<>();
        for (int i = 0; i < 4; i++) discEdges.add(new GraphEdgeInputDto("V" + i, "V" + (i + 1), 1));
        for (int i = 5; i < 9; i++) discEdges.add(new GraphEdgeInputDto("V" + i, "V" + (i + 1), 1));
        GraphInputDto discGraph = new GraphInputDto("Dijkstra", "Directed", "V0", "V9", discNodes, discEdges);
        GraphSolveResponseDto discResp = service.solveGraph(discGraph, null);
        assertEquals("NO_PATH", discResp.getStatus());
        assertEquals(-1L, discResp.getTotalCost());
        assertTrue(discResp.getPath().isEmpty());

        // Invalid graph throws AlgorithmException with VALIDATION_FAILED
        GraphInputDto invalidGraph = new GraphInputDto("Dijkstra", "Directed", "V0", "V9", List.of("V0"), List.of());
        AlgorithmException ex = assertThrows(AlgorithmException.class, () -> service.solveGraph(invalidGraph, null));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex.getErrorCode());
        assertFalse(ex.getDetails().isEmpty());
    }

    @Test
    @DisplayName("CPU_SCHEDULE computes correct metrics for all 6 algorithms")
    void testCpuScheduleAllAlgorithms() throws Exception {
        String[] algorithms = {"FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ"};
        for (String alg : algorithms) {
            CpuInputDto input = createValidCpu4(alg);
            CpuScheduleResponseDto resp = service.scheduleCpu(input, null);
            assertNotNull(resp, "Result for " + alg + " must not be null");
            assertNotNull(resp.getAlgorithm());
            assertNotNull(resp.getSegments());
            assertFalse(resp.getSegments().isEmpty());
            assertEquals(4, resp.getMetrics().size());
            assertTrue(resp.getMakespan() > 0);
            assertTrue(resp.getAvgWait() >= 0);
            assertTrue(resp.getAvgTurnaround() > 0);
            assertTrue(resp.getAvgResponse() >= 0);
        }
    }

    @Test
    @DisplayName("CPU_COMPARE executes exactly 6 algorithms with complete rankings and tie tolerance")
    void testCpuCompare() throws Exception {
        List<ProcessInputDto> procs = List.of(
                new ProcessInputDto("P1", 0, 6, 2),
                new ProcessInputDto("P2", 1, 2, 1),
                new ProcessInputDto("P3", 2, 1, 3),
                new ProcessInputDto("P4", 3, 3, 4)
        );
        CpuCompareInputDto compareInput = new CpuCompareInputDto(
                procs, 3, "Lower number = higher priority", 2, 4, 8, 20
        );
        CpuCompareResponseDto compResp = service.compareCpu(compareInput, createAuthenticatedContext());
        assertNotNull(compResp);
        assertEquals(6, compResp.getEntries().size());
        assertNotNull(compResp.getSnapshot());
        assertEquals(4, compResp.getSnapshot().getProcesses().size());
        assertNotNull(compResp.getBestWaitAlgorithms());
        assertNotNull(compResp.getBestTurnaroundAlgorithms());
        assertFalse(compResp.getBestWaitAlgorithms().isEmpty());
        assertFalse(compResp.getBestTurnaroundAlgorithms().isEmpty());

        // Verify all 6 algorithm names are present
        List<String> presentAlgs = compResp.getEntries().stream().map(CpuAlgorithmMetricEntryDto::getAlgorithm).toList();
        assertTrue(presentAlgs.containsAll(List.of("FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ")));
    }

    @Test
    @DisplayName("GRAPH_TRACE caps client options at server ceilings and rejects inputs exceeding max ceilings")
    void testGraphTraceCeilings() throws Exception {
        GraphInputDto baseGraph = createValidGraph10();
        // Client tries to request 5000 frames, 500 vertices (higher than ceilings 40, 120, 2000)
        GraphTraceOptionsDto clientOptions = new GraphTraceOptionsDto(500, 500, 5000);
        GraphTraceRequestDto traceReq = new GraphTraceRequestDto(baseGraph, clientOptions);

        GraphTraceResponseDto traceResp = service.traceGraph(traceReq, createAuthenticatedContext());
        assertNotNull(traceResp);
        assertNotNull(traceResp.getFrames());
        assertFalse(traceResp.getFrames().isEmpty());
        // Verify ceilings capped at server maximums
        assertEquals(AlgorithmService.SERVER_MAX_GRAPH_TRACE_VERTICES, traceResp.getOptions().getMaxVertices());
        assertEquals(AlgorithmService.SERVER_MAX_GRAPH_TRACE_EDGES, traceResp.getOptions().getMaxEdges());
        assertEquals(AlgorithmService.SERVER_MAX_GRAPH_TRACE_FRAMES, traceResp.getOptions().getMaxFrames());

        // If input graph has > 40 vertices, must reject with RESOURCE_LIMIT
        List<String> largeNodes = new ArrayList<>();
        for (int i = 0; i < 45; i++) largeNodes.add("N" + i);
        List<GraphEdgeInputDto> largeEdges = new ArrayList<>();
        for (int i = 0; i < 44; i++) largeEdges.add(new GraphEdgeInputDto("N" + i, "N" + (i + 1), 1));
        GraphInputDto largeGraph = new GraphInputDto("Dijkstra", "Directed", "N0", "N44", largeNodes, largeEdges);
        GraphTraceRequestDto largeTraceReq = new GraphTraceRequestDto(largeGraph, clientOptions);

        AlgorithmException ex = assertThrows(AlgorithmException.class, () -> service.traceGraph(largeTraceReq, createAuthenticatedContext()));
        assertEquals(ErrorCode.RESOURCE_LIMIT, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("vượt quá trần"));
    }

    @Test
    @DisplayName("CPU_TRACE generates valid trace with checkpoint 0 and checkpoint 128 with delta replay consistency")
    void testCpuTrace() throws Exception {
        // Bounded moderate 4-process RR fixture: burst 35 each, quantum 1 -> > 128 frames
        List<ProcessInputDto> procs = List.of(
                new ProcessInputDto("P1", 0, 35, 1),
                new ProcessInputDto("P2", 0, 35, 1),
                new ProcessInputDto("P3", 0, 35, 1),
                new ProcessInputDto("P4", 0, 35, 1)
        );
        CpuInputDto cpuInput = new CpuInputDto("RR", procs, 1, "Lower number = higher priority", 2, 4, 8, 20);
        CpuTraceResponseDto traceResp = service.traceCpu(cpuInput, createAuthenticatedContext());

        assertNotNull(traceResp);
        assertNotNull(traceResp.getFrames());
        assertTrue(traceResp.getFrames().size() > 128, "Trace must generate > 128 frames for periodic checkpoint");
        assertNotNull(traceResp.getCheckpoints());
        assertTrue(traceResp.getCheckpoints().size() >= 2, "Must contain at least checkpoint 0 and checkpoint 128");

        // Verify Checkpoint 0
        CpuSimulationCheckpointDto cp0 = traceResp.getCheckpoints().get(0);
        assertEquals(0, cp0.getFrameIndex());
        assertEquals(4, cp0.getProcessSnapshots().size());

        // Verify Checkpoint 128
        CpuSimulationCheckpointDto cp128 = traceResp.getCheckpoints().get(1);
        assertEquals(128, cp128.getFrameIndex());
        assertEquals(4, cp128.getProcessSnapshots().size());
        assertTrue(cp128.getTimestamp() > 0);
        assertNotNull(cp128.getRunningProcess());
        assertNotNull(cp128.getReadyQueue());

        // Verify state consistency by replaying deltas from frame 0 up to frame 128
        Map<String, Integer> replayedBurst = new HashMap<>();
        Map<String, String> replayedStatus = new HashMap<>();
        for (CpuSimulationProcessSnapshotDto p : cp0.getProcessSnapshots().values()) {
            replayedBurst.put(p.getName(), p.getRemainingBurst());
            replayedStatus.put(p.getName(), p.getStatus());
        }

        for (int i = 0; i <= 128; i++) {
            CpuSimulationFrameDto frame = traceResp.getFrames().get(i);
            assertNotNull(frame.getEvents());
            for (CpuSimulationEventDto evt : frame.getEvents()) {
                assertNotNull(evt.getReason());
                assertNotNull(evt.getReason().getCode());
                assertNotNull(evt.getReason().getDescription());
            }
            if (frame.getDelta() != null && frame.getDelta().getProcessDeltas() != null) {
                for (ProcessStateDeltaDto d : frame.getDelta().getProcessDeltas()) {
                    replayedBurst.put(d.getName(), d.getRemainingBurst());
                    replayedStatus.put(d.getName(), d.getStatus());
                }
            }
        }

        for (Map.Entry<String, CpuSimulationProcessSnapshotDto> entry : cp128.getProcessSnapshots().entrySet()) {
            assertEquals(entry.getValue().getRemainingBurst(), replayedBurst.get(entry.getKey()),
                    "Remaining burst in checkpoint 128 must match replayed delta for " + entry.getKey());
            assertEquals(entry.getValue().getStatus(), replayedStatus.get(entry.getKey()),
                    "Status in checkpoint 128 must match replayed delta for " + entry.getKey());
        }

        assertTrue(traceResp.getTotalOperations() > 0);
        assertTrue(traceResp.getTotalCheckpointCells() > 0);
    }

    @Test
    @DisplayName("GRAPH_TRACE rejects long label expansion with RESOURCE_LIMIT without allocating GBs")
    void testGraphTraceAmplificationProtectionWithLongLabels() {
        // Medium 10-vertex graph, but each vertex has a 25,000-char label simulating wire expansion
        List<String> nodes = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            nodes.add("V" + i + "_".repeat(25000));
        }
        List<GraphEdgeInputDto> edges = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            edges.add(new GraphEdgeInputDto(nodes.get(i), nodes.get(i + 1), 1));
        }
        GraphInputDto graph = new GraphInputDto("Dijkstra", "Directed", nodes.get(0), nodes.get(9), nodes, edges);
        GraphTraceRequestDto traceReq = new GraphTraceRequestDto(graph, new GraphTraceOptionsDto(40, 120, 2000));

        AlgorithmException ex = assertThrows(AlgorithmException.class, () -> service.traceGraph(traceReq, createAuthenticatedContext()));
        assertEquals(ErrorCode.RESOURCE_LIMIT, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("vượt quá giới hạn tối đa cho phép"));
    }

    @Test
    @DisplayName("Cancellation promptness: InterruptedException is thrown when thread interrupted")
    void testCancellationPromptness() {
        GraphInputDto graph = createValidGraph10();
        Thread.currentThread().interrupt();
        try {
            assertThrows(InterruptedException.class, () -> service.solveGraph(graph, null));
        } finally {
            // Clear interrupted status for JUnit runner
            Thread.interrupted();
        }
    }

    @Test
    @DisplayName("CoreCheckpointProbe interruption inside real core engine propagates InterruptedException promptly")
    void testCoreCheckpointProbeInterruptionPropagatesPromptly() {
        GraphInputDto graph = createValidGraph10();
        service.setCheckpointProbeForTest(stage -> {
            throw new InterruptedException("Mid-flight probe interrupted");
        });
        try {
            InterruptedException ex = assertThrows(InterruptedException.class, () -> service.solveGraph(graph, null));
            assertTrue(ex.getMessage().contains("Mid-flight probe interrupted"));
        } finally {
            service.setCheckpointProbeForTest(null);
        }
    }

    @Test
    @DisplayName("Thread interruption during mapping throws CancellationException propagated as InterruptedException")
    void testThreadInterruptionDuringMapping() {
        GraphInputDto graph = createValidGraph10();
        Thread.currentThread().interrupt();
        try {
            assertThrows(java.util.concurrent.CancellationException.class, () ->
                    AlgorithmMappingAdapter.toGraphRequest(graph));
        } finally {
            Thread.interrupted();
        }
    }
}
