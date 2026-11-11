package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Input configuration payload for CPU_VALIDATE, CPU_SCHEDULE, and CPU_TRACE operations.
 * Preserves all configuration fields including values unused by the selected algorithm.
 */
public final class CpuInputDto implements Serializable {

    public static final int DEFAULT_QUANTUM = 3;
    public static final String DEFAULT_PRIORITY_MODE = "Lower number = higher priority";
    public static final int DEFAULT_MLFQ_Q0 = 2;
    public static final int DEFAULT_MLFQ_Q1 = 4;
    public static final int DEFAULT_MLFQ_Q2 = 8;
    public static final int DEFAULT_MLFQ_BOOST = 20;

    private final String algorithm;
    private final List<ProcessInputDto> processes;
    private final Integer quantum;
    private final String priorityMode;
    private final Integer mlfqQ0;
    private final Integer mlfqQ1;
    private final Integer mlfqQ2;
    private final Integer mlfqBoost;
    private final String runId;

    public CpuInputDto(
            String algorithm,
            List<ProcessInputDto> processes,
            Integer quantum,
            String priorityMode,
            Integer mlfqQ0,
            Integer mlfqQ1,
            Integer mlfqQ2,
            Integer mlfqBoost
    ) {
        this(algorithm, processes, quantum, priorityMode, mlfqQ0, mlfqQ1, mlfqQ2, mlfqBoost, null);
    }

    public CpuInputDto(
            String algorithm,
            List<ProcessInputDto> processes,
            Integer quantum,
            String priorityMode,
            Integer mlfqQ0,
            Integer mlfqQ1,
            Integer mlfqQ2,
            Integer mlfqBoost,
            String runId
    ) {
        this.algorithm = Objects.requireNonNull(algorithm, "algorithm không được null.");
        this.processes = processes != null ? Collections.unmodifiableList(new ArrayList<>(processes)) : Collections.emptyList();
        this.quantum = quantum != null ? quantum : DEFAULT_QUANTUM;
        this.priorityMode = (priorityMode != null && !priorityMode.isBlank()) ? priorityMode : DEFAULT_PRIORITY_MODE;
        this.mlfqQ0 = mlfqQ0 != null ? mlfqQ0 : DEFAULT_MLFQ_Q0;
        this.mlfqQ1 = mlfqQ1 != null ? mlfqQ1 : DEFAULT_MLFQ_Q1;
        this.mlfqQ2 = mlfqQ2 != null ? mlfqQ2 : DEFAULT_MLFQ_Q2;
        this.mlfqBoost = mlfqBoost != null ? mlfqBoost : DEFAULT_MLFQ_BOOST;
        this.runId = runId;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public List<ProcessInputDto> getProcesses() {
        return processes;
    }

    public Integer getQuantum() {
        return quantum;
    }

    public String getPriorityMode() {
        return priorityMode;
    }

    public Integer getMlfqQ0() {
        return mlfqQ0;
    }

    public Integer getMlfqQ1() {
        return mlfqQ1;
    }

    public Integer getMlfqQ2() {
        return mlfqQ2;
    }

    public Integer getMlfqBoost() {
        return mlfqBoost;
    }

    public String getRunId() {
        return runId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuInputDto that = (CpuInputDto) o;
        return algorithm.equals(that.algorithm) && processes.equals(that.processes)
                && Objects.equals(quantum, that.quantum) && Objects.equals(priorityMode, that.priorityMode)
                && Objects.equals(mlfqQ0, that.mlfqQ0) && Objects.equals(mlfqQ1, that.mlfqQ1)
                && Objects.equals(mlfqQ2, that.mlfqQ2) && Objects.equals(mlfqBoost, that.mlfqBoost)
                && Objects.equals(runId, that.runId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(algorithm, processes, quantum, priorityMode, mlfqQ0, mlfqQ1, mlfqQ2, mlfqBoost, runId);
    }

    @Override
    public String toString() {
        return "CpuInputDto{algorithm='" + algorithm + "', processes=" + processes.size() + ", quantum=" + quantum + ", runId='" + runId + "'}";
    }
}
