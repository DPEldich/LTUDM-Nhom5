package com.algorithmstudio.protocol.envelope;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Standard data payload returned by validation operations (GRAPH_VALIDATE, CPU_VALIDATE).
 */
public final class ValidationResponseDto implements Serializable {

    private final boolean valid;
    private final List<FieldDiagnosticDto> diagnostics;

    public ValidationResponseDto(boolean valid, List<FieldDiagnosticDto> diagnostics) {
        this.valid = valid;
        this.diagnostics = diagnostics != null
                ? Collections.unmodifiableList(new ArrayList<>(diagnostics))
                : Collections.emptyList();
    }

    public static ValidationResponseDto valid() {
        return new ValidationResponseDto(true, Collections.emptyList());
    }

    public static ValidationResponseDto invalid(List<FieldDiagnosticDto> diagnostics) {
        return new ValidationResponseDto(false, diagnostics);
    }

    public boolean isValid() {
        return valid;
    }

    public List<FieldDiagnosticDto> getDiagnostics() {
        return diagnostics;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ValidationResponseDto that = (ValidationResponseDto) o;
        return valid == that.valid && diagnostics.equals(that.diagnostics);
    }

    @Override
    public int hashCode() {
        int result = Boolean.hashCode(valid);
        result = 31 * result + diagnostics.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "ValidationResponseDto{valid=" + valid + ", diagnosticsCount=" + diagnostics.size() + '}';
    }
}
