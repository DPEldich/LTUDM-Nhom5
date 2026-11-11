package com.algorithmstudio.server.algorithm;

import com.algorithmstudio.model.CpuComparisonResult;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.protocol.codec.DomainWireMapper;
import com.algorithmstudio.service.cpu.CpuSchedulingBudget;
import com.algorithmstudio.protocol.dto.cpu.CpuCompareInputDto;
import com.algorithmstudio.protocol.dto.cpu.CpuCompareResponseDto;
import com.algorithmstudio.protocol.dto.cpu.CpuInputDto;
import com.algorithmstudio.protocol.dto.cpu.CpuScheduleResponseDto;
import com.algorithmstudio.protocol.dto.cpu.CpuTraceResponseDto;
import com.algorithmstudio.protocol.dto.graph.GraphInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphSolveResponseDto;
import com.algorithmstudio.protocol.dto.graph.GraphTraceOptionsDto;
import com.algorithmstudio.protocol.dto.graph.GraphTraceRequestDto;
import com.algorithmstudio.protocol.dto.graph.GraphTraceResponseDto;
import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;
import com.algorithmstudio.protocol.envelope.ValidationResponseDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.server.connection.BoundedResponseSerializer;
import com.algorithmstudio.server.connection.ConnectionContext;
import com.algorithmstudio.server.connection.RequestLifecycle;
import com.algorithmstudio.service.cpu.CpuComparisonException;
import com.algorithmstudio.service.cpu.CpuComparisonService;
import com.algorithmstudio.service.cpu.CpuComparisonSnapshot;
import com.algorithmstudio.service.cpu.CpuSchedulingEngine;
import com.algorithmstudio.service.cpu.CpuSimulationException;
import com.algorithmstudio.service.cpu.CpuSimulationTrace;
import com.algorithmstudio.service.cpu.DefaultCpuComparisonService;
import com.algorithmstudio.service.graph.GraphShortestPathEngine;
import com.algorithmstudio.service.graph.GraphSolveResult;
import com.algorithmstudio.service.graph.GraphTrace;
import com.algorithmstudio.service.graph.GraphTraceLimitExceededException;
import com.algorithmstudio.service.graph.GraphTraceOptions;
import com.algorithmstudio.service.input.CpuInputValidator;
import com.algorithmstudio.service.input.CpuValidationService;
import com.algorithmstudio.service.input.GraphInputValidator;
import com.algorithmstudio.service.input.GraphValidationService;
import com.algorithmstudio.service.input.InputDiagnostic;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import com.algorithmstudio.service.CoreCheckpointProbe;

/**
 * Headless server-side algorithm orchestration service.
 * Enforces validation, real cancellations/deadlines, budget ceilings, and lossless wire mappings.
 * (PROTOCOL_V1 §1, §4.2, §7, OPERATION_SCHEMAS).
 */
public class AlgorithmService {

    public static final int SERVER_MAX_GRAPH_TRACE_VERTICES = 40;
    public static final int SERVER_MAX_GRAPH_TRACE_EDGES = 120;
    public static final int SERVER_MAX_GRAPH_TRACE_FRAMES = 2000;

    private final GraphValidationService graphValidator;
    private final CpuValidationService cpuValidator;
    private final GraphShortestPathEngine graphEngine;
    private final CpuSchedulingEngine cpuEngine;
    private final CpuComparisonService cpuComparisonService;
    private final com.algorithmstudio.server.usage.AccountUsageService accountUsageService;

    // Scoped test probe hook for deterministic mid-flight core interruption and deadline testing
    private volatile CoreCheckpointProbe checkpointProbeForTest;

    public void setCheckpointProbeForTest(CoreCheckpointProbe probe) {
        this.checkpointProbeForTest = probe;
        if (this.graphEngine != null) {
            this.graphEngine.setCheckpointProbeForTest(probe);
        }
        if (this.cpuEngine != null) {
            this.cpuEngine.setCheckpointProbeForTest(probe);
        }
    }

    public CoreCheckpointProbe getCheckpointProbeForTest() {
        return this.checkpointProbeForTest;
    }

