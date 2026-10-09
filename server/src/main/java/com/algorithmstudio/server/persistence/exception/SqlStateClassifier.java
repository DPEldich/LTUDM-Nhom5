package com.algorithmstudio.server.persistence.exception;

import com.algorithmstudio.protocol.error.ErrorCode;

import java.sql.SQLException;

/**
 * Classifies PostgreSQL SQLExceptions by SQLState into safe protocol ErrorCodes
 * without leaking raw SQL statements, queries, or database internals.
 * PROTOCOL_V1 §10, BE-05 requirements.
 */
public final class SqlStateClassifier {

    private SqlStateClassifier() {}

    public static ErrorCode classify(SQLException e) {
        if (e == null) {
            return ErrorCode.INTERNAL_ERROR;
        }
        String sqlState = e.getSQLState();
        if (sqlState == null) {
            if (e.getCause() instanceof SQLException causeSql) {
                ErrorCode causeCode = classify(causeSql);
                if (causeCode != ErrorCode.INTERNAL_ERROR) {
                    return causeCode;
                }
            }
            if (e instanceof java.sql.SQLTransientConnectionException) {
                return ErrorCode.DATABASE_UNAVAILABLE;
            }
            return ErrorCode.INTERNAL_ERROR;
        }

        return switch (sqlState) {
            case "23505" -> ErrorCode.CONFLICT;          // unique_violation
            case "23503" -> ErrorCode.NOT_FOUND;         // foreign_key_violation
            case "23514" -> ErrorCode.VALIDATION_FAILED; // check_violation
            case "23502" -> ErrorCode.VALIDATION_FAILED; // not_null_violation
            case "42501" -> ErrorCode.FORBIDDEN;         // insufficient_privilege
            case "57014" -> ErrorCode.TIMEOUT;           // query_canceled
            case "08001", "08003", "08006", "08007", "57P01", "57P02", "57P03" ->
                    ErrorCode.DATABASE_UNAVAILABLE;      // connection/admin shutdown
            default -> {
                if (sqlState.startsWith("08")) {
                    yield ErrorCode.DATABASE_UNAVAILABLE;
                }
                yield ErrorCode.INTERNAL_ERROR;
            }
        };
    }

    public static String safeMessage(SQLException e) {
        ErrorCode code = classify(e);
        return switch (code) {
            case CONFLICT -> "Dữ liệu bị xung đột hoặc đã tồn tại trong hệ thống.";
            case NOT_FOUND -> "Không tìm thấy tài nguyên tham chiếu hợp lệ.";
            case VALIDATION_FAILED -> "Dữ liệu không đáp ứng các ràng buộc hợp lệ của cơ sở dữ liệu.";
            case FORBIDDEN -> "Không đủ quyền hạn thực hiện thao tác trên cơ sở dữ liệu.";
            case TIMEOUT -> "Thời gian truy vấn cơ sở dữ liệu vượt quá thời hạn cho phép.";
            case DATABASE_UNAVAILABLE -> "Cơ sở dữ liệu tạm thời không phản hồi. Vui lòng thử lại sau.";
            default -> "Đã xảy ra lỗi nội bộ khi xử lý dữ liệu.";
        };
    }
}
