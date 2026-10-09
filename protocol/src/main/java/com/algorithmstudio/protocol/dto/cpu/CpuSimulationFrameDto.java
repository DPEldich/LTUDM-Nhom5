package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * State snapshot at an event milestone frame in CPU simulation (PROTOCOL_V1 §7.2 D).
 */
public final class CpuSimulationFrameDto implements Serializable {

    private final int index;
    private final int timestamp;
    private final List<CpuSimulationEventDto> events;
    private final String runningProcess;
    private final CpuSimulationDeltaDto delta;
    private final int checkpointIndex;

    public CpuSimulationFrameDto(
            int index,
            int timestamp,
            List<CpuSimulationEventDto> events,
            String runningProcess,
            CpuSimulationDeltaDto delta,
            int checkpointIndex
    ) {
        this.index = index;
        this.timestamp = timestamp;
        this.events = events != null
                ? Collections.unmodifiableList(new ArrayList<>(events))
                : Collections.emptyList();
        this.runningProcess = runningProcess;
        this.delta = Objects.requireNonNull(delta, "delta không được null.");
        this.checkpointIndex = checkpointIndex;
    }

    public int getIndex() {
        return index;
    }

    public int getTimestamp() {
        return timestamp;
    }

    public List<CpuSimulationEventDto> getEvents() {
        return events;
    }

    public String getRunningProcess() {
        return runningProcess;
    }

    public CpuSimulationDeltaDto getDelta() {
        return delta;
    }

    public int getCheckpointIndex() {
        return checkpointIndex;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuSimulationFrameDto that = (CpuSimulationFrameDto) o;
        return index == that.index && timestamp == that.timestamp && checkpointIndex == that.checkpointIndex
                && events.equals(that.events) && Objects.equals(runningProcess, that.runningProcess)
                && delta.equals(that.delta);
    }

    @Override
    public int hashCode() {
        return Objects.hash(index, timestamp, events, runningProcess, delta, checkpointIndex);
    }

    @Override
    public String toString() {
        return "CpuSimulationFrameDto{idx=" + index + ", t=" + timestamp + ", proc='" + runningProcess + "'}";
    }
}
