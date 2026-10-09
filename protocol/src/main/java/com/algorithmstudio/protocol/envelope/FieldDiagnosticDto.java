package com.algorithmstudio.protocol.envelope;

import java.io.Serializable;
import java.util.Objects;

/**
 * Diagnostic record reporting a field-level error or warning in payload validation.
 */
public record FieldDiagnosticDto(
        String field,
        String severity,
        String message
) implements Serializable {

    public FieldDiagnosticDto {
        Objects.requireNonNull(severity, "severity không được null.");
        Objects.requireNonNull(message, "message không được null.");
    }

    public static FieldDiagnosticDto error(String field, String message) {
        return new FieldDiagnosticDto(field, "ERROR", message);
    }

    public static FieldDiagnosticDto warning(String field, String message) {
        return new FieldDiagnosticDto(field, "WARNING", message);
    }
}
