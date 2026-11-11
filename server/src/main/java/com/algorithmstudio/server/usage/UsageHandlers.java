package com.algorithmstudio.server.usage;

import com.algorithmstudio.protocol.dto.usage.AccountUsageStatsResponseDto;
import com.algorithmstudio.protocol.envelope.ErrorPayload;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;

import java.util.Collections;
import java.util.Objects;
import java.util.UUID;

/**
 * Operation handler for ACCOUNT_USAGE_STATS (ACCOUNT-USAGE-01).
 * Strictly requires authenticated principal; derives userId from principal only.
 */
public final class UsageHandlers {

    private UsageHandlers() {}

    public static void register(OperationDispatcher dispatcher, AccountUsageService service) {
        Objects.requireNonNull(dispatcher, "dispatcher cannot be null");
        Objects.requireNonNull(service, "service cannot be null");

        dispatcher.registerHandler(OperationType.ACCOUNT_USAGE_STATS, (req, ctx) -> {
            try {
                if (ctx == null || !ctx.isAuthenticated() || ctx.getPrincipal() == null) {
                    return ResponseEnvelope.failure(req.getRequestId(),
                            ErrorPayload.of(ErrorCode.UNAUTHENTICATED,
                                    "Thao tác 'ACCOUNT_USAGE_STATS' yêu cầu đăng nhập trước khi thực thi.", false));
                }

                UUID userId = ctx.getPrincipal().getUserId();
                AccountUsageStatsResponseDto stats = service.getWeeklyStats(userId);
                return ResponseEnvelope.success(req.getRequestId(), stats);
            } catch (Exception e) {
                System.err.println("Lỗi máy chủ nội bộ khi xử lý ACCOUNT_USAGE_STATS: " + e.getMessage());
                return ResponseEnvelope.failure(req.getRequestId(),
                        ErrorPayload.of(ErrorCode.INTERNAL_ERROR,
                                "Lỗi máy chủ nội bộ trong quá trình truy vấn thống kê tài khoản.",
                                Collections.emptyList(), false));
            }
        });
    }
}
