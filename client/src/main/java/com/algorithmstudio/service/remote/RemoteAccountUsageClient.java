package com.algorithmstudio.service.remote;

import com.algorithmstudio.protocol.dto.auth.EmptyPayloadDto;
import com.algorithmstudio.protocol.dto.usage.AccountUsageStatsResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Remote client for fetching authenticated weekly algorithm usage statistics (ACCOUNT-USAGE-01).
 *
 * Invariants:
 * 1. Delegates to remote server via ClientSessionCoordinator.
 * 2. Shared transport RPCs are NOT cancelled on UI navigation (stale generation guards suffice).
 * 3. Never fabricates local fake data on network or authentication failure.
 */
public class RemoteAccountUsageClient {

    private static final RemoteAccountUsageClient INSTANCE = new RemoteAccountUsageClient();

    private final ClientSessionCoordinator coordinator;

    public RemoteAccountUsageClient() {
        this(ClientSessionCoordinator.getInstance());
    }

    public RemoteAccountUsageClient(ClientSessionCoordinator coordinator) {
        this.coordinator = Objects.requireNonNull(coordinator, "coordinator cannot be null");
    }

    public static RemoteAccountUsageClient getInstance() {
        return INSTANCE;
    }

    public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
        RequestEnvelope<EmptyPayloadDto> reqEnvelope = RequestEnvelope.of(OperationType.ACCOUNT_USAGE_STATS, new EmptyPayloadDto());
        CompletableFuture<ResponseEnvelope<AccountUsageStatsResponseDto>> rawFuture =
                coordinator.send(reqEnvelope, OperationType.ACCOUNT_USAGE_STATS);

        CompletableFuture<AccountUsageStatsResponseDto> resultFuture = new CompletableFuture<>();

        rawFuture.whenComplete((resp, throwable) -> {
            if (throwable != null) {
                resultFuture.completeExceptionally(throwable);
                return;
            }
            if (resp == null || !resp.isOk() || resp.getData() == null) {
                String msg = (resp != null && resp.getError() != null && resp.getError().getMessage() != null)
                        ? resp.getError().getMessage()
                        : "Truy vấn thống kê sử dụng thất bại.";
                ErrorCode code = null;
                if (resp != null && resp.getError() != null && resp.getError().getCode() != null) {
                    try {
                        code = ErrorCode.valueOf(resp.getError().getCode());
                    } catch (Exception ignored) {}
                }
                resultFuture.completeExceptionally(new ProtocolSyntaxException(
                        code != null ? code : ErrorCode.INTERNAL_ERROR,
                        ClientErrorMapper.mapProtocolError(code, msg)
                ));
                return;
            }
            resultFuture.complete(resp.getData());
        });

        // Note: Do not attach rawFuture.cancel(true) on resultFuture cancellation
        // to prevent invalidating the shared transport session on UI navigation.

        return resultFuture;
    }
}
