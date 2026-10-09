package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;
import com.algorithmstudio.protocol.error.ErrorCode;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Domain exception for server authentication and authorization operations (PROTOCOL_V1 §3.2, §10).
 */
public final class AuthException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<FieldDiagnosticDto> details;
    private final boolean retryable;

    public AuthException(ErrorCode errorCode, String message) {
        this(errorCode, message, Collections.emptyList(), errorCode.isDefaultRetryable());
    }

    public AuthException(ErrorCode errorCode, String message, List<FieldDiagnosticDto> details) {
        this(errorCode, message, details, errorCode.isDefaultRetryable());
    }

    public AuthException(ErrorCode errorCode, String message, List<FieldDiagnosticDto> details, boolean retryable) {
        super(Objects.requireNonNull(message, "message cannot be null"));
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode cannot be null");
        this.details = details != null ? List.copyOf(details) : Collections.emptyList();
        this.retryable = retryable;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public List<FieldDiagnosticDto> getDetails() {
        return details;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
