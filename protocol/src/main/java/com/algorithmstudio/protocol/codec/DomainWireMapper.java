package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.model.*;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.cpu.*;
import com.algorithmstudio.protocol.dto.graph.*;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.service.graph.*;

import java.util.*;

/**
 * Lossless bidirectional mapper between domain models and protocol wire DTOs.
 * Preserves GraphResponse transient content, edge/pathEdge IDs, real graph/CPU enums,
 * CPU trace periodic checkpoints (frame 0, 128...), and comparison ranking ties.
 */
public final class DomainWireMapper {

    private DomainWireMapper() {}

    // =========================================================================
    // Graph Mappings
    // =========================================================================

    public static GraphSolveResponseDto mapGraphSolveResultToDto(GraphSolveResult result) {
        if (result == null) return null;

        List<GraphEdgeWireDto> wireEdges = new ArrayList<>(result.edges().size());
        for (GraphEdge e : result.edges()) {
            wireEdges.add(new GraphEdgeWireDto(e.id(), e.u(), e.v(), e.weight()));
        }

        return new GraphSolveResponseDto(
                result.status().name(),
                result.algorithm(),
                result.mode(),
                result.source(),
                result.destination(),
                result.nodes(),
                wireEdges,
                result.path(),
                result.pathEdgeIds(),
                result.totalCost(),
                result.heuristicMinWeight(),
                result.message()
        );
    }

    public static GraphSolveResult mapDtoToGraphSolveResult(GraphSolveResponseDto dto) {
        if (dto == null) return null;

        List<GraphEdge> edges = new ArrayList<>(dto.getEdges().size());
        for (GraphEdgeWireDto e : dto.getEdges()) {
            edges.add(new GraphEdge(e.getId(), e.getU(), e.getV(), e.getWeight()));
        }

        GraphSolveStatus status = GraphSolveStatus.valueOf(dto.getStatus());
        long hMin = dto.getHeuristicMinWeight() != null ? dto.getHeuristicMinWeight() : 0L;

        return new GraphSolveResult(
                status,
                dto.getAlgorithm(),
                dto.getMode(),
                dto.getSource(),
                dto.getDestination(),
                dto.getNodes(),
                edges,
                dto.getPath(),
                dto.getPathEdgeIds(),
                dto.getTotalCost(),
                hMin,
                dto.getMessage()
        );
    }

    public static GraphSolveResponseDto mapGraphResponseToDto(GraphResponse resp) {
        if (resp == null) return null;
        if (resp.getSolveResult() != null) {
            return mapGraphSolveResultToDto(resp.getSolveResult());
        }

        List<GraphEdgeWireDto> edges = new ArrayList<>();
        if (resp.getEdges() != null) {
            for (int i = 0; i < resp.getEdges().size(); i++) {
                Object[] tuple = resp.getEdges().get(i);
                edges.add(new GraphEdgeWireDto(i, String.valueOf(tuple[0]), String.valueOf(tuple[1]), ((Number) tuple[2]).intValue()));
            }
        }

        return new GraphSolveResponseDto(
                resp.getStatus() != null ? resp.getStatus() : "FOUND",
                resp.getAlgorithm(),
                resp.getMode(),
                resp.getSource(),
                resp.getDestination(),
                resp.getNodes(),
                edges,
                resp.getPath(),
                resp.getPathEdgeIds(),
                resp.getTotalCost(),
                null,
                ""
        );
    }

    public static GraphResponse mapDtoToGraphResponse(GraphSolveResponseDto dto) {
        if (dto == null) return null;
        GraphSolveResult solveResult = mapDtoToGraphSolveResult(dto);
        return GraphResponse.fromSolveResult(solveResult);
    }

