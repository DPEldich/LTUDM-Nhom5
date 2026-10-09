package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Initial frozen configuration snapshot captured before CPU simulation execution (PROTOCOL_V1 §7.2 B).
 */
public final class CpuSimulationSnapshotDto implements Serializable {

    private final String algorithm;
    private final Integer quantum;
    private final String priorityMode;
    private final Integer mlfqQ0;
    private final Integer mlfqQ1;
    private final Integer mlfqQ2;
    private final Integer mlfqBoost;
    private final List<CpuSimulationProcessSnapshotDto> processes;

    public CpuSimulationSnapshotDto(
            String algorithm,
            Integer quantum,
            String priorityMode,
            Integer mlfqQ0,
            Integer mlfqQ1,
            Integer mlfqQ2,
            Integer mlfqBoost,
            List<CpuSimulationProcessSnapshotDto> processes
    ) {
        this.algorithm = Objects.requireNonNull(algorithm, "algorithm không được null.");
        this.quantum = quantum;
        this.priorityMode = priorityMode;
        this.mlfqQ0 = mlfqQ0;
        this.mlfqQ1 = mlfqQ1;
        this.mlfqQ2 = mlfqQ2;
        this.mlfqBoost = mlfqBoost;
        this.processes = processes != null ? Collections.unmodifiableList(new ArrayList<>(processes)) : Collections.emptyList();
    }

    public String getAlgorithm() {
        return algorithm;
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

    public List<CpuSimulationProcessSnapshotDto> getProcesses() {
        return processes;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuSimulationSnapshotDto that = (CpuSimulationSnapshotDto) o;
        return algorithm.equals(that.algorithm) && Objects.equals(quantum, that.quantum)
                && Objects.equals(priorityMode, that.priorityMode) && Objects.equals(mlfqQ0, that.mlfqQ0)
                && Objects.equals(mlfqQ1, that.mlfqQ1) && Objects.equals(mlfqQ2, that.mlfqQ2)
                && Objects.equals(mlfqBoost, that.mlfqBoost) && processes.equals(that.processes);
    }

    @Override
    public int hashCode() {
        return Objects.hash(algorithm, quantum, priorityMode, mlfqQ0, mlfqQ1, mlfqQ2, mlfqBoost, processes);
    }

    @Override
    public String toString() {
        return "CpuSimulationSnapshotDto{algorithm='" + algorithm + "', processCount=" + processes.size() + '}';
    }
}
