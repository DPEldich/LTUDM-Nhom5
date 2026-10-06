package com.algorithmstudio.service.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Sparse queue mutation operation for reconstructing queue states across frames.
 */
public final class CpuSimulationQueueOperation implements Serializable {

    public enum Type {
        ADD_TAIL,
        ADD_HEAD,
        POLL_HEAD,
        REMOVE,
        CLEAR_AND_SET
    }

    private final int queueIndex; // -1 for single readyQueue, 0/1/2 for MLFQ
    private final Type type;
    private final String processName;
    private final List<String> processNames;

    private CpuSimulationQueueOperation(int queueIndex, Type type, String processName, List<String> processNames) {
        this.queueIndex = queueIndex;
        this.type = Objects.requireNonNull(type, "Operation type không được null.");
        this.processName = processName;
        this.processNames = processNames != null
                ? Collections.unmodifiableList(new ArrayList<>(processNames))
                : Collections.emptyList();
    }

    public static CpuSimulationQueueOperation addTail(int queueIndex, String processName) {
        return new CpuSimulationQueueOperation(queueIndex, Type.ADD_TAIL, Objects.requireNonNull(processName), null);
    }

    public static CpuSimulationQueueOperation addHead(int queueIndex, String processName) {
        return new CpuSimulationQueueOperation(queueIndex, Type.ADD_HEAD, Objects.requireNonNull(processName), null);
    }

    public static CpuSimulationQueueOperation pollHead(int queueIndex, String processName) {
        return new CpuSimulationQueueOperation(queueIndex, Type.POLL_HEAD, Objects.requireNonNull(processName), null);
    }

    public static CpuSimulationQueueOperation remove(int queueIndex, String processName) {
        return new CpuSimulationQueueOperation(queueIndex, Type.REMOVE, Objects.requireNonNull(processName), null);
    }

    public static CpuSimulationQueueOperation clearAndSet(int queueIndex, List<String> processNames) {
        return new CpuSimulationQueueOperation(queueIndex, Type.CLEAR_AND_SET, null, processNames);
    }

    public int getQueueIndex() {
        return queueIndex;
    }

    public Type getType() {
        return type;
    }

    public String getProcessName() {
        return processName;
    }

    public List<String> getProcessNames() {
        return processNames;
    }

    /**
     * Number of individual operations charged to the budget.
     */
    public int getOperationCount() {
        if (type == Type.CLEAR_AND_SET) {
            return 1 + processNames.size();
        }
        return 1;
    }
}
