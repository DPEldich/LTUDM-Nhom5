package com.algorithmstudio.protocol.envelope;

import com.algorithmstudio.protocol.error.ErrorCode;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Standard error payload returned in ResponseEnvelope when ok is false (PROTOCOL_V1 §3.2, §3.3).
 */
public final class ErrorPayload implements Serializable {

    private final String code;
    private final String message;
    private final List<FieldDiagnosticDto> details;
    private final boolean retryable;

    public ErrorPayload(String code, String message, List<FieldDiagnosticDto> details, boolean retryable) {
        this.code = Objects.requireNonNull(code, "code không được null.");
        this.message = Objects.requireNonNull(message, "message không được null.");
        this.details = details != null ? Collections.unmodifiableList(new ArrayList<>(details)) : Collections.emptyList();
        this.retryable = retryable;
    }

    public static ErrorPayload of(ErrorCode errorCode, String message) {
        return new ErrorPayload(errorCode.name(), message, Collections.emptyList(), errorCode.isDefaultRetryable());
    }

    public static ErrorPayload of(ErrorCode errorCode, String message, List<FieldDiagnosticDto> details) {
        return new ErrorPayload(errorCode.name(), message, details, errorCode.isDefaultRetryable());
    }

    public static ErrorPayload of(ErrorCode errorCode, String message, boolean retryable) {
        return new ErrorPayload(errorCode.name(), message, Collections.emptyList(), retryable);
    }

    public static ErrorPayload of(ErrorCode errorCode, String message, List<FieldDiagnosticDto> details, boolean retryable) {
        return new ErrorPayload(errorCode.name(), message, details, retryable);
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public List<FieldDiagnosticDto> getDetails() {
        return details;
    }

    public boolean isRetryable() {
        return retryable;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ErrorPayload that = (ErrorPayload) o;
        return retryable == that.retryable && code.equals(that.code) && message.equals(that.message) && details.equals(that.details);
    }

    @Override
    public int hashCode() {
        return Objects.hash(code, message, details, retryable);
    }

    @Override
    public String toString() {
        return "ErrorPayload{code='" + code + "', message='" + message + "', retryable=" + retryable + ", details=" + details + '}';
    }
}
