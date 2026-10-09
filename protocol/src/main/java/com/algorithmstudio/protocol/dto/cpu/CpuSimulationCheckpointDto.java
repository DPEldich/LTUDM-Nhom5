package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.*;

/**
 * Full state checkpoint captured at frame 0 and periodically every 128 frames (PROTOCOL_V1 §7.2 I).
 */
public final class CpuSimulationCheckpointDto implements Serializable {

    private final int frameIndex;
    private final int timestamp;
    private final Map<String, CpuSimulationProcessSnapshotDto> processSnapshots;
    private final String runningProcess;
    private final List<String> readyQueue;
    private final List<List<String>> mlfqQueues;
    private final int cellCount;

    public CpuSimulationCheckpointDto(
            int frameIndex,
            int timestamp,
            Map<String, CpuSimulationProcessSnapshotDto> processSnapshots,
            String runningProcess,
            List<String> readyQueue,
            List<List<String>> mlfqQueues,
            int cellCount
    ) {
        this.frameIndex = frameIndex;
        this.timestamp = timestamp;
        this.processSnapshots = processSnapshots != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(processSnapshots))
                : Collections.emptyMap();
        this.runningProcess = runningProcess;
        this.readyQueue = readyQueue != null
                ? Collections.unmodifiableList(new ArrayList<>(readyQueue))
                : Collections.emptyList();

        if (mlfqQueues != null && !mlfqQueues.isEmpty()) {
            List<List<String>> qCopy = new ArrayList<>(mlfqQueues.size());
            for (List<String> q : mlfqQueues) {
                qCopy.add(Collections.unmodifiableList(new ArrayList<>(q)));
            }
            this.mlfqQueues = Collections.unmodifiableList(qCopy);
        } else {
            this.mlfqQueues = Collections.emptyList();
        }

        this.cellCount = cellCount;
    }

    public int getFrameIndex() {
        return frameIndex;
    }

    public int getTimestamp() {
        return timestamp;
    }

    public Map<String, CpuSimulationProcessSnapshotDto> getProcessSnapshots() {
        return processSnapshots;
    }

    public String getRunningProcess() {
        return runningProcess;
    }

    public List<String> getReadyQueue() {
        return readyQueue;
    }

    public List<List<String>> getMlfqQueues() {
        return mlfqQueues;
    }

    public int getCellCount() {
        return cellCount;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuSimulationCheckpointDto that = (CpuSimulationCheckpointDto) o;
        return frameIndex == that.frameIndex && timestamp == that.timestamp && cellCount == that.cellCount
                && processSnapshots.equals(that.processSnapshots) && readyQueue.equals(that.readyQueue)
                && mlfqQueues.equals(that.mlfqQueues) && Objects.equals(runningProcess, that.runningProcess);
    }

    @Override
    public int hashCode() {
        return Objects.hash(frameIndex, timestamp, processSnapshots, runningProcess, readyQueue, mlfqQueues, cellCount);
    }

    @Override
    public String toString() {
        return "CpuSimulationCheckpointDto{frame=" + frameIndex + ", t=" + timestamp + ", cells=" + cellCount + '}';
    }
}
