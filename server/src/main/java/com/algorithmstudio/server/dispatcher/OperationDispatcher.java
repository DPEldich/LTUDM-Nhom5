package com.algorithmstudio.server.dispatcher;

import com.algorithmstudio.protocol.dto.auth.PingResponseDto;
import com.algorithmstudio.protocol.envelope.ErrorPayload;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.server.connection.ConnectionContext;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Strict request dispatcher enforcing PROTOCOL_V1 §4.2, §7, and OPERATION_SCHEMAS.
 *
 * Invariants:
 * 1. Allowlist enforcement: only recognized 21 operations.
 * 2. Auth gate enforcement: only operations with requiresPrincipal=false are unauthenticated,
 *    including basic Trial algorithms and public dataset listing. Protected operations return
 *    UNAUTHENTICATED before handler execution if the principal is absent.
 * 3. Real PING handler: returns {status: READY, serverTime: <ISO-8601>, protocolVersion: 1}.
 * 4. Injection registry for tests: allows deterministic testing of concurrency, cancellation, and errors.
 * 5. Production fallback: unconfigured business/auth handlers return honest INTERNAL_ERROR
 *    with clear service-not-configured message. Never fake success or algorithms.
 */
public final class OperationDispatcher {

    private final Map<OperationType, OperationHandler> customHandlers = new ConcurrentHashMap<>();

    public OperationDispatcher() {
        // Built-in production handler: PING
        registerHandler(OperationType.PING, (req, ctx) ->
                ResponseEnvelope.success(req.getRequestId(), PingResponseDto.ready()));
    }

    /**
     * Registers or overrides a handler for a specific operation (used for test injection or future phases).
     */
    public void registerHandler(OperationType op, OperationHandler handler) {
        Objects.requireNonNull(op, "op cannot be null");
        Objects.requireNonNull(handler, "handler cannot be null");
        customHandlers.put(op, handler);
    }

    /**
     * Unregisters a handler for a specific operation.
     */
    public void unregisterHandler(OperationType op) {
        if (op != null) {
            customHandlers.remove(op);
        }
    }

    public OperationHandler getHandler(OperationType op) {
        return customHandlers.get(op);
    }

    /**
     * Dispatches a validated request envelope and returns the corresponding response envelope.
     *
     * @param request request envelope
     * @param context active connection context
     * @return response envelope
     * @throws Exception on execution failure
     */
    public ResponseEnvelope<?> dispatch(RequestEnvelope<?> request, ConnectionContext context) throws Exception {
        Objects.requireNonNull(request, "request cannot be null");
        Objects.requireNonNull(context, "context cannot be null");

        // 1. Validate version
        if (request.getVersion() != RequestEnvelope.PROTOCOL_VERSION) {
            return ResponseEnvelope.failure(request.getRequestId(),
                    ErrorPayload.of(ErrorCode.UNSUPPORTED_VERSION,
                            "Phiên bản giao thức không được hỗ trợ: " + request.getVersion() + " (yêu cầu phiên bản 1).", false));
        }

        // 2. Validate operation allowlist
        OperationType op = OperationType.fromString(request.getOperation());
        if (op == null) {
            return ResponseEnvelope.failure(request.getRequestId(),
                    ErrorPayload.of(ErrorCode.UNKNOWN_OPERATION,
                            "Thao tác không thuộc danh mục 21 operations hợp lệ: '" + request.getOperation() + "'.", false));
        }

        // 3. Auth gate check: only unauthenticated/Trial-allowed operations work without principal
        if (op.isRequiresPrincipal() && !context.isAuthenticated()) {
            return ResponseEnvelope.failure(request.getRequestId(),
                    ErrorPayload.of(ErrorCode.UNAUTHENTICATED,
                            "Thao tác '" + op.name() + "' yêu cầu đăng nhập trước khi thực thi.", false));
        }

        // 4. Resolve handler
        OperationHandler handler = customHandlers.get(op);
        if (handler == null) {
            // Honest error for unconfigured services in this phase (never fake success)
            return ResponseEnvelope.failure(request.getRequestId(),
                    ErrorPayload.of(ErrorCode.INTERNAL_ERROR,
                            "Dịch vụ cho thao tác '" + op.name() + "' chưa được cấu hình trên máy chủ.", false));
        }

        // 5. Execute handler
        return handler.handle(request, context);
    }
}
