package com.algorithmstudio.service.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Atomic simulation state frame at an event milestone.
 * Represents the engine state strictly AFTER all events occurring at timestamp have been applied.
 * Invariants:
 * <ul>
 *   <li>At most one running process (or null if idle).</li>
 *   <li>Queue state is stored sparsely via delta and reconstructed from periodic checkpoints.</li>
 *   <li>Completed processes are never present in ready queues or running state.</li>
 * </ul>
 */
public final class CpuSimulationFrame implements Serializable {

    private final int index;
    private final int timestamp;
    private final List<CpuSimulationEvent> events;
    private final String runningProcess;
    private final CpuSimulationDelta delta;
    private final int checkpointIndex;

    public CpuSimulationFrame(
            int index,
            int timestamp,
            List<CpuSimulationEvent> events,
            String runningProcess,
            CpuSimulationDelta delta,
            int checkpointIndex) {
        this.index = index;
        this.timestamp = timestamp;
        this.events = events != null
                ? Collections.unmodifiableList(new ArrayList<>(events))
                : Collections.emptyList();
        this.runningProcess = runningProcess;
        this.delta = Objects.requireNonNull(delta, "Delta không được null.");
        this.checkpointIndex = checkpointIndex;
    }

    public int getIndex() {
        return index;
    }

    public int getTimestamp() {
        return timestamp;
    }

    public List<CpuSimulationEvent> getEvents() {
        return events;
    }

    public String getRunningProcess() {
        return runningProcess;
    }

    public boolean hasRunningProcess() {
        return runningProcess != null;
    }

    public boolean isIdle() {
        return runningProcess == null;
    }

    public CpuSimulationDelta getDelta() {
        return delta;
    }

    public int getCheckpointIndex() {
        return checkpointIndex;
    }

    /**
     * Resolves the ready queue at this frame by deterministic reconstruction from the trace checkpoint.
     */
    public List<String> getReadyQueue(CpuSimulationTrace trace) {
        Objects.requireNonNull(trace, "Trace không được null.");
        return trace.getReadyQueueAt(index);
    }

    /**
     * Resolves the MLFQ queues at this frame by deterministic reconstruction from the trace checkpoint.
     */
    public List<List<String>> getMlfqQueues(CpuSimulationTrace trace) {
        Objects.requireNonNull(trace, "Trace không được null.");
        return trace.getMlfqQueuesAt(index);
    }
}
