package com.algorithmstudio.service.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Sparse state transition delta between consecutive simulation frames.
 * Captures only the processes whose scheduling properties mutated, alongside
 * the sparse queue operations and running process.
 * Does NOT persist full queue lists on every frame.
 */
public final class CpuSimulationDelta implements Serializable {

    /**
     * Delta record for an individual process mutation.
     */
    public record ProcessStateDelta(
            String name,
            int remainingBurst,
            CpuSimulationProcessStatus status,
            int currentQueue,
            int remainingQuantum,
            int firstStart,
            int completionTime
    ) implements Serializable {
        public ProcessStateDelta {
            Objects.requireNonNull(name, "Tên tiến trình không được null.");
            Objects.requireNonNull(status, "Trạng thái tiến trình không được null.");
        }
    }

    private final List<ProcessStateDelta> processDeltas;
    private final List<CpuSimulationQueueOperation> queueOperations;
    private final String runningProcess;

    public CpuSimulationDelta(
            List<ProcessStateDelta> processDeltas,
            List<CpuSimulationQueueOperation> queueOperations,
            String runningProcess) {
        this.processDeltas = processDeltas != null
                ? Collections.unmodifiableList(new ArrayList<>(processDeltas))
                : Collections.emptyList();
        this.queueOperations = queueOperations != null
                ? Collections.unmodifiableList(new ArrayList<>(queueOperations))
                : Collections.emptyList();
        this.runningProcess = runningProcess;
    }

    public List<ProcessStateDelta> getProcessDeltas() {
        return processDeltas;
    }

    public List<CpuSimulationQueueOperation> getQueueOperations() {
        return queueOperations;
    }

    public String getRunningProcess() {
        return runningProcess;
    }

    public int getOperationCount() {
        int ops = processDeltas.size();
        for (CpuSimulationQueueOperation qo : queueOperations) {
            ops += qo.getOperationCount();
        }
        return ops;
    }
}
