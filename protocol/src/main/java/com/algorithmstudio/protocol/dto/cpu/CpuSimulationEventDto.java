package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.Objects;

/**
 * Scheduling event occurring at a specific milestone timestamp (PROTOCOL_V1 §7.2 E).
 */
public final class CpuSimulationEventDto implements Serializable {

    private final int timestamp;
    private final String type;
    private final String processName;
    private final CpuSimulationReasonDto reason;

    public CpuSimulationEventDto(int timestamp, String type, String processName, CpuSimulationReasonDto reason) {
        this.timestamp = timestamp;
        this.type = Objects.requireNonNull(type, "type không được null.");
        this.processName = processName;
        this.reason = Objects.requireNonNull(reason, "reason không được null.");
    }

    public int getTimestamp() {
        return timestamp;
    }

    public String getType() {
        return type;
    }

    public String getProcessName() {
        return processName;
    }

    public CpuSimulationReasonDto getReason() {
        return reason;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuSimulationEventDto that = (CpuSimulationEventDto) o;
        return timestamp == that.timestamp && type.equals(that.type) && Objects.equals(processName, that.processName) && reason.equals(that.reason);
    }

    @Override
    public int hashCode() {
        return Objects.hash(timestamp, type, processName, reason);
    }

    @Override
    public String toString() {
        return "CpuSimulationEventDto{t=" + timestamp + ", type='" + type + "', proc='" + processName + "'}";
    }
}
