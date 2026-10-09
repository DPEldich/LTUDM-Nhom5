package com.algorithmstudio.server.algorithm;

import com.algorithmstudio.protocol.dto.cpu.CpuCompareInputDto;
import com.algorithmstudio.protocol.dto.cpu.CpuCompareResponseDto;
import com.algorithmstudio.protocol.dto.cpu.CpuInputDto;
import com.algorithmstudio.protocol.dto.cpu.CpuScheduleResponseDto;
import com.algorithmstudio.protocol.dto.cpu.CpuTraceResponseDto;
import com.algorithmstudio.protocol.dto.graph.GraphInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphSolveResponseDto;
import com.algorithmstudio.protocol.dto.graph.GraphTraceRequestDto;
import com.algorithmstudio.protocol.dto.graph.GraphTraceResponseDto;
import com.algorithmstudio.protocol.envelope.ErrorPayload;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.envelope.ValidationResponseDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.server.compute.ServerBusyException;
import com.algorithmstudio.server.connection.ConnectionContext;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;

import java.util.Collections;
import java.util.Objects;
import java.util.concurrent.CancellationException;

/**
 * Operation handlers binding Protocol v1 algorithm envelopes to AlgorithmService.
 * (PROTOCOL_V1 §4.2, §7, OPERATION_SCHEMAS).
 */
public final class AlgorithmHandlers {

    private AlgorithmHandlers() {}

    /**
     * Registers all 7 algorithm operations onto the dispatcher.
     *
     * @param dispatcher operation dispatcher
     * @param service algorithm orchestration service
     */
    public static void register(OperationDispatcher dispatcher, AlgorithmService service) {
        Objects.requireNonNull(dispatcher, "dispatcher cannot be null");
        Objects.requireNonNull(service, "service cannot be null");

        // 1. GRAPH_VALIDATE
        dispatcher.registerHandler(OperationType.GRAPH_VALIDATE, (req, ctx) -> {
            try {
                GraphInputDto payload = (GraphInputDto) req.getPayload();
                ValidationResponseDto result = service.validateGraph(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình kiểm tra đồ thị.");
            }
        });

        // 2. CPU_VALIDATE
        dispatcher.registerHandler(OperationType.CPU_VALIDATE, (req, ctx) -> {
            try {
                CpuInputDto payload = (CpuInputDto) req.getPayload();
                ValidationResponseDto result = service.validateCpu(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình kiểm tra CPU.");
            }
        });

        // 3. GRAPH_SOLVE
        dispatcher.registerHandler(OperationType.GRAPH_SOLVE, (req, ctx) -> {
            try {
                GraphInputDto payload = (GraphInputDto) req.getPayload();
                GraphSolveResponseDto result = service.solveGraph(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình giải thuật toán đồ thị.");
            }
        });

        // 4. CPU_SCHEDULE
        dispatcher.registerHandler(OperationType.CPU_SCHEDULE, (req, ctx) -> {
            try {
                CpuInputDto payload = (CpuInputDto) req.getPayload();
                CpuScheduleResponseDto result = service.scheduleCpu(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình lập lịch CPU.");
            }
        });

        // 5. CPU_COMPARE
        dispatcher.registerHandler(OperationType.CPU_COMPARE, (req, ctx) -> {
            try {
                CpuCompareInputDto payload = (CpuCompareInputDto) req.getPayload();
                CpuCompareResponseDto result = service.compareCpu(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình so sánh thuật toán CPU.");
            }
        });

        // 6. GRAPH_TRACE
        dispatcher.registerHandler(OperationType.GRAPH_TRACE, (req, ctx) -> {
            try {
                GraphTraceRequestDto payload = (GraphTraceRequestDto) req.getPayload();
                GraphTraceResponseDto result = service.traceGraph(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình mô phỏng đồ thị từng bước.");
            }
        });

        // 7. CPU_TRACE
        dispatcher.registerHandler(OperationType.CPU_TRACE, (req, ctx) -> {
            try {
                CpuInputDto payload = (CpuInputDto) req.getPayload();
                CpuTraceResponseDto result = service.traceCpu(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình mô phỏng CPU từng bước.");
            }
        });
    }

    private static ResponseEnvelope<?> handleFailure(String requestId, Exception e, String defaultInternalMsg) throws Exception {
        if (e instanceof InterruptedException || e instanceof CancellationException) {
            throw new InterruptedException(e.getMessage());
        }
        if (e.getCause() instanceof InterruptedException || e.getCause() instanceof CancellationException) {
            throw new InterruptedException(e.getCause().getMessage());
        }
        if (e instanceof AlgorithmException ae) {
            return ResponseEnvelope.failure(requestId,
                    new ErrorPayload(ae.getErrorCode().name(), ae.getMessage(), ae.getDetails(), ae.isRetryable()));
        }
        if (e.getCause() instanceof AlgorithmException ae) {
            return ResponseEnvelope.failure(requestId,
                    new ErrorPayload(ae.getErrorCode().name(), ae.getMessage(), ae.getDetails(), ae.isRetryable()));
        }
        if (e instanceof ServerBusyException || (e.getCause() instanceof ServerBusyException)) {
            return ResponseEnvelope.failure(requestId,
                    new ErrorPayload(ErrorCode.SERVER_BUSY.name(),
                            "Hệ thống tính toán đang bận. Vui lòng thử lại sau.",
                            Collections.emptyList(), true));
        }
        return ResponseEnvelope.failure(requestId,
                new ErrorPayload(ErrorCode.INTERNAL_ERROR.name(), defaultInternalMsg, Collections.emptyList(), false));
    }
}
