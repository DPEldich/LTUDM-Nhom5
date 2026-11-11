package com.algorithmstudio.service.remote;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.protocol.codec.DomainWireMapper;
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
import com.algorithmstudio.protocol.error.ProtocolException;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.service.AlgorithmClient;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Production AlgorithmClient implementation backed by encrypted TCP remote server (BE-08).
 * Invariant: Never executes local algorithm engines in production; relies strictly on server response.
 * Losslessly preserves 64-bit totalCost on graph results.
 * Propagates cancellation to underlying network transport and preserves interrupt status.
 */
public class RemoteAlgorithmClient implements AlgorithmClient {

    private static final RemoteAlgorithmClient INSTANCE = new RemoteAlgorithmClient();

    private final ClientSessionCoordinator coordinator;

    public RemoteAlgorithmClient() {
        this(ClientSessionCoordinator.getInstance());
    }

    public RemoteAlgorithmClient(ClientSessionCoordinator coordinator) {
        this.coordinator = Objects.requireNonNull(coordinator, "coordinator cannot be null");
    }

    public static RemoteAlgorithmClient getInstance() {
        return INSTANCE;
    }

    @Override
    public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
        Objects.requireNonNull(request, "request cannot be null");

        GraphInputDto inputDto = toGraphInputDto(request);
        RequestEnvelope<GraphInputDto> reqEnvelope = RequestEnvelope.of(OperationType.GRAPH_SOLVE, inputDto);

        CompletableFuture<ResponseEnvelope<GraphSolveResponseDto>> future =
                coordinator.send(reqEnvelope, OperationType.GRAPH_SOLVE);

        ResponseEnvelope<GraphSolveResponseDto> resp;
        try {
            resp = future.get(coordinator.getConfig().getRequestTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new Exception("Thao tác tìm đường đi ngắn nhất bị ngắt.", e);
        } catch (CancellationException e) {
            future.cancel(true);
            throw new Exception("Thao tác tìm đường đi ngắn nhất đã bị hủy.", e);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new Exception("Hết thời gian chờ phản hồi giải thuật đồ thị từ máy chủ.", e);
        } catch (ExecutionException e) {
            throw new Exception(ClientErrorMapper.toUserFriendlyMessage(e.getCause()), e.getCause());
        }

        if (!resp.isOk() || resp.getData() == null) {
            String msg = resp.getError() != null ? resp.getError().getMessage() : "Giải thuật đồ thị thất bại.";
            ErrorCode code = null;
            if (resp.getError() != null && resp.getError().getCode() != null) {
                try {
                    code = ErrorCode.valueOf(resp.getError().getCode());
                } catch (Exception ignored) {}
            }
            throw new ProtocolSyntaxException(code != null ? code : ErrorCode.INTERNAL_ERROR, ClientErrorMapper.mapProtocolError(code, msg));
        }

        return mapDtoToGraphResponseLossless(resp.getData());
    }

    public static GraphResponse mapDtoToGraphResponseLossless(GraphSolveResponseDto dto) {
        if (dto == null) {
            return null;
        }
        com.algorithmstudio.service.graph.GraphSolveResult solveResult = DomainWireMapper.mapDtoToGraphSolveResult(dto);
        int intCost;
        if (dto.getTotalCost() > Integer.MAX_VALUE) {
            intCost = Integer.MAX_VALUE;
        } else if (dto.getTotalCost() < Integer.MIN_VALUE) {
            intCost = Integer.MIN_VALUE;
        } else {
            intCost = (int) dto.getTotalCost();
        }

        List<Object[]> edges = solveResult != null ? solveResult.edgesAsObjects() : new ArrayList<>();
        GraphResponse resp = new GraphResponse(
                dto.getAlgorithm(),
                new ArrayList<>(dto.getNodes()),
                edges,
                dto.getSource(),
                dto.getDestination(),
                new ArrayList<>(dto.getPath()),
                intCost
        );
        resp.setMode(dto.getMode());
        resp.setPathEdgeIds(new ArrayList<>(dto.getPathEdgeIds()));
        resp.setStatus(dto.getStatus());
        resp.setSolveResult(solveResult);
        return resp;
    }

