package com.algorithmstudio.service.cpu;

import java.io.Serializable;
import java.util.Objects;

/**
 * Immutable snapshot of a process's scheduling state at a specific simulation frame.
 */
public record CpuSimulationProcessSnapshot(
        String name,
        int arrival,
        int burst,
        int priority,
        int remainingBurst,
        CpuSimulationProcessStatus status,
        int currentQueue,
        int remainingQuantum,
        int firstStart,
        int completionTime
) implements Serializable {

    public CpuSimulationProcessSnapshot {
        Objects.requireNonNull(name, "Tên tiến trình không được null.");
        Objects.requireNonNull(status, "Trạng thái tiến trình không được null.");
    }

    public int getTurnaroundTime() {
        if (completionTime < 0) {
            return -1;
        }
        return completionTime - arrival;
    }

    public int getWaitingTime() {
        if (completionTime < 0) {
            return -1;
        }
        return getTurnaroundTime() - burst;
    }

    public int getResponseTime() {
        if (firstStart < 0) {
            return -1;
        }
        return firstStart - arrival;
    }

    public boolean isCompleted() {
        return status == CpuSimulationProcessStatus.COMPLETED;
    }

    public boolean isRunning() {
        return status == CpuSimulationProcessStatus.RUNNING;
    }

    public boolean isReady() {
        return status == CpuSimulationProcessStatus.READY;
    }

    public boolean isNotArrived() {
        return status == CpuSimulationProcessStatus.NOT_ARRIVED;
    }
}
