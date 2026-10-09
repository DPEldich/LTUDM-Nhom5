package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * State delta between consecutive frames in CPU simulation (PROTOCOL_V1 §7.2 G).
 */
public final class CpuSimulationDeltaDto implements Serializable {

    private final List<ProcessStateDeltaDto> processDeltas;
    private final List<CpuSimulationQueueOperationDto> queueOperations;
    private final String runningProcess;

    public CpuSimulationDeltaDto(
            List<ProcessStateDeltaDto> processDeltas,
            List<CpuSimulationQueueOperationDto> queueOperations,
            String runningProcess
    ) {
        this.processDeltas = processDeltas != null
                ? Collections.unmodifiableList(new ArrayList<>(processDeltas))
                : Collections.emptyList();
        this.queueOperations = queueOperations != null
                ? Collections.unmodifiableList(new ArrayList<>(queueOperations))
                : Collections.emptyList();
        this.runningProcess = runningProcess;
    }

    public List<ProcessStateDeltaDto> getProcessDeltas() {
        return processDeltas;
    }

    public List<CpuSimulationQueueOperationDto> getQueueOperations() {
        return queueOperations;
    }

    public String getRunningProcess() {
        return runningProcess;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuSimulationDeltaDto that = (CpuSimulationDeltaDto) o;
        return processDeltas.equals(that.processDeltas) && queueOperations.equals(that.queueOperations)
                && Objects.equals(runningProcess, that.runningProcess);
    }

    @Override
    public int hashCode() {
        return Objects.hash(processDeltas, queueOperations, runningProcess);
    }

    @Override
    public String toString() {
        return "CpuSimulationDeltaDto{procDeltas=" + processDeltas.size() + ", qOps=" + queueOperations.size() + ", running='" + runningProcess + "'}";
    }
}
