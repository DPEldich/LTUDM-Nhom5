package com.algorithmstudio.server.algorithm;

import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;
import com.algorithmstudio.protocol.error.ErrorCode;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Domain exception for algorithm execution errors carrying an exact protocol ErrorCode
 * and optional field diagnostics (PROTOCOL_V1 §4.1, §4.3, OPERATION_SCHEMAS).
 */
public class AlgorithmException extends Exception {

    private final ErrorCode errorCode;
    private final List<FieldDiagnosticDto> details;
    private final boolean retryable;

    public AlgorithmException(ErrorCode errorCode, String message) {
        this(errorCode, message, Collections.emptyList(), errorCode.isDefaultRetryable());
    }

    public AlgorithmException(ErrorCode errorCode, String message, List<FieldDiagnosticDto> details) {
        this(errorCode, message, details, errorCode.isDefaultRetryable());
    }

    public AlgorithmException(ErrorCode errorCode, String message, List<FieldDiagnosticDto> details, boolean retryable) {
        super(message);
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
