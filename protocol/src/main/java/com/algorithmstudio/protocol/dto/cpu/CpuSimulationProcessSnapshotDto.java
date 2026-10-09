package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.Objects;

/**
 * Process state snapshot at a specific point or checkpoint in CPU simulation (PROTOCOL_V1 §7.2 C).
 */
public final class CpuSimulationProcessSnapshotDto implements Serializable {

    private final String name;
    private final int arrival;
    private final int burst;
    private final int priority;
    private final int remainingBurst;
    private final String status;
    private final int currentQueue;
    private final int remainingQuantum;
    private final int firstStart;
    private final int completionTime;

    public CpuSimulationProcessSnapshotDto(
            String name,
            int arrival,
            int burst,
            int priority,
            int remainingBurst,
            String status,
            int currentQueue,
            int remainingQuantum,
            int firstStart,
            int completionTime
    ) {
        this.name = Objects.requireNonNull(name, "name không được null.");
        this.arrival = arrival;
        this.burst = burst;
        this.priority = priority;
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

    public int getArrival() {
        return arrival;
    }

    public int getBurst() {
        return burst;
    }

    public int getPriority() {
        return priority;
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
        CpuSimulationProcessSnapshotDto that = (CpuSimulationProcessSnapshotDto) o;
        return arrival == that.arrival && burst == that.burst && priority == that.priority
                && remainingBurst == that.remainingBurst && currentQueue == that.currentQueue
                && remainingQuantum == that.remainingQuantum && firstStart == that.firstStart
                && completionTime == that.completionTime && name.equals(that.name) && status.equals(that.status);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, arrival, burst, priority, remainingBurst, status, currentQueue, remainingQuantum, firstStart, completionTime);
    }

    @Override
    public String toString() {
        return "CpuSimulationProcessSnapshotDto{name='" + name + "', status='" + status + "', remBurst=" + remainingBurst + '}';
    }
}
