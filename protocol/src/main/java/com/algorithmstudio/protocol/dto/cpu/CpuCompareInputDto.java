package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Input configuration payload for CPU_COMPARE operation.
 * Matches CpuInputDto except algorithm is omitted (runs all 6 algorithms).
 */
public final class CpuCompareInputDto implements Serializable {

    private final List<ProcessInputDto> processes;
    private final Integer quantum;
    private final String priorityMode;
    private final Integer mlfqQ0;
    private final Integer mlfqQ1;
    private final Integer mlfqQ2;
    private final Integer mlfqBoost;

    public CpuCompareInputDto(
            List<ProcessInputDto> processes,
            Integer quantum,
            String priorityMode,
            Integer mlfqQ0,
            Integer mlfqQ1,
            Integer mlfqQ2,
            Integer mlfqBoost
    ) {
        this.processes = processes != null ? Collections.unmodifiableList(new ArrayList<>(processes)) : Collections.emptyList();
        this.quantum = quantum != null ? quantum : CpuInputDto.DEFAULT_QUANTUM;
        this.priorityMode = (priorityMode != null && !priorityMode.isBlank()) ? priorityMode : CpuInputDto.DEFAULT_PRIORITY_MODE;
        this.mlfqQ0 = mlfqQ0 != null ? mlfqQ0 : CpuInputDto.DEFAULT_MLFQ_Q0;
        this.mlfqQ1 = mlfqQ1 != null ? mlfqQ1 : CpuInputDto.DEFAULT_MLFQ_Q1;
        this.mlfqQ2 = mlfqQ2 != null ? mlfqQ2 : CpuInputDto.DEFAULT_MLFQ_Q2;
        this.mlfqBoost = mlfqBoost != null ? mlfqBoost : CpuInputDto.DEFAULT_MLFQ_BOOST;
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

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuCompareInputDto that = (CpuCompareInputDto) o;
        return processes.equals(that.processes) && Objects.equals(quantum, that.quantum)
                && Objects.equals(priorityMode, that.priorityMode) && Objects.equals(mlfqQ0, that.mlfqQ0)
                && Objects.equals(mlfqQ1, that.mlfqQ1) && Objects.equals(mlfqQ2, that.mlfqQ2)
                && Objects.equals(mlfqBoost, that.mlfqBoost);
    }

    @Override
    public int hashCode() {
        return Objects.hash(processes, quantum, priorityMode, mlfqQ0, mlfqQ1, mlfqQ2, mlfqBoost);
    }

    @Override
    public String toString() {
        return "CpuCompareInputDto{processes=" + processes.size() + ", quantum=" + quantum + '}';
    }
}