    public AlgorithmService() {
        this(
                new GraphInputValidator(),
                new CpuInputValidator(),
                new GraphShortestPathEngine(),
                new CpuSchedulingEngine(),
                new DefaultCpuComparisonService(new CpuSchedulingEngine()),
                null
        );
    }

    public AlgorithmService(com.algorithmstudio.server.usage.AccountUsageService accountUsageService) {
        this(
                new GraphInputValidator(),
                new CpuInputValidator(),
                new GraphShortestPathEngine(),
                new CpuSchedulingEngine(),
                new DefaultCpuComparisonService(new CpuSchedulingEngine()),
                accountUsageService
        );
    }

    public AlgorithmService(
            GraphValidationService graphValidator,
            CpuValidationService cpuValidator,
            GraphShortestPathEngine graphEngine,
            CpuSchedulingEngine cpuEngine,
            CpuComparisonService cpuComparisonService) {
        this(graphValidator, cpuValidator, graphEngine, cpuEngine, cpuComparisonService, null);
    }

    public AlgorithmService(
            GraphValidationService graphValidator,
            CpuValidationService cpuValidator,
            GraphShortestPathEngine graphEngine,
            CpuSchedulingEngine cpuEngine,
            CpuComparisonService cpuComparisonService,
            com.algorithmstudio.server.usage.AccountUsageService accountUsageService) {
        this.graphValidator = Objects.requireNonNull(graphValidator, "graphValidator cannot be null");
        this.cpuValidator = Objects.requireNonNull(cpuValidator, "cpuValidator cannot be null");
        this.graphEngine = Objects.requireNonNull(graphEngine, "graphEngine cannot be null");
        this.cpuEngine = Objects.requireNonNull(cpuEngine, "cpuEngine cannot be null");
        this.cpuComparisonService = Objects.requireNonNull(cpuComparisonService, "cpuComparisonService cannot be null");
        this.accountUsageService = accountUsageService;
    }

    // =========================================================================
    // 1. GRAPH_VALIDATE
    // =========================================================================

    public ValidationResponseDto validateGraph(GraphInputDto dto, ConnectionContext context) throws Exception {
        checkCancellation(context);
        GraphRequest request = AlgorithmMappingAdapter.toGraphRequest(dto);
        List<InputDiagnostic> diagnostics = graphValidator.validate(request);
        checkCancellation(context);

        List<FieldDiagnosticDto> wireDiags = AlgorithmMappingAdapter.toFieldDiagnostics(diagnostics);
        boolean hasErrors = diagnostics.stream().anyMatch(d ->
                d.severity() == InputDiagnostic.Severity.ERROR || d.severity() == InputDiagnostic.Severity.PARSE_ERROR);
        return new ValidationResponseDto(!hasErrors, wireDiags);
    }

    // =========================================================================
    // 2. CPU_VALIDATE
    // =========================================================================

    public ValidationResponseDto validateCpu(CpuInputDto dto, ConnectionContext context) throws Exception {
        checkCancellation(context);
        CpuRequest request = AlgorithmMappingAdapter.toCpuRequest(dto);
        List<InputDiagnostic> diagnostics = cpuValidator.validate(request);
        checkCancellation(context);

        List<FieldDiagnosticDto> wireDiags = AlgorithmMappingAdapter.toFieldDiagnostics(diagnostics);
        boolean hasErrors = diagnostics.stream().anyMatch(d ->
                d.severity() == InputDiagnostic.Severity.ERROR || d.severity() == InputDiagnostic.Severity.PARSE_ERROR);
        return new ValidationResponseDto(!hasErrors, wireDiags);
    }

    // =========================================================================
    // 3. GRAPH_SOLVE
    // =========================================================================

