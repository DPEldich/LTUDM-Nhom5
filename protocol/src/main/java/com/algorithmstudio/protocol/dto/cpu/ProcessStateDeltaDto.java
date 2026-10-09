package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.Objects;

/**
 * Sparse state transition for an individual process between frames (PROTOCOL_V1 §7.2 G).
 */
public final class ProcessStateDeltaDto implements Serializable {

    private final String name;
    private final int remainingBurst;
    private final String status;
    private final int currentQueue;
    private final int remainingQuantum;
    private final int firstStart;
    private final int completionTime;

    public ProcessStateDeltaDto(
            String name,
            int remainingBurst,
            String status,
            int currentQueue,
            int remainingQuantum,
            int firstStart,
            int completionTime
    ) {
        this.name = Objects.requireNonNull(name, "name không được null.");
        this.remainingBurst = remainingBurst;
        this.status = Objects.requireNonNull(status, "status không được null.");
        this.currentQueue = currentQueue;
        this.remainingQuantum = remainingQuantum;
        this.firstStart = firstStart;
        this.completionTime = completionTime;
    }

    public String getName() {
        return name;
    }

    public int getRemainingBurst() {
        return remainingBurst;
    }

    public String getStatus() {
        return status;
    }

    public int getCurrentQueue() {
        return currentQueue;
    }

    public int getRemainingQuantum() {
        return remainingQuantum;
    }

    public int getFirstStart() {
        return firstStart;
    }

    public int getCompletionTime() {
        return completionTime;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ProcessStateDeltaDto that = (ProcessStateDeltaDto) o;
        return remainingBurst == that.remainingBurst && currentQueue == that.currentQueue
                && remainingQuantum == that.remainingQuantum && firstStart == that.firstStart
                && completionTime == that.completionTime && name.equals(that.name) && status.equals(that.status);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, remainingBurst, status, currentQueue, remainingQuantum, firstStart, completionTime);
    }

    @Override
    public String toString() {
        return "ProcessStateDeltaDto{name='" + name + "', status='" + status + "', rem=" + remainingBurst + '}';
    }
}
