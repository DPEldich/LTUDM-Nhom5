package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Detailed scheduling explanation for an event in CPU simulation (PROTOCOL_V1 §7.2 F).
 */
public final class CpuSimulationReasonDto implements Serializable {

    private final String code;
    private final String targetProcess;
    private final String secondaryProcess;
    private final int queueIndex;
    private final int remainingBurst;
    private final int quantum;
    private final int priority;
    private final String description;
    private final Map<String, Object> details;

    public CpuSimulationReasonDto(
            String code,
            String targetProcess,
            String secondaryProcess,
            int queueIndex,
            int remainingBurst,
            int quantum,
            int priority,
            String description,
            Map<String, Object> details
    ) {
        this.code = Objects.requireNonNull(code, "code không được null.");
        this.targetProcess = targetProcess;
        this.secondaryProcess = secondaryProcess;
        this.queueIndex = queueIndex;
        this.remainingBurst = remainingBurst;
        this.quantum = quantum;
        this.priority = priority;
        this.description = description != null ? description : "";
        this.details = details != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(details))
                : Collections.emptyMap();
    }

    public String getCode() {
        return code;
    }

    public String getTargetProcess() {
        return targetProcess;
    }

    public String getSecondaryProcess() {
        return secondaryProcess;
    }

    public int getQueueIndex() {
        return queueIndex;
    }

    public int getRemainingBurst() {
        return remainingBurst;
    }

    public int getQuantum() {
        return quantum;
    }

    public int getPriority() {
        return priority;
    }

    public String getDescription() {
        return description;
    }

    public Map<String, Object> getDetails() {
        return details;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuSimulationReasonDto that = (CpuSimulationReasonDto) o;
        return queueIndex == that.queueIndex && remainingBurst == that.remainingBurst
                && quantum == that.quantum && priority == that.priority && code.equals(that.code)
                && Objects.equals(targetProcess, that.targetProcess)
                && Objects.equals(secondaryProcess, that.secondaryProcess)
                && description.equals(that.description) && details.equals(that.details);
    }

    @Override
    public int hashCode() {
        return Objects.hash(code, targetProcess, secondaryProcess, queueIndex, remainingBurst, quantum, priority, description, details);
    }

    @Override
    public String toString() {
        return "CpuSimulationReasonDto{code='" + code + "', target='" + targetProcess + "', desc='" + description + "'}";
    }
}