    public static GraphTraceResponseDto mapGraphTraceToDto(GraphTrace trace) {
        if (trace == null) return null;

        GraphSolveResponseDto solveDto = mapGraphSolveResultToDto(trace.solveResult());
        List<GraphTraceFrameDto> frameDtos = new ArrayList<>(trace.getFrameCount());

        for (GraphTraceFrame frame : trace.frames()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.util.concurrent.CancellationException("Mapping mô phỏng đồ thị bị ngắt.");
            }
            GraphEdgeWireDto curEdge = null;
            if (frame.currentEdge() != null) {
                curEdge = new GraphEdgeWireDto(frame.currentEdge().id(), frame.currentEdge().u(), frame.currentEdge().v(), frame.currentEdge().weight());
            }

            Map<String, GraphVertexStateDto> vStateDtos = new LinkedHashMap<>();
            for (Map.Entry<String, GraphVertexState> entry : frame.vertexStates().entrySet()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping trạng thái đỉnh đồ thị bị ngắt.");
                }
                GraphVertexState vs = entry.getValue();
                vStateDtos.put(entry.getKey(), new GraphVertexStateDto(
                        vs.vertex(),
                        vs.status().name(),
                        vs.g(),
                        vs.h(),
                        vs.f(),
                        vs.parentVertex(),
                        vs.parentEdgeId(),
                        vs.reachableToGoal()
                ));
            }

