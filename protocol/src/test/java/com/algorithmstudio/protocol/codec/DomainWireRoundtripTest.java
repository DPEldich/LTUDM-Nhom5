package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.model.*;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.cpu.*;
import com.algorithmstudio.protocol.dto.graph.*;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.service.graph.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class DomainWireRoundtripTest {

    // =========================================================================
    // 1. GraphSolveResult & GraphResponse Roundtrip
    // =========================================================================

    @Test
    @DisplayName("GraphSolveResult <-> Wire DTO <-> Domain roundtrip preserves transient content and path edge IDs")
    void testGraphSolveResultRoundtrip() throws Exception {
        List<String> nodes = List.of("A", "B", "C", "D");
        List<GraphEdge> edges = List.of(
                new GraphEdge(1, "A", "B", 4),
                new GraphEdge(2, "A", "C", 2),
                new GraphEdge(3, "C", "B", 1),
                new GraphEdge(4, "B", "D", 5)
        );
        List<String> path = List.of("A", "C", "B", "D");
        List<Integer> pathEdgeIds = List.of(2, 3, 4);

        GraphSolveResult original = new GraphSolveResult(
                GraphSolveStatus.FOUND,
                "Dijkstra",
                "Directed",
                "A",
                "D",
                nodes,
                edges,
                path,
                pathEdgeIds,
                8L,
                1L,
                "Tìm thấy đường đi ngắn nhất."
        );

        // Map to Wire DTO
        GraphSolveResponseDto dto = DomainWireMapper.mapGraphSolveResultToDto(original);
        assertNotNull(dto);
        assertEquals("FOUND", dto.getStatus());
        assertEquals(8L, dto.getTotalCost());
        assertEquals(List.of(2, 3, 4), dto.getPathEdgeIds());

        // Serialize to wire JSON and parse strictly
        String json = StrictJsonSerializer.toJson(dto);
        StrictElement parsedElem = StrictJsonParser.parse(json);
        GraphSolveResponseDto decodedDto = SchemaBinder.bindGraphSolveResponse(parsedElem.asObject("data"));

        // Map back to domain
        GraphSolveResult roundtripped = DomainWireMapper.mapDtoToGraphSolveResult(decodedDto);
        assertNotNull(roundtripped);
        assertEquals(original.status(), roundtripped.status());
        assertEquals(original.algorithm(), roundtripped.algorithm());
        assertEquals(original.mode(), roundtripped.mode());
        assertEquals(original.source(), roundtripped.source());
        assertEquals(original.destination(), roundtripped.destination());
        assertEquals(original.nodes(), roundtripped.nodes());
        assertEquals(original.path(), roundtripped.path());
        assertEquals(original.pathEdgeIds(), roundtripped.pathEdgeIds());
        assertEquals(original.totalCost(), roundtripped.totalCost());
        assertEquals(original.heuristicMinWeight(), roundtripped.heuristicMinWeight());
        assertEquals(original.message(), roundtripped.message());
        assertEquals(4, roundtripped.edges().size());
        for (int i = 0; i < 4; i++) {
            assertEquals(edges.get(i).id(), roundtripped.edges().get(i).id());
            assertEquals(edges.get(i).u(), roundtripped.edges().get(i).u());
            assertEquals(edges.get(i).v(), roundtripped.edges().get(i).v());
            assertEquals(edges.get(i).weight(), roundtripped.edges().get(i).weight());
        }

        // Test GraphResponse transient preservation
        GraphResponse graphResp = GraphResponse.fromSolveResult(original);
        assertNotNull(graphResp.getSolveResult());
        GraphSolveResponseDto respDto = DomainWireMapper.mapGraphResponseToDto(graphResp);
        GraphResponse reconstructedResp = DomainWireMapper.mapDtoToGraphResponse(respDto);
        assertNotNull(reconstructedResp.getSolveResult());
        assertEquals("FOUND", reconstructedResp.getStatus());
        assertEquals(8L, reconstructedResp.getTotalCost());
        assertEquals(List.of(2, 3, 4), reconstructedResp.getPathEdgeIds());
    }

    @Test
    @DisplayName("Graph edge cases: source == destination (cost 0) and NO_PATH are preserved losslessly")
    void testGraphEdgeCasesRoundtrip() throws Exception {
        // Source == destination
        GraphSolveResult sameNodeResult = new GraphSolveResult(
                GraphSolveStatus.FOUND,
                "Dijkstra",
                "Directed",
                "A",
                "A",
                List.of("A", "B"),
                List.of(new GraphEdge(1, "A", "B", 3)),
                List.of("A"),
                List.of(),
                0L,
                0L,
                "Điểm xuất phát trùng điểm đích."
        );
        GraphSolveResponseDto sameDto = DomainWireMapper.mapGraphSolveResultToDto(sameNodeResult);
        String sameJson = StrictJsonSerializer.toJson(sameDto);
        GraphSolveResponseDto decodedSame = SchemaBinder.bindGraphSolveResponse(StrictJsonParser.parse(sameJson).asObject("data"));
        GraphSolveResult mappedSame = DomainWireMapper.mapDtoToGraphSolveResult(decodedSame);
        assertEquals(0L, mappedSame.totalCost());
        assertEquals(GraphSolveStatus.FOUND, mappedSame.status());
        assertEquals(List.of("A"), mappedSame.path());

        // NO_PATH
        GraphSolveResult noPathResult = new GraphSolveResult(
                GraphSolveStatus.NO_PATH,
                "Dijkstra",
                "Directed",
                "A",
                "B",
                List.of("A", "B"),
                List.of(),
                List.of(),
                List.of(),
                0L,
                0L,
                "Không tìm thấy đường đi."
        );
        GraphSolveResponseDto noPathDto = DomainWireMapper.mapGraphSolveResultToDto(noPathResult);
        String noPathJson = StrictJsonSerializer.toJson(noPathDto);
        GraphSolveResponseDto decodedNoPath = SchemaBinder.bindGraphSolveResponse(StrictJsonParser.parse(noPathJson).asObject("data"));
        GraphSolveResult mappedNoPath = DomainWireMapper.mapDtoToGraphSolveResult(decodedNoPath);
        assertEquals(GraphSolveStatus.NO_PATH, mappedNoPath.status());
        assertEquals(0L, mappedNoPath.totalCost());
        assertTrue(mappedNoPath.path().isEmpty());
    }

    // =========================================================================
    // 2. GraphTrace Roundtrip with Real Enums & Sentinel Long.MAX_VALUE / Null
    // =========================================================================

    @Test
    @DisplayName("GraphTrace roundtrip preserves real enums, frontier items, and Long.MAX_VALUE / null sentinels")
    void testGraphTraceWithSentinelValuesRoundtrip() throws Exception {
        GraphSolveResult solveResult = new GraphSolveResult(
                GraphSolveStatus.FOUND, "A*", "Directed", "A", "C",
                List.of("A", "B", "C"),
                List.of(new GraphEdge(1, "A", "B", 2), new GraphEdge(2, "B", "C", 3)),
                List.of("A", "B", "C"), List.of(1, 2), 5L, 1L, "OK"
        );

        // Frame 0: Init with sentinel values: g=0 on A, g=Long.MAX_VALUE on B, g=null on C
        Map<String, GraphVertexState> vStates0 = new LinkedHashMap<>();
        vStates0.put("A", new GraphVertexState("A", GraphVertexStatus.FRONTIER, 0L, 4L, 4L, null, null, true));
        vStates0.put("B", new GraphVertexState("B", GraphVertexStatus.UNVISITED, Long.MAX_VALUE, null, null, null, null, false));
        vStates0.put("C", new GraphVertexState("C", GraphVertexStatus.UNVISITED, null, null, null, null, null, false));

        List<GraphFrontierItem> frontier0 = List.of(
                new GraphFrontierItem("A", 0, 4L, 0L, 4L, 4L, null, null)
        );

        GraphTraceFrame frame0 = new GraphTraceFrame(
                0,
                GraphTraceFrameType.INITIAL,
                "A",
                null,
                GraphEdgeDecision.NONE,
                null,
                null,
                vStates0,
                frontier0,
                List.of("A"),
                List.of(),
                "Khởi tạo A* tại đỉnh nguồn A.",
                0L
        );

        // Frame 1: Explore edge (1, A -> B) with UPDATED decision
        Map<String, GraphVertexState> vStates1 = new LinkedHashMap<>();
        vStates1.put("A", new GraphVertexState("A", GraphVertexStatus.SETTLED, 0L, 4L, 4L, null, null, true));
        vStates1.put("B", new GraphVertexState("B", GraphVertexStatus.FRONTIER, 2L, 3L, 5L, "A", 1, true));
        vStates1.put("C", new GraphVertexState("C", GraphVertexStatus.UNVISITED, null, null, null, null, null, false));

        List<GraphFrontierItem> frontier1 = List.of(
                new GraphFrontierItem("B", 1, 5L, 2L, 3L, 5L, "A", 1)
        );

        GraphTraceFrame frame1 = new GraphTraceFrame(
                1,
                GraphTraceFrameType.INSPECT_EDGE,
                "A",
                new GraphEdge(1, "A", "B", 2),
                GraphEdgeDecision.UPDATED,
                2L,
                5L,
                vStates1,
                frontier1,
                List.of("A", "B"),
                List.of(1),
                "Cập nhật khoảng cách tới B: g=2, f=5.",
                2L
        );

        GraphTraceOptions options = new GraphTraceOptions(40, 120, 2000);
        GraphTrace originalTrace = new GraphTrace(solveResult, List.of(frame0, frame1), options);

        // Map to Wire DTO
        GraphTraceResponseDto dto = DomainWireMapper.mapGraphTraceToDto(originalTrace);
        assertNotNull(dto);
        assertEquals(2, dto.getFrames().size());

        // Wire serialization & strict parsing
        String json = StrictJsonSerializer.toJson(dto);
        StrictElement parsed = StrictJsonParser.parse(json);
        GraphTraceResponseDto decodedDto = SchemaBinder.bindGraphTraceResponse(parsed.asObject("data"));

        // Map back to Domain
        GraphTrace roundtrippedTrace = DomainWireMapper.mapDtoToGraphTrace(decodedDto);
        assertNotNull(roundtrippedTrace);
        assertEquals(2, roundtrippedTrace.getFrameCount());

        // Verify Frame 0 sentinels
        GraphTraceFrame rf0 = roundtrippedTrace.getFrame(0);
        assertEquals(GraphTraceFrameType.INITIAL, rf0.type());
        assertEquals(GraphEdgeDecision.NONE, rf0.decision());

        GraphVertexState vsA = rf0.vertexStates().get("A");
        assertEquals(GraphVertexStatus.FRONTIER, vsA.status());
        assertEquals(0L, vsA.g());
        assertEquals(4L, vsA.h());

        GraphVertexState vsB = rf0.vertexStates().get("B");
        assertEquals(GraphVertexStatus.UNVISITED, vsB.status());
        assertEquals(Long.MAX_VALUE, vsB.g(), "Long.MAX_VALUE distance sentinel must be preserved losslessly!");
        assertNull(vsB.h());

        GraphVertexState vsC = rf0.vertexStates().get("C");
        assertEquals(GraphVertexStatus.UNVISITED, vsC.status());
        assertNull(vsC.g(), "Null distance sentinel must be preserved losslessly!");

        // Verify Frame 1 real enums and frontier
        GraphTraceFrame rf1 = roundtrippedTrace.getFrame(1);
        assertEquals(GraphTraceFrameType.INSPECT_EDGE, rf1.type());
        assertEquals(GraphEdgeDecision.UPDATED, rf1.decision());
        assertNotNull(rf1.currentEdge());
        assertEquals(1, rf1.currentEdge().id());
        assertEquals(2L, rf1.candidateG());
        assertEquals(5L, rf1.candidateF());
        assertEquals(1, rf1.frontier().size());
        assertEquals("B", rf1.frontier().get(0).vertex());
        assertEquals(5L, rf1.frontier().get(0).priority());

        // Verify options
        assertEquals(40, roundtrippedTrace.options().maxVertices());
        assertEquals(120, roundtrippedTrace.options().maxEdges());
        assertEquals(2000, roundtrippedTrace.options().maxFrames());
    }

    // =========================================================================
    // 3. CpuResponse Roundtrip
    // =========================================================================

    @Test
    @DisplayName("CpuResponse <-> CpuScheduleResponseDto <-> CpuResponse roundtrip preserves metrics and Gantt segments")
    void testCpuScheduleResponseRoundtrip() throws Exception {
        List<GanttSegment> segments = List.of(
                new GanttSegment("P1", 0, 3),
                new GanttSegment("P2", 3, 7),
                new GanttSegment("P1", 7, 9)
        );

        List<ProcessMetric> metrics = List.of(
                new ProcessMetric("P1", 0, 5, 2, 9, 4, 0, 9, 0),
                new ProcessMetric("P2", 1, 4, 1, 7, 2, 3, 6, 2)
        );

        CpuResponse original = new CpuResponse(
                "RR",
                3,
                segments,
                metrics,
                3.0,
                8.0,
                0.222,
                9,
                7.5,
                1.0
        );

        CpuScheduleResponseDto dto = DomainWireMapper.mapCpuResponseToDto(original);
        assertNotNull(dto);
        assertEquals(3, dto.getSegments().size());
        assertEquals(2, dto.getMetrics().size());

        String json = StrictJsonSerializer.toJson(dto);
        StrictElement parsed = StrictJsonParser.parse(json);
        CpuScheduleResponseDto decodedDto = SchemaBinder.bindCpuScheduleResponse(parsed.asObject("data"));

        CpuResponse roundtripped = DomainWireMapper.mapDtoToCpuResponse(decodedDto);
        assertNotNull(roundtripped);
        assertEquals("RR", roundtripped.getAlgorithm());
        assertEquals(3, roundtripped.getQuantum());
        assertEquals(9, roundtripped.getMakespan());
        assertEquals(3.0, roundtripped.getAvgWait(), 1e-9);
        assertEquals(8.0, roundtripped.getAvgCompletion(), 1e-9);
        assertEquals(7.5, roundtripped.getAvgTurnaround(), 1e-9);
        assertEquals(1.0, roundtripped.getAvgResponse(), 1e-9);
        assertEquals(0.222, roundtripped.getThroughput(), 1e-9);

        assertEquals(3, roundtripped.getSegments().size());
        assertEquals("P1", roundtripped.getSegments().get(0).getName());
        assertEquals(0, roundtripped.getSegments().get(0).getStart());
        assertEquals(3, roundtripped.getSegments().get(0).getEnd());

        assertEquals(2, roundtripped.getMetrics().size());
        assertEquals("P1", roundtripped.getMetrics().get(0).getProcessName());
        assertEquals(0, roundtripped.getMetrics().get(0).getArrival());
        assertEquals(5, roundtripped.getMetrics().get(0).getBurst());
        assertEquals(4, roundtripped.getMetrics().get(0).getWaiting());
    }

    // =========================================================================
    // 4. CpuComparisonResult Competition Ranking Ties (1, 1, 3...) Roundtrip
    // =========================================================================

    @Test
    @DisplayName("CpuComparisonResult competition ranking ties (1, 1, 3...) and badges are preserved losslessly")
    void testCpuComparisonResultCompetitionRankingTiesRoundtrip() throws Exception {
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 4, 1),
                new ProcessTask("P2", 1, 3, 2),
                new ProcessTask("P3", 2, 2, 1),
                new ProcessTask("P4", 3, 1, 3)
        );

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.fromProcesses(
                tasks,
                3,
                "Lower number = higher priority",
                2, 4, 8, 20
        );

        // Construct 6 responses where FCFS and SJF tie for rank 1 (avgWait = 2.500000000000)
        // Sequence: FCFS, SJF, Priority, RR, SRTF, MLFQ
        List<CpuResponse> responses = List.of(
                new CpuResponse("FCFS", 3, List.of(), List.of(), 2.5, 6.0, 0.4, 10, 5.5, 2.5),
                new CpuResponse("SJF", 3, List.of(), List.of(), 2.5, 5.5, 0.4, 10, 5.0, 2.5), // Ties FCFS on avgWait!
                new CpuResponse("Priority", 3, List.of(), List.of(), 3.5, 7.0, 0.4, 10, 6.5, 3.5), // Must be rank 3!
                new CpuResponse("RR", 3, List.of(), List.of(), 4.0, 7.5, 0.4, 10, 7.0, 4.0),
                new CpuResponse("SRTF", 3, List.of(), List.of(), 4.5, 8.0, 0.4, 10, 7.5, 4.5),
                new CpuResponse("MLFQ", 3, List.of(), List.of(), 5.0, 8.5, 0.4, 10, 8.0, 5.0)
        );

        CpuComparisonResult compResult = CpuComparisonResult.build(snapshot, responses);
        assertNotNull(compResult);

        // Verify competition ranks: FCFS=1, SJF=1, Priority=3 (standard 113 ranking)
        assertEquals(1, compResult.getEntry("FCFS").getRank());
        assertEquals(1, compResult.getEntry("SJF").getRank());
        assertEquals(3, compResult.getEntry("Priority").getRank());
        assertTrue(compResult.getEntry("FCFS").isBestWait());
        assertTrue(compResult.getEntry("SJF").isBestWait());

        // Map to Wire DTO
        CpuCompareResponseDto dto = DomainWireMapper.mapCpuComparisonResultToDto(compResult);
        assertNotNull(dto);
        assertEquals(6, dto.getEntries().size());

        // Verify wire DTO ranks before wire serialization
        CpuAlgorithmMetricEntryDto fcfsDto = dto.getEntries().get(0);
        CpuAlgorithmMetricEntryDto sjfDto = dto.getEntries().get(1);
        CpuAlgorithmMetricEntryDto prioDto = dto.getEntries().get(2);
        assertEquals(1, fcfsDto.getRank());
        assertEquals(1, sjfDto.getRank());
        assertEquals(3, prioDto.getRank());

        // Wire serialization & strict parsing
        String json = StrictJsonSerializer.toJson(dto);
        StrictElement parsed = StrictJsonParser.parse(json);
        CpuCompareResponseDto decodedDto = SchemaBinder.bindCpuCompareResponse(parsed.asObject("data"));

        // Verify decoded DTO
        assertEquals(6, decodedDto.getEntries().size());
        assertEquals(1, decodedDto.getEntries().get(0).getRank());
        assertEquals(1, decodedDto.getEntries().get(1).getRank());
        assertEquals(3, decodedDto.getEntries().get(2).getRank());
        assertTrue(Boolean.TRUE.equals(decodedDto.getEntries().get(0).getBestWait()));
        assertTrue(Boolean.TRUE.equals(decodedDto.getEntries().get(1).getBestWait()));
        assertFalse(Boolean.TRUE.equals(decodedDto.getEntries().get(2).getBestWait()));
        assertTrue(decodedDto.getBestWaitAlgorithms().contains("FCFS"));
        assertTrue(decodedDto.getBestWaitAlgorithms().contains("SJF"));

        // Verify configuration snapshot preserves all parameters
        assertEquals(3, decodedDto.getSnapshot().getQuantum());
        assertEquals("Lower number = higher priority", decodedDto.getSnapshot().getPriorityMode());
        assertEquals(2, decodedDto.getSnapshot().getMlfqQ0());
        assertEquals(4, decodedDto.getSnapshot().getMlfqQ1());
        assertEquals(8, decodedDto.getSnapshot().getMlfqQ2());
        assertEquals(20, decodedDto.getSnapshot().getMlfqBoost());
        assertEquals(4, decodedDto.getSnapshot().getProcesses().size());

        // Verify Domain restoration: DTO -> CpuComparisonResult preserves transmitted ranks & best badges
        CpuComparisonResult restoredResult = DomainWireMapper.mapDtoToCpuComparisonResult(decodedDto);
        assertNotNull(restoredResult);
        assertEquals(1, restoredResult.getEntry("FCFS").getRank());
        assertEquals(1, restoredResult.getEntry("SJF").getRank());
        assertEquals(3, restoredResult.getEntry("Priority").getRank());
        assertTrue(restoredResult.getEntry("FCFS").isBestWait());
        assertTrue(restoredResult.getEntry("SJF").isBestWait());
        assertFalse(restoredResult.getEntry("Priority").isBestWait());
        assertEquals(2.5, restoredResult.getEntry("FCFS").getAvgWait());
        assertEquals(2.5, restoredResult.getEntry("SJF").getAvgWait());
        assertEquals(3.5, restoredResult.getEntry("Priority").getAvgWait());
    }

    // =========================================================================
    // 5. CpuSimulationTrace Periodic Checkpoints Cadence (0 and 128) Roundtrip
    // =========================================================================

    @Test
    @DisplayName("CpuSimulationTrace checkpoint cadence (frame 0 and frame 128) and reason details map roundtrip")
    void testCpuSimulationTraceCheckpointCadenceRoundtrip() throws Exception {
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 5, 1),
                new ProcessTask("P2", 1, 4, 2)
        );

        CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.fromProcesses(
                tasks, "RR", 3, "Lower number = higher priority", 2, 4, 8, 20
        );

        // Frame 0: Initial frame (checkpointIndex = 0)
        Map<String, CpuSimulationProcessSnapshot> pSnapMap0 = new LinkedHashMap<>();
        pSnapMap0.put("P1", new CpuSimulationProcessSnapshot("P1", 0, 5, 1, 5, CpuSimulationProcessStatus.READY, 0, 3, -1, -1));
        pSnapMap0.put("P2", new CpuSimulationProcessSnapshot("P2", 1, 4, 2, 4, CpuSimulationProcessStatus.NOT_ARRIVED, 0, 0, -1, -1));

        CpuSimulationCheckpoint cp0 = new CpuSimulationCheckpoint(0, 0, pSnapMap0, null, List.of("P1"), List.of());

        Map<String, Object> reasonDetails = Map.of("quantum", 3, "action", "ARRIVE");
        CpuSimulationReason r0 = new CpuSimulationReason("ARRIVE", "P1", null, 0, 5, 3, 1, "P1 đã đến hệ thống.", reasonDetails);
        CpuSimulationEvent e0 = new CpuSimulationEvent(0, CpuSimulationEventType.ARRIVAL, "P1", r0);

        CpuSimulationDelta.ProcessStateDelta psd0 = new CpuSimulationDelta.ProcessStateDelta("P1", 5, CpuSimulationProcessStatus.READY, 0, 3, -1, -1);
        CpuSimulationQueueOperation qo0 = CpuSimulationQueueOperation.addTail(0, "P1");
        CpuSimulationDelta delta0 = new CpuSimulationDelta(List.of(psd0), List.of(qo0), null);

        CpuSimulationFrame frame0 = new CpuSimulationFrame(0, 0, List.of(e0), null, delta0, 0);

        // Frame 1: Intermediate frame (checkpointIndex = -1)
        CpuSimulationReason r1 = new CpuSimulationReason("DISPATCH", "P1", null, 0, 5, 3, 1, "Điều phối P1 chạy.", Map.of());
        CpuSimulationEvent e1 = new CpuSimulationEvent(0, CpuSimulationEventType.DISPATCH, "P1", r1);
        CpuSimulationDelta.ProcessStateDelta psd1 = new CpuSimulationDelta.ProcessStateDelta("P1", 5, CpuSimulationProcessStatus.RUNNING, 0, 3, 0, -1);
        CpuSimulationDelta delta1 = new CpuSimulationDelta(List.of(psd1), List.of(), "P1");
        CpuSimulationFrame frame1 = new CpuSimulationFrame(1, 0, List.of(e1), "P1", delta1, -1);

        // Frame 128: Periodic checkpoint milestone (checkpointIndex = 1)
        Map<String, CpuSimulationProcessSnapshot> pSnapMap128 = new LinkedHashMap<>();
        pSnapMap128.put("P1", new CpuSimulationProcessSnapshot("P1", 0, 5, 1, 2, CpuSimulationProcessStatus.READY, 0, 3, 0, -1));
        pSnapMap128.put("P2", new CpuSimulationProcessSnapshot("P2", 1, 4, 2, 1, CpuSimulationProcessStatus.READY, 0, 3, 3, -1));
        CpuSimulationCheckpoint cp1 = new CpuSimulationCheckpoint(128, 128, pSnapMap128, "P1", List.of("P2"), List.of());

        CpuSimulationReason r128 = new CpuSimulationReason("QUANTUM_EXPIRED", "P1", "P2", 0, 2, 3, 1, "Hết quantum.", Map.of("quantum", 3));
        CpuSimulationEvent e128 = new CpuSimulationEvent(128, CpuSimulationEventType.QUANTUM_EXPIRED, "P1", r128);
        CpuSimulationDelta delta128 = new CpuSimulationDelta(List.of(), List.of(), "P1");
        CpuSimulationFrame frame128 = new CpuSimulationFrame(128, 128, List.of(e128), "P1", delta128, 1);

        CpuResponse cpuResp = new CpuResponse("RR", 3, List.of(), List.of(), 2.0, 7.0, 0.2, 9, 6.0, 1.0);

        CpuSimulationTrace originalTrace = new CpuSimulationTrace(
                snapshot,
                List.of(frame0, frame1, frame128),
                List.of(cp0, cp1),
                cpuResp,
                3,
                cp0.getCellCount() + cp1.getCellCount(),
                150L
        );

        // Map to Wire DTO
        CpuTraceResponseDto dto = DomainWireMapper.mapCpuSimulationTraceToDto(originalTrace);
        assertNotNull(dto);
        assertEquals(3, dto.getFrames().size());
        assertEquals(2, dto.getCheckpoints().size());

        // Wire serialization & strict parsing
        String json = StrictJsonSerializer.toJson(dto);
        StrictElement parsed = StrictJsonParser.parse(json);
        CpuTraceResponseDto decodedDto = SchemaBinder.bindCpuTraceResponse(parsed.asObject("data"));

        // Map back to Domain
        CpuSimulationTrace roundtrippedTrace = DomainWireMapper.mapDtoToCpuSimulationTrace(decodedDto);
        assertNotNull(roundtrippedTrace);
        assertEquals(3, roundtrippedTrace.getFrameCount());
        assertEquals(2, roundtrippedTrace.getCheckpoints().size());

        // Verify Checkpoint cadence
        assertEquals(0, roundtrippedTrace.getFrame(0).getCheckpointIndex());
        assertEquals(-1, roundtrippedTrace.getFrame(1).getCheckpointIndex());
        assertEquals(1, roundtrippedTrace.getFrame(2).getCheckpointIndex());
        assertEquals(128, roundtrippedTrace.getFrame(2).getIndex());

        assertEquals(0, roundtrippedTrace.getCheckpoints().get(0).getFrameIndex());
        assertEquals(128, roundtrippedTrace.getCheckpoints().get(1).getFrameIndex());

        // Verify reason details map roundtrip
        CpuSimulationReason decodedR0 = roundtrippedTrace.getFrame(0).getEvents().get(0).reason();
        assertEquals("ARRIVE", decodedR0.getCode());
        assertNotNull(decodedR0.getDetails());
        assertEquals(3, ((Number) decodedR0.getDetails().get("quantum")).intValue());
        assertEquals("ARRIVE", decodedR0.getDetails().get("action"));
    }

    // =========================================================================
    // 6. Dataset CPU Config Roundtrip (Preserve Unused Fields & Arrival=0 Valid)
    // =========================================================================

    @Test
    @DisplayName("CpuInput preserves all unused config parameters and validates arrival=0 without error")
    void testCpuConfigUnusedFieldsAndArrivalZeroValid() throws Exception {
        // Algorithm FCFS does not use quantum, priorityMode, mlfq parameters,
        // but all must be preserved during dataset roundtrip!
        List<ProcessInputDto> procs = List.of(
                new ProcessInputDto("P1", 0, 5, 1), // arrival = 0 is strictly valid!
                new ProcessInputDto("P2", 2, 3, 2),
                new ProcessInputDto("P3", 4, 1, 3),
                new ProcessInputDto("P4", 6, 2, 1)
        );

        CpuInputDto inputDto = new CpuInputDto(
                "FCFS",
                procs,
                5,                                   // quantum (unused by FCFS)
                "Higher number = higher priority",  // priorityMode (unused by FCFS, valid enum)
                3,                                   // mlfqQ0 (unused by FCFS)
                6,                                   // mlfqQ1 (unused by FCFS)
                12,                                  // mlfqQ2 (unused by FCFS)
                30                                   // mlfqBoost (unused by FCFS)
        );

        String json = StrictJsonSerializer.toJson(inputDto);
        StrictElement parsed = StrictJsonParser.parse(json);
        CpuInputDto boundDto = SchemaBinder.bindCpuInput(parsed.asObject("payload"), "payload");

        assertNotNull(boundDto);
        assertEquals("FCFS", boundDto.getAlgorithm());
        assertEquals(0, boundDto.getProcesses().get(0).getArrival(), "Arrival time 0 must be accepted and preserved!");
        assertEquals(5, boundDto.getQuantum(), "Unused quantum must be preserved!");
        assertEquals("Higher number = higher priority", boundDto.getPriorityMode(), "Unused priorityMode must be preserved!");
        assertEquals(3, boundDto.getMlfqQ0(), "Unused mlfqQ0 must be preserved!");
        assertEquals(6, boundDto.getMlfqQ1(), "Unused mlfqQ1 must be preserved!");
        assertEquals(12, boundDto.getMlfqQ2(), "Unused mlfqQ2 must be preserved!");
        assertEquals(30, boundDto.getMlfqBoost(), "Unused mlfqBoost must be preserved!");
    }

    @Test
    @DisplayName("CpuInput strictly rejects invented priorityMode like HIGHER_HIGHER")
    void testCpuInputRejectsInventedPriorityMode() {
        String invalidJson = """
                {
                    "algorithm": "FCFS",
                    "processes": [
                        {"name": "P1", "arrival": 0, "burst": 1, "priority": 1},
                        {"name": "P2", "arrival": 1, "burst": 1, "priority": 1},
                        {"name": "P3", "arrival": 2, "burst": 1, "priority": 1},
                        {"name": "P4", "arrival": 3, "burst": 1, "priority": 1}
                    ],
                    "priorityMode": "HIGHER_HIGHER"
                }
                """;
        assertThrows(ProtocolSyntaxException.class, () -> {
            StrictElement parsed = StrictJsonParser.parse(invalidJson);
            SchemaBinder.bindCpuInput(parsed.asObject("payload"), "payload");
        });
    }

    // =========================================================================
    // 7. PublicProfile Zero Secrets Roundtrip
    // =========================================================================

    @Test
    @DisplayName("PublicProfile strictly never serializes password, hash, or salt from legacy User")
    void testPublicProfileZeroSecretsRoundtrip() throws Exception {
        User legacyUser = new User("alice", "secret_hash_salt_123456789", "Alice Nguyen", "Nữ", "1995-05-15");
        String userId = UUID.randomUUID().toString();

        PublicProfileDto profile = DomainWireMapper.mapUserToPublicProfile(legacyUser, userId);
        assertNotNull(profile);
        assertEquals(userId, profile.getUserId());
        assertEquals("alice", profile.getUsername());
        assertEquals("Alice Nguyen", profile.getFullName());
        assertEquals("Nữ", profile.getGender());
        assertEquals("1995-05-15", profile.getDob());

        // Verify JSON string has zero secrets
        String json = StrictJsonSerializer.toJson(profile);
        assertFalse(json.contains("secret_hash_salt"), "Wire JSON must NEVER contain password value!");
        assertFalse(json.toLowerCase().contains("password"), "Wire JSON must NEVER have password field!");
        assertFalse(json.toLowerCase().contains("salt"), "Wire JSON must NEVER have salt field!");
        assertFalse(json.toLowerCase().contains("hash"), "Wire JSON must NEVER have hash field!");

        // Roundtrip strict parsing
        StrictElement parsed = StrictJsonParser.parse(json);
        PublicProfileDto boundProfile = SchemaBinder.bindPublicProfile(parsed.asObject("profile"));
        assertEquals(userId, boundProfile.getUserId());
        assertEquals("alice", boundProfile.getUsername());
        assertEquals("Alice Nguyen", boundProfile.getFullName());
    }
}
