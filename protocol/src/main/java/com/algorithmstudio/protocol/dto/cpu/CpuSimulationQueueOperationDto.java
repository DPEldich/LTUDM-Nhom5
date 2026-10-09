package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Sparse queue mutation operation between frames (PROTOCOL_V1 §7.2 H).
 */
public final class CpuSimulationQueueOperationDto implements Serializable {

    private final int queueIndex;
    private final String type;
    private final String processName;
    private final List<String> processNames;

    public CpuSimulationQueueOperationDto(
            int queueIndex,
            String type,
            String processName,
            List<String> processNames
    ) {
        this.queueIndex = queueIndex;
        this.type = Objects.requireNonNull(type, "type không được null.");
        this.processName = processName;
        this.processNames = processNames != null
                ? Collections.unmodifiableList(new ArrayList<>(processNames))
                : Collections.emptyList();
    }

    public static CpuSimulationQueueOperationDto single(int queueIndex, String type, String processName) {
        return new CpuSimulationQueueOperationDto(queueIndex, type, processName, null);
    }

    public static CpuSimulationQueueOperationDto clearAndSet(int queueIndex, List<String> processNames) {
        return new CpuSimulationQueueOperationDto(queueIndex, "CLEAR_AND_SET", null, processNames);
    }

    public int getQueueIndex() {
        return queueIndex;
    }

    public String getType() {
        return type;
    }

    public String getProcessName() {
        return processName;
    }

    public List<String> getProcessNames() {
        return processNames;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuSimulationQueueOperationDto that = (CpuSimulationQueueOperationDto) o;
        return queueIndex == that.queueIndex && type.equals(that.type)
                && Objects.equals(processName, that.processName) && processNames.equals(that.processNames);
    }

    @Override
    public int hashCode() {
        return Objects.hash(queueIndex, type, processName, processNames);
    }

    @Override
    public String toString() {
        return "CpuSimulationQueueOperationDto{queue=" + queueIndex + ", type='" + type + "', proc='" + processName + "'}";
    }
}
