package com.algorithmstudio.service.remote;

import com.algorithmstudio.controller.GraphSimulationModalController;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.protocol.codec.DomainWireMapper;
import com.algorithmstudio.protocol.dto.graph.GraphInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphTraceOptionsDto;
import com.algorithmstudio.protocol.dto.graph.GraphTraceRequestDto;
import com.algorithmstudio.protocol.dto.graph.GraphTraceResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolException;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.service.graph.GraphTrace;
import com.algorithmstudio.service.graph.GraphTraceOptions;
import com.algorithmstudio.service.graph.TraceProvider;

import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Production Graph TraceProvider delegating step-by-step trace generation to remote server via GRAPH_TRACE (BE-08).
 * Pure data-driven replay on the client without rerunning graph engines locally.
 */
public class RemoteGraphTraceProvider implements TraceProvider, GraphSimulationModalController.TraceProvider {

    private static final RemoteGraphTraceProvider INSTANCE = new RemoteGraphTraceProvider();

    private final ClientSessionCoordinator coordinator;

    public RemoteGraphTraceProvider() {
        this(ClientSessionCoordinator.getInstance());
    }

    public RemoteGraphTraceProvider(ClientSessionCoordinator coordinator) {
        this.coordinator = Objects.requireNonNull(coordinator, "coordinator cannot be null");
    }

    public static RemoteGraphTraceProvider getInstance() {
        return INSTANCE;
    }

    @Override
    public GraphTrace provide(GraphRequest request, GraphTraceOptions options) throws Exception {
        Objects.requireNonNull(request, "request cannot be null");

        GraphInputDto graphInput = RemoteAlgorithmClient.toGraphInputDto(request);
        GraphTraceOptionsDto optionsDto = options != null
                ? new GraphTraceOptionsDto(options.maxVertices(), options.maxEdges(), options.maxFrames())
                : GraphTraceOptionsDto.defaults();

        GraphTraceRequestDto traceReq = new GraphTraceRequestDto(graphInput, optionsDto);
        RequestEnvelope<GraphTraceRequestDto> reqEnvelope = RequestEnvelope.of(OperationType.GRAPH_TRACE, traceReq);

        CompletableFuture<ResponseEnvelope<GraphTraceResponseDto>> future =
                coordinator.send(reqEnvelope, OperationType.GRAPH_TRACE);

        ResponseEnvelope<GraphTraceResponseDto> resp;
        try {
            resp = future.get(coordinator.getConfig().getRequestTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new Exception("Quá trình mô phỏng đồ thị bị ngắt.", e);
        } catch (CancellationException e) {
            future.cancel(true);
            throw new Exception("Quá trình mô phỏng đồ thị đã bị hủy.", e);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new Exception("Hết thời gian chờ phản hồi mô phỏng đồ thị từ máy chủ.", e);
        } catch (ExecutionException e) {
            throw new Exception(ClientErrorMapper.toUserFriendlyMessage(e.getCause()), e.getCause());
        }

        if (!resp.isOk() || resp.getData() == null) {
            String msg = resp.getError() != null ? resp.getError().getMessage() : "Mô phỏng đồ thị thất bại.";
            ErrorCode code = null;
            if (resp.getError() != null && resp.getError().getCode() != null) {
                try {
                    code = ErrorCode.valueOf(resp.getError().getCode());
                } catch (Exception ignored) {}
            }
            throw new ProtocolSyntaxException(code != null ? code : ErrorCode.INTERNAL_ERROR, ClientErrorMapper.mapProtocolError(code, msg));
        }

        return DomainWireMapper.mapDtoToGraphTrace(resp.getData());
    }
}
