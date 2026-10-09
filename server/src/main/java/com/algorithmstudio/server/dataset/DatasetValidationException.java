package com.algorithmstudio.server.dataset;

import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;
import com.algorithmstudio.protocol.error.ErrorCode;

import java.util.Collections;
import java.util.List;

/**
 * Exception thrown when dataset validation fails.
 */
public class DatasetValidationException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<FieldDiagnosticDto> details;

    public DatasetValidationException(String message) {
        this(ErrorCode.VALIDATION_FAILED, message, Collections.emptyList());
    }

    public DatasetValidationException(ErrorCode errorCode, String message) {
        this(errorCode, message, Collections.emptyList());
    }

    public DatasetValidationException(ErrorCode errorCode, String message, List<FieldDiagnosticDto> details) {
        super(message);
        this.errorCode = errorCode != null ? errorCode : ErrorCode.VALIDATION_FAILED;
        this.details = details != null ? List.copyOf(details) : Collections.emptyList();
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public List<FieldDiagnosticDto> getDetails() {
        return details;
    }
}
