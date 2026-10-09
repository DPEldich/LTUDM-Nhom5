package com.algorithmstudio.service.cpu;

/**
 * Exception thrown when comparison snapshot capture, validation, or scheduling fails.
 * Carries field context (for input configuration errors) and/or algorithm context
 * (for scheduling execution errors).
 */
public class CpuComparisonException extends IllegalArgumentException {

    private final String field;
    private final String algorithm;

    public CpuComparisonException(String message) {
        this(message, null, null, null);
    }

    public CpuComparisonException(String message, String field) {
        this(message, field, null, null);
    }

    public CpuComparisonException(String message, String field, Throwable cause) {
        this(message, field, null, cause);
    }

    public CpuComparisonException(String message, String field, String algorithm, Throwable cause) {
        super(message, cause);
        this.field = field;
        this.algorithm = algorithm;
    }

    public static CpuComparisonException forField(String message, String field) {
        return new CpuComparisonException(message, field, null, null);
    }

    public static CpuComparisonException forField(String message, String field, Throwable cause) {
        return new CpuComparisonException(message, field, null, cause);
    }

    public static CpuComparisonException forAlgorithm(String message, String algorithm, Throwable cause) {
        return new CpuComparisonException(message, null, algorithm, cause);
    }

    public String getField() {
        return field;
    }

    public String getAlgorithm() {
        return algorithm;
    }
}
