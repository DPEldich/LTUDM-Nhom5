package com.algorithmstudio.service.cpu;

/**
 * Exception thrown when CPU simulation trace recording encounters a validation failure,
 * budget limit breach, or inconsistent internal state.
 */
public class CpuSimulationException extends RuntimeException {

    private final String field;

    public CpuSimulationException(String message) {
        super(message);
        this.field = null;
    }

    public CpuSimulationException(String message, String field) {
        super(message);
        this.field = field;
    }

    public CpuSimulationException(String message, Throwable cause) {
        super(message, cause);
        this.field = null;
    }

    public CpuSimulationException(String message, String field, Throwable cause) {
        super(message, cause);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
