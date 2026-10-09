package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Data payload returned by CPU_TRACE operation.
 * Holds full snapshot, frames, checkpoints, final scheduling response, and bounded counters.
 */
public final class CpuTraceResponseDto implements Serializable {

    private final CpuSimulationSnapshotDto snapshot;
    private final List<CpuSimulationFrameDto> frames;
    private final List<CpuSimulationCheckpointDto> checkpoints;
    private final CpuScheduleResponseDto response;
    private final int totalOperations;
    private final int totalCheckpointCells;
    private final long totalReasonCharacters;

    public CpuTraceResponseDto(
            CpuSimulationSnapshotDto snapshot,
            List<CpuSimulationFrameDto> frames,
            List<CpuSimulationCheckpointDto> checkpoints,
            CpuScheduleResponseDto response,
            int totalOperations,
            int totalCheckpointCells,
            long totalReasonCharacters
    ) {
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot không được null.");
        this.frames = frames != null ? Collections.unmodifiableList(new ArrayList<>(frames)) : Collections.emptyList();
        this.checkpoints = checkpoints != null ? Collections.unmodifiableList(new ArrayList<>(checkpoints)) : Collections.emptyList();
        this.response = Objects.requireNonNull(response, "response không được null.");
        this.totalOperations = totalOperations;
        this.totalCheckpointCells = totalCheckpointCells;
        this.totalReasonCharacters = totalReasonCharacters;
    }

    public CpuSimulationSnapshotDto getSnapshot() {
        return snapshot;
    }

    public List<CpuSimulationFrameDto> getFrames() {
        return frames;
    }

    public List<CpuSimulationCheckpointDto> getCheckpoints() {
        return checkpoints;
    }

    public CpuScheduleResponseDto getResponse() {
        return response;
    }

    public int getTotalOperations() {
        return totalOperations;
    }

    public int getTotalCheckpointCells() {
        return totalCheckpointCells;
    }

    public long getTotalReasonCharacters() {
        return totalReasonCharacters;
    }

    public int getFrameCount() {
        return frames.size();
    }

    public int getCheckpointCount() {
        return checkpoints.size();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuTraceResponseDto that = (CpuTraceResponseDto) o;
        return totalOperations == that.totalOperations && totalCheckpointCells == that.totalCheckpointCells
                && totalReasonCharacters == that.totalReasonCharacters && snapshot.equals(that.snapshot)
                && frames.equals(that.frames) && checkpoints.equals(that.checkpoints)
                && response.equals(that.response);
    }

    @Override
    public int hashCode() {
        return Objects.hash(snapshot, frames, checkpoints, response, totalOperations, totalCheckpointCells, totalReasonCharacters);
    }

    @Override
    public String toString() {
        return "CpuTraceResponseDto{frameCount=" + frames.size() + ", checkpointCount=" + checkpoints.size() + '}';
    }
}
