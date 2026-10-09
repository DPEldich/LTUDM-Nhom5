package com.algorithmstudio.protocol.error;

import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;

import java.util.Collections;
import java.util.List;

/**
 * Exception thrown when a framed message fails UTF-8 decoding, JSON syntax,
 * strict schema validation, or operation resolution.
 * These errors can be converted into an encrypted ResponseEnvelope error on an established channel.
 */
public class ProtocolSyntaxException extends ProtocolException {

    private final ErrorCode errorCode;
    private final List<FieldDiagnosticDto> details;

    public ProtocolSyntaxException(ErrorCode errorCode, String message) {
        this(errorCode, message, Collections.emptyList(), null);
    }

    public ProtocolSyntaxException(ErrorCode errorCode, String message, Throwable cause) {
        this(errorCode, message, Collections.emptyList(), cause);
    }

    public ProtocolSyntaxException(ErrorCode errorCode, String message, List<FieldDiagnosticDto> details) {
        this(errorCode, message, details, null);
    }

    public ProtocolSyntaxException(ErrorCode errorCode, String message, List<FieldDiagnosticDto> details, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode != null ? errorCode : ErrorCode.BAD_REQUEST;
        this.details = details != null ? Collections.unmodifiableList(details) : Collections.emptyList();
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public List<FieldDiagnosticDto> getDetails() {
        return details;
    }
}
