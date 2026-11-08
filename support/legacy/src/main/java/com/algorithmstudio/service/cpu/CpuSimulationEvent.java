package com.algorithmstudio.service.cpu;

import java.io.Serializable;
import java.util.Objects;

/**
 * An individual scheduling event occurring at a specific milestone timestamp.
 */
public record CpuSimulationEvent(
        int timestamp,
        CpuSimulationEventType type,
        String processName,
        CpuSimulationReason reason
) implements Serializable {

    public CpuSimulationEvent {
        Objects.requireNonNull(type, "Loại sự kiện không được null.");
        Objects.requireNonNull(reason, "Lý do sự kiện không được null.");
    }

    public boolean isIdleEvent() {
        return type == CpuSimulationEventType.IDLE_START || type == CpuSimulationEventType.IDLE_END;
    }
}