    @Override
    public CpuResponse scheduleCpu(CpuRequest request) throws Exception {
        Objects.requireNonNull(request, "request cannot be null");

        CpuInputDto inputDto = toCpuInputDto(request);
        RequestEnvelope<CpuInputDto> reqEnvelope = RequestEnvelope.of(OperationType.CPU_SCHEDULE, inputDto);

        CompletableFuture<ResponseEnvelope<CpuScheduleResponseDto>> future =
                coordinator.send(reqEnvelope, OperationType.CPU_SCHEDULE);

        ResponseEnvelope<CpuScheduleResponseDto> resp;
        try {
            resp = future.get(coordinator.getConfig().getRequestTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new Exception("Thao tác lập lịch CPU bị ngắt.", e);
        } catch (CancellationException e) {
            future.cancel(true);
            throw new Exception("Thao tác lập lịch CPU đã bị hủy.", e);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new Exception("Hết thời gian chờ phản hồi lập lịch CPU từ máy chủ.", e);
        } catch (ExecutionException e) {
            throw new Exception(ClientErrorMapper.toUserFriendlyMessage(e.getCause()), e.getCause());
        }

        if (!resp.isOk() || resp.getData() == null) {
            String msg = resp.getError() != null ? resp.getError().getMessage() : "Lập lịch CPU thất bại.";
            ErrorCode code = null;
            if (resp.getError() != null && resp.getError().getCode() != null) {
                try {
                    code = ErrorCode.valueOf(resp.getError().getCode());
                } catch (Exception ignored) {}
            }
            throw new ProtocolSyntaxException(code != null ? code : ErrorCode.INTERNAL_ERROR, ClientErrorMapper.mapProtocolError(code, msg));
        }

        return DomainWireMapper.mapDtoToCpuResponse(resp.getData());
    }

    public static GraphInputDto toGraphInputDto(GraphRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Yêu cầu đồ thị không được null.");
        }
        List<GraphEdgeInputDto> wireEdges = new ArrayList<>();
        if (req.getEdges() != null) {
            for (Object[] tuple : req.getEdges()) {
                if (tuple == null || tuple.length < 3 || tuple[0] == null || tuple[1] == null || tuple[2] == null) {
                    throw new IllegalArgumentException("Cạnh không hợp lệ hoặc thiếu dữ liệu.");
                }
                String u = String.valueOf(tuple[0]);
                String v = String.valueOf(tuple[1]);
                Object wObj = tuple[2];
                int weight;
                try {
                    BigDecimal bd;
                    if (wObj instanceof BigDecimal b) {
                        bd = b;
                    } else if (wObj instanceof BigInteger bi) {
                        bd = new BigDecimal(bi);
                    } else if (wObj instanceof Double d) {
                        if (!Double.isFinite(d)) {
                            throw new IllegalArgumentException("Trọng số không hợp lệ: " + d);
                        }
                        bd = BigDecimal.valueOf(d);
                    } else if (wObj instanceof Float f) {
                        if (!Float.isFinite(f)) {
                            throw new IllegalArgumentException("Trọng số không hợp lệ: " + f);
                        }
                        bd = BigDecimal.valueOf(f);
                    } else if (wObj instanceof Number num) {
                        bd = new BigDecimal(num.toString());
                    } else {
                        String s = wObj.toString().trim();
                        bd = new BigDecimal(s);
                    }
                    weight = bd.intValueExact();
                } catch (Exception e) {
                    throw new IllegalArgumentException("Trọng số không hợp lệ hoặc vượt quá giới hạn số nguyên: " + wObj, e);
                }
                wireEdges.add(new GraphEdgeInputDto(u, v, weight));
            }
        }

        return new GraphInputDto(
                req.getAlgorithm() != null ? req.getAlgorithm() : "Dijkstra",
                req.getMode() != null ? req.getMode() : "Undirected",
                req.getSource() != null ? req.getSource() : "",
                req.getDestination() != null ? req.getDestination() : "",
                req.getNodes() != null ? req.getNodes() : Collections.emptyList(),
                wireEdges,
                req.getRunId()
        );
    }

    public static CpuInputDto toCpuInputDto(CpuRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Yêu cầu lập lịch CPU không được null.");
        }

        List<ProcessInputDto> procs = new ArrayList<>();
        if (req.getProcesses() != null) {
            for (ProcessTask p : req.getProcesses()) {
                if (p == null) continue;
                procs.add(new ProcessInputDto(
                        p.getName(),
                        p.getArrival(),
                        p.getBurst(),
                        p.getPriority()
                ));
            }
        }

        return new CpuInputDto(
                req.getAlgorithm() != null ? req.getAlgorithm() : "FCFS",
                procs,
                req.getQuantum(),
                req.getPriorityMode() != null ? req.getPriorityMode() : "Lower number = higher priority",
                req.getMlfqQ0(),
                req.getMlfqQ1(),
                req.getMlfqQ2(),
                req.getMlfqBoost(),
                req.getRunId()
        );
    }
}