            List<GraphFrontierItemDto> fDtos = new ArrayList<>(frame.frontier().size());
            for (GraphFrontierItem fi : frame.frontier()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping frontier đồ thị bị ngắt.");
                }
                fDtos.add(new GraphFrontierItemDto(
                        fi.vertex(),
                        fi.vertexIndex(),
                        fi.priority(),
                        fi.g(),
                        fi.h(),
                        fi.f(),
                        fi.parentVertex(),
                        fi.parentEdgeId()
                ));
            }

            frameDtos.add(new GraphTraceFrameDto(
                    frame.frameIndex(),
                    frame.type().name(),
                    frame.currentVertex(),
                    curEdge,
                    frame.decision().name(),
                    frame.candidateG(),
                    frame.candidateF(),
                    vStateDtos,
                    fDtos,
                    frame.reconstructedPath(),
                    frame.reconstructedEdgeIds(),
                    frame.explanation(),
                    frame.totalCostSoFar()
            ));
        }

        GraphTraceOptionsDto optDto = new GraphTraceOptionsDto(
                trace.options().maxVertices(),
                trace.options().maxEdges(),
                trace.options().maxFrames()
        );

        return new GraphTraceResponseDto(solveDto, frameDtos, optDto);
    }

    public static GraphTrace mapDtoToGraphTrace(GraphTraceResponseDto dto) {
        if (dto == null) return null;

        GraphSolveResult solveResult = mapDtoToGraphSolveResult(dto.getSolveResult());
        List<GraphTraceFrame> frames = new ArrayList<>(dto.getFrames().size());

        for (GraphTraceFrameDto fDto : dto.getFrames()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.util.concurrent.CancellationException("Mapping khung hình đồ thị bị ngắt.");
            }
            GraphEdge curEdge = null;
            if (fDto.getCurrentEdge() != null) {
                curEdge = new GraphEdge(fDto.getCurrentEdge().getId(), fDto.getCurrentEdge().getU(), fDto.getCurrentEdge().getV(), fDto.getCurrentEdge().getWeight());
            }

            Map<String, GraphVertexState> vStates = new LinkedHashMap<>();
            for (Map.Entry<String, GraphVertexStateDto> entry : fDto.getVertexStates().entrySet()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping trạng thái đỉnh đồ thị từ DTO bị ngắt.");
                }
                GraphVertexStateDto vsd = entry.getValue();
                vStates.put(entry.getKey(), new GraphVertexState(
                        vsd.getVertex(),
                        GraphVertexStatus.valueOf(vsd.getStatus()),
                        vsd.getG(),
                        vsd.getH(),
                        vsd.getF(),
                        vsd.getParentVertex(),
                        vsd.getParentEdgeId(),
                        vsd.isReachableToGoal()
                ));
            }

            List<GraphFrontierItem> frontier = new ArrayList<>(fDto.getFrontier().size());
            for (GraphFrontierItemDto fid : fDto.getFrontier()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping frontier đồ thị từ DTO bị ngắt.");
                }
                frontier.add(new GraphFrontierItem(
                        fid.getVertex(),
                        fid.getVertexIndex(),
                        fid.getPriority(),
                        fid.getG(),
                        fid.getH(),
                        fid.getF(),
                        fid.getParentVertex(),
                        fid.getParentEdgeId()
                ));
            }

            frames.add(new GraphTraceFrame(
                    fDto.getFrameIndex(),
                    GraphTraceFrameType.valueOf(fDto.getType()),
                    fDto.getCurrentVertex(),
                    curEdge,
                    GraphEdgeDecision.valueOf(fDto.getDecision()),
                    fDto.getCandidateG(),
                    fDto.getCandidateF(),
                    vStates,
                    frontier,
                    fDto.getReconstructedPath(),
                    fDto.getReconstructedEdgeIds(),
                    fDto.getExplanation(),
                    fDto.getTotalCostSoFar()
            ));
        }

        GraphTraceOptions options = new GraphTraceOptions(
                dto.getOptions().getMaxVertices(),
                dto.getOptions().getMaxEdges(),
                dto.getOptions().getMaxFrames()
        );

        return new GraphTrace(solveResult, frames, options);
    }

    // =========================================================================
    // CPU Mappings
    // =========================================================================

    public static CpuScheduleResponseDto mapCpuResponseToDto(CpuResponse res) {
        if (res == null) return null;

        List<GanttSegmentDto> segDtos = new ArrayList<>(res.getSegments().size());
        for (GanttSegment s : res.getSegments()) {
            segDtos.add(new GanttSegmentDto(s.getName(), s.getStart(), s.getEnd()));
        }

        List<ProcessMetricDto> metricDtos = new ArrayList<>(res.getMetrics().size());
        for (ProcessMetric m : res.getMetrics()) {
            metricDtos.add(new ProcessMetricDto(
                    m.getProcessName(),
                    m.getCompletion(),
                    m.getWaiting(),
                    m.getTurnaround(),
                    m.getResponse(),
                    m.getArrival(),
                    m.getBurst(),
                    m.getPriority(),
                    m.getFirstStart()
            ));
        }

        return new CpuScheduleResponseDto(
                res.getAlgorithm(),
                res.getQuantum(),
                segDtos,
                metricDtos,
                res.getAvgWait(),
                res.getAvgCompletion(),
                res.getAvgTurnaround(),
                res.getAvgResponse(),
                res.getThroughput(),
                res.getMakespan()
        );
    }

    public static CpuResponse mapDtoToCpuResponse(CpuScheduleResponseDto dto) {
        if (dto == null) return null;

        List<GanttSegment> segs = new ArrayList<>(dto.getSegments().size());
        for (GanttSegmentDto s : dto.getSegments()) {
            segs.add(new GanttSegment(s.getName(), s.getStart(), s.getEnd()));
        }

        List<ProcessMetric> metrics = new ArrayList<>(dto.getMetrics().size());
        for (ProcessMetricDto m : dto.getMetrics()) {
            metrics.add(new ProcessMetric(
                    m.getProcessName(),
                    m.getArrival() != null ? m.getArrival() : 0,
                    m.getBurst() != null ? m.getBurst() : 1,
                    m.getPriority() != null ? m.getPriority() : 1,
                    m.getCompletion(),
                    m.getWaiting(),
                    m.getFirstStart() != null ? m.getFirstStart() : 0,
                    m.getTurnaround(),
                    m.getResponse()
            ));
        }

        return new CpuResponse(
                dto.getAlgorithm(),
                dto.getQuantum(),
                segs,
                metrics,
                dto.getAvgWait(),
                dto.getAvgCompletion(),
                dto.getThroughput(),
                dto.getMakespan(),
                dto.getAvgTurnaround(),
                dto.getAvgResponse()
        );
    }

    public static CpuCompareResponseDto mapCpuComparisonResultToDto(CpuComparisonResult compResult) {
        if (compResult == null) return null;

        List<CpuAlgorithmMetricEntryDto> entryDtos = new ArrayList<>(compResult.getChartEntries().size());
        for (CpuAlgorithmMetricEntry entry : compResult.getChartEntries()) {
            entryDtos.add(new CpuAlgorithmMetricEntryDto(
                    entry.getAlgorithm(),
                    entry.getAvgWait(),
                    entry.getAvgTurnaround(),
                    entry.getAvgResponse(),
                    entry.getMakespan(),
                    entry.getThroughput(),
                    entry.getRank(),
                    Collections.emptyList(),
                    Collections.emptyList(),
                    entry.getAvgCompletion(),
                    entry.isBestWait(),
                    entry.isBestTurnaround()
            ));
        }

        CpuComparisonSnapshot snap = compResult.getSnapshot();
        List<CpuSimulationProcessSnapshotDto> procDtos = new ArrayList<>(snap.getProcessCount());
        for (CpuComparisonSnapshot.SnapshotProcess p : snap.getSnapshotProcesses()) {
            procDtos.add(new CpuSimulationProcessSnapshotDto(
                    p.name(), p.arrival(), p.burst(), p.priority(), p.burst(),
                    "NOT_ARRIVED", -1, -1, -1, -1
            ));
        }

        CpuSimulationSnapshotDto snapDto = new CpuSimulationSnapshotDto(
                "COMPARE",
                snap.getQuantum(),
                snap.getPriorityMode(),
                snap.getMlfqQ0(),
                snap.getMlfqQ1(),
                snap.getMlfqQ2(),
                snap.getMlfqBoost(),
                procDtos
        );

        List<String> bestWait = compResult.getBestWaitEntries().stream().map(CpuAlgorithmMetricEntry::getAlgorithm).toList();
        List<String> bestTat = compResult.getBestTurnaroundEntries().stream().map(CpuAlgorithmMetricEntry::getAlgorithm).toList();

        return new CpuCompareResponseDto(
                entryDtos,
                snapDto,
                compResult.getMinWait(),
                compResult.getMinTurnaround(),
                compResult.getMaxWait(),
                compResult.getMaxTurnaround(),
                bestWait,
                bestTat
        );
    }

    public static CpuComparisonResult mapDtoToCpuComparisonResult(CpuCompareResponseDto dto) {
        if (dto == null) return null;

        List<CpuSimulationProcessSnapshotDto> procDtos = dto.getSnapshot().getProcesses();
        List<ProcessTask> tasks = new ArrayList<>(procDtos.size());
        for (CpuSimulationProcessSnapshotDto p : procDtos) {
            tasks.add(new ProcessTask(p.getName(), p.getArrival(), p.getBurst(), p.getPriority()));
        }

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.fromProcesses(
                tasks,
                dto.getSnapshot().getQuantum() != null ? dto.getSnapshot().getQuantum() : CpuInputDto.DEFAULT_QUANTUM,
                dto.getSnapshot().getPriorityMode() != null ? dto.getSnapshot().getPriorityMode() : CpuSimulationSnapshot.DEFAULT_PRIORITY_MODE,
                dto.getSnapshot().getMlfqQ0() != null ? dto.getSnapshot().getMlfqQ0() : CpuInputDto.DEFAULT_MLFQ_Q0,
                dto.getSnapshot().getMlfqQ1() != null ? dto.getSnapshot().getMlfqQ1() : CpuInputDto.DEFAULT_MLFQ_Q1,
                dto.getSnapshot().getMlfqQ2() != null ? dto.getSnapshot().getMlfqQ2() : CpuInputDto.DEFAULT_MLFQ_Q2,
                dto.getSnapshot().getMlfqBoost() != null ? dto.getSnapshot().getMlfqBoost() : CpuInputDto.DEFAULT_MLFQ_BOOST
        );

        List<CpuAlgorithmMetricEntry> chartEntries = new ArrayList<>(dto.getEntries().size());
        for (CpuAlgorithmMetricEntryDto eDto : dto.getEntries()) {
            int stableIdx = CpuComparisonSnapshot.STABLE_ALGORITHMS.indexOf(eDto.getAlgorithm());
            if (stableIdx < 0) {
                throw new IllegalArgumentException("Thuật toán so sánh không thuộc 6 thuật toán chuẩn: " + eDto.getAlgorithm());
            }
            chartEntries.add(new CpuAlgorithmMetricEntry(
                    eDto.getAlgorithm(),
                    stableIdx,
                    eDto.getAvgWait(),
                    eDto.getAvgTurnaround(),
                    eDto.getAvgResponse(),
                    eDto.getAvgCompletion() != null ? eDto.getAvgCompletion() : 0.0,
                    eDto.getThroughput(),
                    eDto.getMakespan(),
                    eDto.getRank(),
                    Boolean.TRUE.equals(eDto.getBestWait()),
                    Boolean.TRUE.equals(eDto.getBestTurnaround())
            ));
        }

        List<CpuAlgorithmMetricEntry> rankedEntries = new ArrayList<>(chartEntries);
        rankedEntries.sort(Comparator
                .comparingInt(CpuAlgorithmMetricEntry::getRank)
                .thenComparingInt(CpuAlgorithmMetricEntry::getStableIndex)
        );

        return CpuComparisonResult.restore(
                snapshot,
                chartEntries,
                rankedEntries,
                dto.getMinWait(),
                dto.getMinTurnaround(),
                dto.getMaxWait(),
                dto.getMaxTurnaround()
        );
    }

    public static CpuTraceResponseDto mapCpuSimulationTraceToDto(CpuSimulationTrace trace) {
        if (trace == null) return null;

        CpuSimulationSnapshot snap = trace.getSnapshot();
        List<CpuSimulationProcessSnapshotDto> procDtos = new ArrayList<>(snap.getProcessCount());
        for (CpuSimulationSnapshot.SnapshotProcess p : snap.getSnapshotProcesses()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.util.concurrent.CancellationException("Mapping snapshot processes bị ngắt.");
            }
            procDtos.add(new CpuSimulationProcessSnapshotDto(
                    p.name(), p.arrival(), p.burst(), p.priority(), p.burst(),
                    "NOT_ARRIVED", -1, -1, -1, -1
            ));
        }

        CpuSimulationSnapshotDto snapDto = new CpuSimulationSnapshotDto(
                snap.getAlgorithm(),
                snap.getQuantum(),
                snap.getPriorityMode(),
                snap.getMlfqQ0(),
                snap.getMlfqQ1(),
                snap.getMlfqQ2(),
                snap.getMlfqBoost(),
                procDtos
        );

        List<CpuSimulationFrameDto> frameDtos = new ArrayList<>(trace.getFrameCount());
        for (CpuSimulationFrame frame : trace.getFrames()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.util.concurrent.CancellationException("Mapping mô phỏng CPU bị ngắt.");
            }
            List<CpuSimulationEventDto> eDtos = new ArrayList<>(frame.getEvents().size());
            for (CpuSimulationEvent e : frame.getEvents()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping events bị ngắt.");
                }
                CpuSimulationReason r = e.reason();
                CpuSimulationReasonDto rDto = new CpuSimulationReasonDto(
                        r.getCode(),
                        r.getTargetProcess(),
                        r.getSecondaryProcess(),
                        r.getQueueIndex(),
                        r.getRemainingBurst(),
                        r.getQuantum(),
                        r.getPriority(),
                        r.getDescription(),
                        r.getDetails()
                );
                eDtos.add(new CpuSimulationEventDto(e.timestamp(), e.type().name(), e.processName(), rDto));
            }

            CpuSimulationDelta delta = frame.getDelta();
            List<ProcessStateDeltaDto> pDeltas = new ArrayList<>(delta.getProcessDeltas().size());
            for (CpuSimulationDelta.ProcessStateDelta psd : delta.getProcessDeltas()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping process deltas bị ngắt.");
                }
                pDeltas.add(new ProcessStateDeltaDto(
                        psd.name(),
                        psd.remainingBurst(),
                        psd.status().name(),
                        psd.currentQueue(),
                        psd.remainingQuantum(),
                        psd.firstStart(),
                        psd.completionTime()
                ));
            }

            List<CpuSimulationQueueOperationDto> qOps = new ArrayList<>(delta.getQueueOperations().size());
            for (CpuSimulationQueueOperation qo : delta.getQueueOperations()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping queue ops bị ngắt.");
                }
                qOps.add(new CpuSimulationQueueOperationDto(
                        qo.getQueueIndex(),
                        qo.getType().name(),
                        qo.getProcessName(),
                        qo.getProcessNames()
                ));
            }

            CpuSimulationDeltaDto deltaDto = new CpuSimulationDeltaDto(pDeltas, qOps, delta.getRunningProcess());

            frameDtos.add(new CpuSimulationFrameDto(
                    frame.getIndex(),
                    frame.getTimestamp(),
                    eDtos,
                    frame.getRunningProcess(),
                    deltaDto,
                    frame.getCheckpointIndex()
            ));
        }

        List<CpuSimulationCheckpointDto> cpDtos = new ArrayList<>(trace.getCheckpointCount());
        for (CpuSimulationCheckpoint cp : trace.getCheckpoints()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.util.concurrent.CancellationException("Mapping checkpoints bị ngắt.");
            }
            Map<String, CpuSimulationProcessSnapshotDto> pSnapMap = new LinkedHashMap<>();
            for (Map.Entry<String, CpuSimulationProcessSnapshot> entry : cp.getProcessSnapshots().entrySet()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping process snapshots bị ngắt.");
                }
                CpuSimulationProcessSnapshot s = entry.getValue();
                pSnapMap.put(entry.getKey(), new CpuSimulationProcessSnapshotDto(
                        s.name(),
                        s.arrival(),
                        s.burst(),
                        s.priority(),
                        s.remainingBurst(),
                        s.status().name(),
                        s.currentQueue(),
                        s.remainingQuantum(),
                        s.firstStart(),
                        s.completionTime()
                ));
            }

            cpDtos.add(new CpuSimulationCheckpointDto(
                    cp.getFrameIndex(),
                    cp.getTimestamp(),
                    pSnapMap,
                    cp.getRunningProcess(),
                    cp.getReadyQueue(),
                    cp.getMlfqQueues(),
                    cp.getCellCount()
            ));
        }

        CpuScheduleResponseDto respDto = mapCpuResponseToDto(trace.getResponse());

        return new CpuTraceResponseDto(
                snapDto,
                frameDtos,
                cpDtos,
                respDto,
                trace.getTotalOperations(),
                trace.getTotalCheckpointCells(),
                trace.getTotalReasonCharacters()
        );
    }

    public static CpuSimulationTrace mapDtoToCpuSimulationTrace(CpuTraceResponseDto dto) {
        if (dto == null) return null;

        List<ProcessTask> tasks = new ArrayList<>(dto.getSnapshot().getProcesses().size());
        for (CpuSimulationProcessSnapshotDto p : dto.getSnapshot().getProcesses()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.util.concurrent.CancellationException("Mapping tasks bị ngắt.");
            }
            tasks.add(new ProcessTask(p.getName(), p.getArrival(), p.getBurst(), p.getPriority()));
        }

        CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.fromProcesses(
                tasks,
                dto.getSnapshot().getAlgorithm(),
                dto.getSnapshot().getQuantum() != null ? dto.getSnapshot().getQuantum() : CpuInputDto.DEFAULT_QUANTUM,
                dto.getSnapshot().getPriorityMode(),
                dto.getSnapshot().getMlfqQ0() != null ? dto.getSnapshot().getMlfqQ0() : CpuInputDto.DEFAULT_MLFQ_Q0,
                dto.getSnapshot().getMlfqQ1() != null ? dto.getSnapshot().getMlfqQ1() : CpuInputDto.DEFAULT_MLFQ_Q1,
                dto.getSnapshot().getMlfqQ2() != null ? dto.getSnapshot().getMlfqQ2() : CpuInputDto.DEFAULT_MLFQ_Q2,
                dto.getSnapshot().getMlfqBoost() != null ? dto.getSnapshot().getMlfqBoost() : CpuInputDto.DEFAULT_MLFQ_BOOST
        );

        List<CpuSimulationFrame> frames = new ArrayList<>(dto.getFrames().size());
        for (CpuSimulationFrameDto fDto : dto.getFrames()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.util.concurrent.CancellationException("Mapping frames từ DTO bị ngắt.");
            }
            List<CpuSimulationEvent> events = new ArrayList<>(fDto.getEvents().size());
            for (CpuSimulationEventDto eDto : fDto.getEvents()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping events từ DTO bị ngắt.");
                }
                CpuSimulationReasonDto rDto = eDto.getReason();
                CpuSimulationReason reason = new CpuSimulationReason(
                        rDto.getCode(),
                        rDto.getTargetProcess(),
                        rDto.getSecondaryProcess(),
                        rDto.getQueueIndex(),
                        rDto.getRemainingBurst(),
                        rDto.getQuantum(),
                        rDto.getPriority(),
                        rDto.getDescription(),
                        rDto.getDetails()
                );
                events.add(new CpuSimulationEvent(eDto.getTimestamp(), CpuSimulationEventType.valueOf(eDto.getType()), eDto.getProcessName(), reason));
            }

            CpuSimulationDeltaDto dDto = fDto.getDelta();
            List<CpuSimulationDelta.ProcessStateDelta> pDeltas = new ArrayList<>(dDto.getProcessDeltas().size());
            for (ProcessStateDeltaDto psd : dDto.getProcessDeltas()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping process deltas từ DTO bị ngắt.");
                }
                pDeltas.add(new CpuSimulationDelta.ProcessStateDelta(
                        psd.getName(),
                        psd.getRemainingBurst(),
                        CpuSimulationProcessStatus.valueOf(psd.getStatus()),
                        psd.getCurrentQueue(),
                        psd.getRemainingQuantum(),
                        psd.getFirstStart(),
                        psd.getCompletionTime()
                ));
            }

            List<CpuSimulationQueueOperation> qOps = new ArrayList<>(dDto.getQueueOperations().size());
            for (CpuSimulationQueueOperationDto qod : dDto.getQueueOperations()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping queue ops từ DTO bị ngắt.");
                }
                CpuSimulationQueueOperation.Type type = CpuSimulationQueueOperation.Type.valueOf(qod.getType());
                if (type == CpuSimulationQueueOperation.Type.CLEAR_AND_SET) {
                    qOps.add(CpuSimulationQueueOperation.clearAndSet(qod.getQueueIndex(), qod.getProcessNames()));
                } else if (type == CpuSimulationQueueOperation.Type.ADD_TAIL) {
                    qOps.add(CpuSimulationQueueOperation.addTail(qod.getQueueIndex(), qod.getProcessName()));
                } else if (type == CpuSimulationQueueOperation.Type.ADD_HEAD) {
                    qOps.add(CpuSimulationQueueOperation.addHead(qod.getQueueIndex(), qod.getProcessName()));
                } else if (type == CpuSimulationQueueOperation.Type.POLL_HEAD) {
                    qOps.add(CpuSimulationQueueOperation.pollHead(qod.getQueueIndex(), qod.getProcessName()));
                } else if (type == CpuSimulationQueueOperation.Type.REMOVE) {
                    qOps.add(CpuSimulationQueueOperation.remove(qod.getQueueIndex(), qod.getProcessName()));
                }
            }

            CpuSimulationDelta delta = new CpuSimulationDelta(pDeltas, qOps, dDto.getRunningProcess());

            frames.add(new CpuSimulationFrame(
                    fDto.getIndex(),
                    fDto.getTimestamp(),
                    events,
                    fDto.getRunningProcess(),
                    delta,
                    fDto.getCheckpointIndex()
            ));
        }

        List<CpuSimulationCheckpoint> checkpoints = new ArrayList<>(dto.getCheckpoints().size());
        for (CpuSimulationCheckpointDto cpd : dto.getCheckpoints()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.util.concurrent.CancellationException("Mapping checkpoints từ DTO bị ngắt.");
            }
            Map<String, CpuSimulationProcessSnapshot> pSnapMap = new LinkedHashMap<>();
            for (Map.Entry<String, CpuSimulationProcessSnapshotDto> entry : cpd.getProcessSnapshots().entrySet()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping process snapshots từ DTO bị ngắt.");
                }
                CpuSimulationProcessSnapshotDto s = entry.getValue();
                pSnapMap.put(entry.getKey(), new CpuSimulationProcessSnapshot(
                        s.getName(),
                        s.getArrival(),
                        s.getBurst(),
                        s.getPriority(),
                        s.getRemainingBurst(),
                        CpuSimulationProcessStatus.valueOf(s.getStatus()),
                        s.getCurrentQueue(),
                        s.getRemainingQuantum(),
                        s.getFirstStart(),
                        s.getCompletionTime()
                ));
            }

            checkpoints.add(new CpuSimulationCheckpoint(
                    cpd.getFrameIndex(),
                    cpd.getTimestamp(),
                    pSnapMap,
                    cpd.getRunningProcess(),
                    cpd.getReadyQueue(),
                    cpd.getMlfqQueues()
            ));
        }

        CpuResponse response = mapDtoToCpuResponse(dto.getResponse());

        return new CpuSimulationTrace(
                snapshot,
                frames,
                checkpoints,
                response,
                dto.getTotalOperations(),
                dto.getTotalCheckpointCells(),
                dto.getTotalReasonCharacters()
        );
    }

    // =========================================================================
    // User & Profile Mapping
    // =========================================================================

    public static PublicProfileDto mapUserToPublicProfile(User user, String userId) {
        if (user == null) return null;
        return new PublicProfileDto(
                userId != null ? userId : UUID.randomUUID().toString(),
                user.getUsername(),
                user.getFullName(),
                user.getGender(),
                user.getDob()
        );
    }
}
