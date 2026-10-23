package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.ProfileUpdateRequestDto;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.envelope.ErrorPayload;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.server.compute.ServerBusyException;
import com.algorithmstudio.server.connection.ConnectionRegistry;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;

import java.util.Collections;
import java.util.Objects;

/**
 * Operation handlers binding Protocol v1 authentication envelopes to AuthService.
 * (PROTOCOL_V1 §4.2, §7, OPERATION_SCHEMAS).
 */
public final class AuthHandlers {

    private AuthHandlers() {}

    /**
     * Registers all 6 authentication and session management handlers onto the dispatcher.
     *
     * @param dispatcher operation dispatcher
     * @param authService business authentication service
     * @param registry connection registry for session invalidation on password change
     */
    public static void register(OperationDispatcher dispatcher, AuthService authService, ConnectionRegistry registry) {
        Objects.requireNonNull(dispatcher, "dispatcher cannot be null");
        Objects.requireNonNull(authService, "authService cannot be null");

        // 1. AUTH_REGISTER
        dispatcher.registerHandler(OperationType.AUTH_REGISTER, (req, ctx) -> {
            try {
                RegisterRequestDto payload = (RegisterRequestDto) req.getPayload();
                PublicProfileDto profile = authService.register(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), new AuthProfileResponseDto(profile));
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình đăng ký.");
            }
        });

        // 2. AUTH_LOGIN
        dispatcher.registerHandler(OperationType.AUTH_LOGIN, (req, ctx) -> {
            try {
                LoginRequestDto payload = (LoginRequestDto) req.getPayload();
                PublicProfileDto profile = authService.login(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), new AuthProfileResponseDto(profile));
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình đăng nhập.");
            }
        });

        // 3. AUTH_ME
        dispatcher.registerHandler(OperationType.AUTH_ME, (req, ctx) -> {
            try {
                PublicProfileDto profile = authService.getProfile(ctx);
                return ResponseEnvelope.success(req.getRequestId(), new AuthProfileResponseDto(profile));
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình truy vấn hồ sơ.");
            }
        });

        // 4. AUTH_LOGOUT
        dispatcher.registerHandler(OperationType.AUTH_LOGOUT, (req, ctx) -> {
            try {
                SuccessResponseDto success = authService.logout(ctx);
                return ResponseEnvelope.success(req.getRequestId(), success);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình đăng xuất.");
            }
        });

        // 5. PROFILE_UPDATE
        dispatcher.registerHandler(OperationType.PROFILE_UPDATE, (req, ctx) -> {
            try {
                ProfileUpdateRequestDto payload = (ProfileUpdateRequestDto) req.getPayload();
                PublicProfileDto profile = authService.updateProfile(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), new AuthProfileResponseDto(profile));
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình cập nhật hồ sơ.");
            }
        });

        // 6. PASSWORD_CHANGE
        dispatcher.registerHandler(OperationType.PASSWORD_CHANGE, (req, ctx) -> {
            try {
                PasswordChangeRequestDto payload = (PasswordChangeRequestDto) req.getPayload();
                SuccessResponseDto success = authService.changePassword(payload, ctx, registry);
                return ResponseEnvelope.success(req.getRequestId(), success);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình đổi mật khẩu.");
            }
        });

        // 7. PASSWORD_VERIFY
        dispatcher.registerHandler(OperationType.PASSWORD_VERIFY, (req, ctx) -> {
            try {
                PasswordVerifyRequestDto payload = (PasswordVerifyRequestDto) req.getPayload();
                SuccessResponseDto success = authService.verifyPassword(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), success);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình xác thực mật khẩu.");
            }
        });
    }

    private static ResponseEnvelope<?> handleFailure(String requestId, Exception e, String defaultInternalMsg) throws Exception {
        if (e instanceof InterruptedException) {
            throw e;
        }
        if (e instanceof AuthException ae) {
            return ResponseEnvelope.failure(requestId,
                    new ErrorPayload(ae.getErrorCode().name(), ae.getMessage(), ae.getDetails(), ae.isRetryable()));
        }
        if (e instanceof ServerBusyException || (e.getCause() instanceof ServerBusyException)) {
            return ResponseEnvelope.failure(requestId,
                    new ErrorPayload(ErrorCode.SERVER_BUSY.name(),
                            "Hệ thống xác thực đang bận xử lý tính toán mật mã. Vui lòng thử lại sau.",
                            Collections.emptyList(), true));
        }
        return ResponseEnvelope.failure(requestId,
                new ErrorPayload(ErrorCode.INTERNAL_ERROR.name(), defaultInternalMsg, Collections.emptyList(), false));
    }
}