    public GraphSolveResponseDto solveGraph(GraphInputDto dto, ConnectionContext context) throws Exception {
        checkCancellation(context);
        GraphRequest request = AlgorithmMappingAdapter.toGraphRequest(dto);
        List<InputDiagnostic> diagnostics = graphValidator.validate(request);
        boolean hasErrors = diagnostics.stream().anyMatch(d ->
                d.severity() == InputDiagnostic.Severity.ERROR || d.severity() == InputDiagnostic.Severity.PARSE_ERROR);
        if (hasErrors) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED,
                    "Dữ liệu đồ thị không hợp lệ.",
                    AlgorithmMappingAdapter.toFieldDiagnostics(diagnostics));
        }
        checkCancellation(context);

        GraphSolveResult result;
        try {
            CoreCheckpointProbe probe = this.checkpointProbeForTest;
            result = probe != null ? graphEngine.solve(request, probe) : graphEngine.solve(request);
        } catch (CancellationException e) {
            throw new InterruptedException(e.getMessage());
        } catch (ArithmeticException e) {
            throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT, e.getMessage());
        } catch (IllegalArgumentException e) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }

        checkCancellation(context);

        recordGraphUsageIfApplicable(dto, context);

        return DomainWireMapper.mapGraphSolveResultToDto(result);
    }

    // =========================================================================
    // 4. CPU_SCHEDULE
    // =========================================================================

    public CpuScheduleResponseDto scheduleCpu(CpuInputDto dto, ConnectionContext context) throws Exception {
        checkCancellation(context);
        CpuRequest request = AlgorithmMappingAdapter.toCpuRequest(dto);
        checkCpuBudgets(request);
        List<InputDiagnostic> diagnostics = cpuValidator.validate(request);
        boolean hasErrors = diagnostics.stream().anyMatch(d ->
                d.severity() == InputDiagnostic.Severity.ERROR || d.severity() == InputDiagnostic.Severity.PARSE_ERROR);
        if (hasErrors) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED,
                    "Dữ liệu lập lịch CPU không hợp lệ.",
                    AlgorithmMappingAdapter.toFieldDiagnostics(diagnostics));
        }
        checkCancellation(context);

        CpuResponse response;
        try {
            CoreCheckpointProbe probe = this.checkpointProbeForTest;
            response = probe != null ? cpuEngine.schedule(request, probe) : cpuEngine.schedule(request);
        } catch (InterruptedException e) {
            throw e;
        } catch (CancellationException e) {
            throw new InterruptedException(e.getMessage());
        } catch (IllegalStateException e) {
            throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT, e.getMessage());
        } catch (IllegalArgumentException e) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }

        checkCancellation(context);

        recordCpuUsageIfApplicable(dto, context);

        return DomainWireMapper.mapCpuResponseToDto(response);
    }

    // =========================================================================
    // 5. CPU_COMPARE
    // =========================================================================

    public CpuCompareResponseDto compareCpu(CpuCompareInputDto dto, ConnectionContext context) throws Exception {
        checkCancellation(context);
        if (context == null || !context.isAuthenticated()) {
            throw new AlgorithmException(ErrorCode.UNAUTHENTICATED,
                    "Thao tác so sánh CPU yêu cầu đăng nhập trước khi thực thi.");
        }
        CpuRequest dummyRequest = AlgorithmMappingAdapter.toCpuRequestForCompare(dto);
        checkCpuBudgets(dummyRequest);
        List<InputDiagnostic> diagnostics = cpuValidator.validate(dummyRequest);
        boolean hasErrors = diagnostics.stream().anyMatch(d ->
                d.severity() == InputDiagnostic.Severity.ERROR || d.severity() == InputDiagnostic.Severity.PARSE_ERROR);
        if (hasErrors) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED,
                    "Dữ liệu so sánh CPU không hợp lệ.",
                    AlgorithmMappingAdapter.toFieldDiagnostics(diagnostics));
        }
        checkCancellation(context);

        CpuComparisonSnapshot snapshot;
        try {
            snapshot = AlgorithmMappingAdapter.toCpuComparisonSnapshot(dto);
        } catch (CpuComparisonException e) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        } catch (IllegalArgumentException e) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }

        checkCancellation(context);

        CpuComparisonResult compResult;
        try {
            compResult = cpuComparisonService.compare(snapshot, () -> isCancelledOrExpired(context));
        } catch (InterruptedException e) {
            throw e;
        } catch (CancellationException e) {
            throw new InterruptedException(e.getMessage());
        } catch (CpuComparisonException e) {
            Throwable cause = e.getCause();
            if (cause instanceof InterruptedException ie) {
                throw ie;
            }
            if (cause instanceof CancellationException) {
                throw new InterruptedException(e.getMessage());
            }
            if (cause instanceof AlgorithmException ae) {
                throw ae;
            }
            if (cause instanceof IllegalStateException || cause instanceof ArithmeticException) {
                throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT, e.getMessage());
            }
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        } catch (IllegalStateException | ArithmeticException e) {
            throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT, e.getMessage());
        }

        checkCancellation(context);
        return DomainWireMapper.mapCpuComparisonResultToDto(compResult);
    }

    // =========================================================================
    // 6. GRAPH_TRACE
    // =========================================================================

    public GraphTraceResponseDto traceGraph(GraphTraceRequestDto dto, ConnectionContext context) throws Exception {
        checkCancellation(context);
        if (context == null || !context.isAuthenticated()) {
            throw new AlgorithmException(ErrorCode.UNAUTHENTICATED,
                    "Thao tác mô phỏng đồ thị từng bước yêu cầu đăng nhập trước khi thực thi.");
        }

        GraphTraceOptionsDto reqOpt = dto.getOptions();
        int reqV = (reqOpt != null && reqOpt.getMaxVertices() > 0)
                ? reqOpt.getMaxVertices() : SERVER_MAX_GRAPH_TRACE_VERTICES;
        int reqE = (reqOpt != null && reqOpt.getMaxEdges() > 0)
                ? reqOpt.getMaxEdges() : SERVER_MAX_GRAPH_TRACE_EDGES;
        int reqF = (reqOpt != null && reqOpt.getMaxFrames() > 0)
                ? reqOpt.getMaxFrames() : SERVER_MAX_GRAPH_TRACE_FRAMES;

        // Ceilings: caller cannot raise server limits
        int effMaxV = Math.min(SERVER_MAX_GRAPH_TRACE_VERTICES, reqV);
        int effMaxE = Math.min(SERVER_MAX_GRAPH_TRACE_EDGES, reqE);
        int effMaxF = Math.min(SERVER_MAX_GRAPH_TRACE_FRAMES, reqF);

        GraphTraceOptions effectiveOptions = new GraphTraceOptions(effMaxV, effMaxE, effMaxF);

        GraphRequest request = AlgorithmMappingAdapter.toGraphRequest(dto.getGraphInput());

        if (request.getNodes() != null && request.getNodes().size() > effMaxV) {
            throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT,
                    "Số lượng đỉnh (" + request.getNodes().size() + ") vượt quá trần cho phép mô phỏng (" + effMaxV + ").");
        }
        if (request.getEdges() != null && request.getEdges().size() > effMaxE) {
            throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT,
                    "Số lượng cạnh (" + request.getEdges().size() + ") vượt quá trần cho phép mô phỏng (" + effMaxE + ").");
        }

        List<InputDiagnostic> diagnostics = graphValidator.validate(request);
        boolean hasErrors = diagnostics.stream().anyMatch(d ->
                d.severity() == InputDiagnostic.Severity.ERROR || d.severity() == InputDiagnostic.Severity.PARSE_ERROR);
        if (hasErrors) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED,
                    "Dữ liệu đồ thị không hợp lệ.",
                    AlgorithmMappingAdapter.toFieldDiagnostics(diagnostics));
        }
        checkCancellation(context);

        GraphTrace trace;
        try {
            CoreCheckpointProbe probe = this.checkpointProbeForTest;
            trace = probe != null
                    ? graphEngine.solveWithTrace(request, effectiveOptions, probe)
                    : graphEngine.solveWithTrace(request, effectiveOptions);
        } catch (CancellationException e) {
            throw new InterruptedException(e.getMessage());
        } catch (GraphTraceLimitExceededException e) {
            throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT, e.getMessage());
        } catch (ArithmeticException e) {
            throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT, e.getMessage());
        } catch (IllegalArgumentException e) {
            if (e.getMessage() != null && e.getMessage().contains("vượt quá giới hạn tối đa")) {
                throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT, e.getMessage());
            }
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }

        checkCancellation(context);
        checkGraphTraceWireBudget(trace);
        checkCancellation(context);
        return DomainWireMapper.mapGraphTraceToDto(trace);
    }

    // =========================================================================
    // 7. CPU_TRACE
    // =========================================================================

    public CpuTraceResponseDto traceCpu(CpuInputDto dto, ConnectionContext context) throws Exception {
        checkCancellation(context);
        if (context == null || !context.isAuthenticated()) {
            throw new AlgorithmException(ErrorCode.UNAUTHENTICATED,
                    "Thao tác mô phỏng CPU từng bước yêu cầu đăng nhập trước khi thực thi.");
        }
        CpuRequest request = AlgorithmMappingAdapter.toCpuRequest(dto);
        checkCpuBudgets(request);
        List<InputDiagnostic> diagnostics = cpuValidator.validate(request);
        boolean hasErrors = diagnostics.stream().anyMatch(d ->
                d.severity() == InputDiagnostic.Severity.ERROR || d.severity() == InputDiagnostic.Severity.PARSE_ERROR);
        if (hasErrors) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED,
                    "Dữ liệu lập lịch CPU không hợp lệ.",
                    AlgorithmMappingAdapter.toFieldDiagnostics(diagnostics));
        }
        checkCancellation(context);

        CpuSimulationTrace trace;
        try {
            CoreCheckpointProbe probe = this.checkpointProbeForTest;
            trace = probe != null ? cpuEngine.scheduleWithTrace(request, probe) : cpuEngine.scheduleWithTrace(request);
        } catch (InterruptedException e) {
            throw e;
        } catch (CancellationException e) {
            throw new InterruptedException(e.getMessage());
        } catch (CpuSimulationException e) {
            throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT, e.getMessage());
        } catch (IllegalStateException | ArithmeticException e) {
            throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT, e.getMessage());
        } catch (IllegalArgumentException e) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }

        checkCancellation(context);
        checkCpuTraceWireBudget(trace);
        checkCancellation(context);
        return DomainWireMapper.mapCpuSimulationTraceToDto(trace);
    }

    // =========================================================================
    // Cancellation & Deadline Guardrails
    // =========================================================================

    private void checkCancellation(ConnectionContext context) throws InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Tác vụ tính toán bị ngắt.");
        }
        if (context != null) {
            if (context.isClosed()) {
                throw new InterruptedException("Kết nối client đã đóng.");
            }
            RequestLifecycle lifecycle = context.getCurrentRequest();
            if (lifecycle != null) {
                if (lifecycle.isCancelled() || lifecycle.getState() == RequestLifecycle.State.CANCELLED) {
                    throw new InterruptedException("Yêu cầu tính toán đã bị hủy.");
                }
                if (System.nanoTime() > lifecycle.getDeadlineNanos()) {
                    throw new InterruptedException("Thời hạn xử lý (deadline) đã kết thúc.");
                }
            }
        }
    }

    private boolean isCancelledOrExpired(ConnectionContext context) {
        if (Thread.currentThread().isInterrupted()) {
            return true;
        }
        if (context == null) {
            return false;
        }
        if (context.isClosed()) {
            return true;
        }
        RequestLifecycle lifecycle = context.getCurrentRequest();
        if (lifecycle == null) {
            return false;
        }
        return lifecycle.isCancelled()
                || lifecycle.getState() == RequestLifecycle.State.CANCELLED
                || System.nanoTime() > lifecycle.getDeadlineNanos();
    }

    private void checkCpuBudgets(CpuRequest request) throws AlgorithmException {
        if (request == null) return;
        if (request.getProcesses() != null && request.getProcesses().size() > CpuSchedulingBudget.MAX_PROCESSES) {
            throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT,
                    "Số lượng tiến trình (" + request.getProcesses().size() + ") vượt quá giới hạn tối đa: " + CpuSchedulingBudget.MAX_PROCESSES);
        }
        if (request.getProcesses() != null) {
            long timeline = 0, latest = 0;
            for (ProcessTask p : request.getProcesses()) {
                if (p != null) {
                    timeline += Math.max(0, p.getBurst());
                    latest = Math.max(latest, p.getArrival());
                }
            }
            if (timeline + latest > CpuSchedulingBudget.MAX_TIMELINE) {
                throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT,
                        "Tổng burst và arrival tối đa (" + (timeline + latest) + ") vượt quá phạm vi timeline 32-bit.");
            }
        }
    }

    private void checkGraphTraceWireBudget(GraphTrace trace) throws Exception {
        if (trace == null || trace.frames() == null) return;
        long estimatedBytes = 256;
        if (trace.solveResult() != null && trace.solveResult().nodes() != null) {
            for (String node : trace.solveResult().nodes()) {
                estimatedBytes += (node != null ? node.length() : 0) + 4;
            }
        }

        for (com.algorithmstudio.service.graph.GraphTraceFrame frame : trace.frames()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Tác vụ tính toán bị ngắt trong quá trình kiểm tra ngân sách dữ liệu.");
            }
            long frameEstimate = 64;
            if (frame.currentVertex() != null) {
                frameEstimate += frame.currentVertex().length() + 4;
            }
            if (frame.explanation() != null) {
                frameEstimate += frame.explanation().length() + 16;
            }
            if (frame.vertexStates() != null) {
                for (java.util.Map.Entry<String, com.algorithmstudio.service.graph.GraphVertexState> entry : frame.vertexStates().entrySet()) {
                    frameEstimate += (entry.getKey() != null ? entry.getKey().length() : 0) + 4;
                    com.algorithmstudio.service.graph.GraphVertexState vs = entry.getValue();
                    if (vs != null) {
                        frameEstimate += 96;
                        if (vs.vertex() != null) frameEstimate += vs.vertex().length();
                        if (vs.parentVertex() != null) frameEstimate += vs.parentVertex().length();
                    }
                }
            }
            if (frame.frontier() != null) {
                for (com.algorithmstudio.service.graph.GraphFrontierItem fi : frame.frontier()) {
                    frameEstimate += 96;
                    if (fi.vertex() != null) frameEstimate += fi.vertex().length();
                    if (fi.parentVertex() != null) frameEstimate += fi.parentVertex().length();
                }
            }
            if (frame.reconstructedPath() != null) {
                for (String p : frame.reconstructedPath()) {
                    frameEstimate += (p != null ? p.length() : 0) + 4;
                }
            }
            if (frame.reconstructedEdgeIds() != null) {
                frameEstimate += frame.reconstructedEdgeIds().size() * 6L;
            }

            estimatedBytes += frameEstimate;
            if (estimatedBytes > BoundedResponseSerializer.MAX_PAYLOAD_BYTES) {
                throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT,
                        "Kích thước dữ liệu mô phỏng đồ thị (ước tính " + estimatedBytes +
                                " bytes) vượt quá giới hạn tối đa cho phép (" +
                                BoundedResponseSerializer.MAX_PAYLOAD_BYTES + " bytes tải trọng + 45 bytes mã hóa dây <= 16 MiB).");
            }
        }
    }

    private void checkCpuTraceWireBudget(CpuSimulationTrace trace) throws Exception {
        if (trace == null || trace.getFrames() == null) return;
        long estimatedBytes = 256;
        if (trace.getSnapshot() != null && trace.getSnapshot().getSnapshotProcesses() != null) {
            for (com.algorithmstudio.service.cpu.CpuSimulationSnapshot.SnapshotProcess p : trace.getSnapshot().getSnapshotProcesses()) {
                estimatedBytes += (p.name() != null ? p.name().length() : 0) + 64;
            }
        }

        for (com.algorithmstudio.service.cpu.CpuSimulationFrame frame : trace.getFrames()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Tác vụ tính toán bị ngắt trong quá trình kiểm tra ngân sách dữ liệu.");
            }
            long frameEstimate = 64;
            if (frame.getRunningProcess() != null) {
                frameEstimate += frame.getRunningProcess().length() + 4;
            }
            if (frame.getEvents() != null) {
                for (com.algorithmstudio.service.cpu.CpuSimulationEvent e : frame.getEvents()) {
                    frameEstimate += 64;
                    if (e.processName() != null) frameEstimate += e.processName().length();
                    if (e.reason() != null) {
                        if (e.reason().getCode() != null) frameEstimate += e.reason().getCode().length();
                        if (e.reason().getDescription() != null) frameEstimate += e.reason().getDescription().length();
                        if (e.reason().getDetails() != null) {
                            for (java.util.Map.Entry<String, Object> det : e.reason().getDetails().entrySet()) {
                                frameEstimate += (det.getKey() != null ? det.getKey().length() : 0) +
                                        (det.getValue() != null ? String.valueOf(det.getValue()).length() : 0) + 8;
                            }
                        }
                    }
                }
            }
            if (frame.getDelta() != null) {
                if (frame.getDelta().getProcessDeltas() != null) {
                    for (com.algorithmstudio.service.cpu.CpuSimulationDelta.ProcessStateDelta psd : frame.getDelta().getProcessDeltas()) {
                        frameEstimate += (psd.name() != null ? psd.name().length() : 0) + 64;
                    }
                }
                if (frame.getDelta().getQueueOperations() != null) {
                    for (com.algorithmstudio.service.cpu.CpuSimulationQueueOperation qo : frame.getDelta().getQueueOperations()) {
                        frameEstimate += (qo.getProcessName() != null ? qo.getProcessName().length() : 0) + 48;
                        if (qo.getProcessNames() != null) {
                            for (String pn : qo.getProcessNames()) {
                                frameEstimate += (pn != null ? pn.length() : 0) + 4;
                            }
                        }
                    }
                }
            }
            estimatedBytes += frameEstimate;
            if (estimatedBytes > BoundedResponseSerializer.MAX_PAYLOAD_BYTES) {
                throw new AlgorithmException(ErrorCode.RESOURCE_LIMIT,
                        "Kích thước dữ liệu mô phỏng CPU (ước tính " + estimatedBytes +
                                " bytes) vượt quá giới hạn tối đa cho phép (" +
                                BoundedResponseSerializer.MAX_PAYLOAD_BYTES + " bytes tải trọng + 45 bytes mã hóa dây <= 16 MiB).");
            }
        }
    }

    private void recordGraphUsageIfApplicable(GraphInputDto dto, ConnectionContext context) throws Exception {
        if (dto == null || dto.getRunId() == null) {
            return;
        }
        if (context == null || !context.isAuthenticated() || context.getPrincipal() == null) {
            return;
        }
        checkCancellation(context);
        if (accountUsageService == null) {
            throw new AlgorithmException(ErrorCode.INTERNAL_ERROR,
                    "Dịch vụ ghi nhận số lượng sử dụng chưa được cấu hình trên máy chủ.");
        }
        try {
            java.util.UUID runUuid = java.util.UUID.fromString(dto.getRunId());
            checkCancellation(context);
            accountUsageService.recordUsage(context.getPrincipal().getUserId(), runUuid, "GRAPH");
        } catch (InterruptedException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED, "Định dạng runId không hợp lệ: " + e.getMessage());
        } catch (Exception e) {
            System.err.println("Error: Failed to record durable graph usage for runId " + dto.getRunId() + ": " + e.getMessage());
            throw new AlgorithmException(ErrorCode.INTERNAL_ERROR,
                    "Không thể lưu trữ dữ liệu thống kê sử dụng bền vững. Vui lòng thử lại với cùng mã phiên.");
        }
    }

    private void recordCpuUsageIfApplicable(CpuInputDto dto, ConnectionContext context) throws Exception {
        if (dto == null || dto.getRunId() == null) {
            return;
        }
        if (context == null || !context.isAuthenticated() || context.getPrincipal() == null) {
            return;
        }
        checkCancellation(context);
        if (accountUsageService == null) {
            throw new AlgorithmException(ErrorCode.INTERNAL_ERROR,
                    "Dịch vụ ghi nhận số lượng sử dụng chưa được cấu hình trên máy chủ.");
        }
        try {
            java.util.UUID runUuid = java.util.UUID.fromString(dto.getRunId());
            checkCancellation(context);
            accountUsageService.recordUsage(context.getPrincipal().getUserId(), runUuid, "CPU");
        } catch (InterruptedException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw new AlgorithmException(ErrorCode.VALIDATION_FAILED, "Định dạng runId không hợp lệ: " + e.getMessage());
        } catch (Exception e) {
            System.err.println("Error: Failed to record durable CPU usage for runId " + dto.getRunId() + ": " + e.getMessage());
            throw new AlgorithmException(ErrorCode.INTERNAL_ERROR,
                    "Không thể lưu trữ dữ liệu thống kê sử dụng bền vững. Vui lòng thử lại với cùng mã phiên.");
        }
    }
}
