package com.algorithmstudio.service.remote;

import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolException;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.protocol.transport.TransportException;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

/**
 * Maps protocol error codes and transport exceptions to clean, user-friendly
 * Vietnamese messages without leaking internal stack traces, DB schemas, or cryptographic secrets.
 */
public final class ClientErrorMapper {

    private ClientErrorMapper() {}

    public static String toUserFriendlyMessage(Throwable throwable) {
        if (throwable == null) {
            return "Đã xảy ra lỗi không xác định.";
        }

        Throwable cause = unwrap(throwable);

        if (cause instanceof ProtocolSyntaxException pse) {
            if (pse.getErrorCode() == ErrorCode.VALIDATION_FAILED && !pse.getDetails().isEmpty()) {
                String diagnostics = pse.getDetails().stream()
                        .filter(detail -> detail != null && "ERROR".equals(detail.severity()))
                        .map(detail -> detail.message())
                        .filter(message -> !message.isBlank())
                        .distinct()
                        .collect(java.util.stream.Collectors.joining("\n"));
                if (!diagnostics.isBlank()) {
                    return diagnostics;
                }
            }
            return mapProtocolError(pse.getErrorCode(), pse.getMessage());
        }

        if (cause instanceof ProtocolException pe) {
            return pe.getMessage() != null && !pe.getMessage().isBlank() ? pe.getMessage() : "Lỗi giao thức.";
        }

        if (cause instanceof CancellationException) {
            return "Thao tác đã bị hủy.";
        }

        if (cause instanceof SocketTimeoutException || cause instanceof TimeoutException) {
            return "Hết thời gian chờ phản hồi từ máy chủ (quá thời hạn xử lý).";
        }

        if (cause instanceof ConnectException) {
            return "Không thể kết nối đến máy chủ. Máy chủ đang tắt hoặc sai địa chỉ/cổng.";
        }

        if (cause instanceof SocketException) {
            return "Kết nối mạng đến máy chủ bị gián đoạn hoặc đã bị đóng.";
        }

        if (cause instanceof TransportException te) {
            String msg = te.getMessage();
            if (msg != null && msg.contains("PIN")) {
                return "Chứng thực bảo mật thất bại: Khóa công khai máy chủ không khớp với cấu hình PIN.";
            }
            if (msg != null && msg.contains("Connection refused")) {
                return "Không thể kết nối đến máy chủ. Vui lòng kiểm tra trạng thái máy chủ.";
            }
            return "Lỗi truyền tải mạng: " + (msg != null ? msg : "Không xác định");
        }

        if (cause instanceof IllegalArgumentException || cause instanceof IllegalStateException) {
            return cause.getMessage() != null ? cause.getMessage() : "Yêu cầu không hợp lệ.";
        }

        return "Không thể hoàn thành yêu cầu: " + (cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName());
    }

    public static String mapProtocolError(ErrorCode code, String rawMessage) {
        if (code == null) {
            return rawMessage != null && !rawMessage.isBlank() ? rawMessage : "Lỗi giao thức không xác định.";
        }

        return switch (code) {
            case UNAUTHENTICATED -> "Yêu cầu đăng nhập để thực hiện thao tác này.";
            case EMAIL_LINK_REQUIRED -> "Tài khoản cần liên kết email trước khi đổi mật khẩu.";
            case OTP_REQUIRED -> "Vui lòng xác nhận lại mã email để đổi mật khẩu.";
            case INVALID_CREDENTIALS -> "Tên đăng nhập hoặc mật khẩu không chính xác.";
            case USERNAME_TAKEN -> "Tên đăng nhập đã tồn tại trên hệ thống. Vui lòng chọn tên khác.";
            case VALIDATION_FAILED -> (rawMessage != null && !rawMessage.isBlank())
                    ? rawMessage
                    : "Dữ liệu nhập vào không hợp lệ.";
            case BAD_REQUEST -> (rawMessage != null && !rawMessage.isBlank())
                    ? rawMessage
                    : "Yêu cầu không hợp lệ hoặc sai định dạng.";
            case UNSUPPORTED_VERSION -> "Phiên bản giao thức không được máy chủ hỗ trợ.";
            case UNKNOWN_OPERATION -> "Thao tác không được máy chủ hỗ trợ.";
            case FORBIDDEN -> "Bạn không có quyền thực hiện thao tác này.";
            case NOT_FOUND -> "Không tìm thấy tài nguyên yêu cầu.";
            case CONFLICT -> "Xung đột trạng thái dữ liệu trên hệ thống.";
            case RESOURCE_LIMIT -> "Dữ liệu vượt quá giới hạn tài nguyên của hệ thống.";
            case SERVER_BUSY -> "Máy chủ đang bận xử lý tác vụ khác. Vui lòng thử lại sau.";
            case TIMEOUT -> "Hết thời gian chờ xử lý từ máy chủ.";
            case DATABASE_UNAVAILABLE -> "Cơ sở dữ liệu máy chủ tạm thời không khả dụng.";
            case INTERNAL_ERROR -> "Máy chủ gặp sự cố nội bộ. Vui lòng thử lại sau.";
        };
    }

    private static Throwable unwrap(Throwable t) {
        Throwable curr = t;
        while (curr.getCause() != null && (curr instanceof ExecutionException || curr.getClass().getName().contains("CompletionException"))) {
            curr = curr.getCause();
        }
        return curr;
    }
}
