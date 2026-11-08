package com.algorithmstudio.service.cpu;

import java.io.Serializable;
import java.util.*;

/**
 * Full state checkpoint captured periodically (every 128 frames plus initial frame 0).
 * Serves as the anchor for fast, deterministic state reconstruction without storing
 * deep copies across all frames.
 */
public final class CpuSimulationCheckpoint implements Serializable {

    private final int frameIndex;
    private final int timestamp;
    private final Map<String, CpuSimulationProcessSnapshot> processSnapshots;
    private final String runningProcess;
    private final List<String> readyQueue;
    private final List<List<String>> mlfqQueues;
    private final int cellCount;

    public CpuSimulationCheckpoint(
            int frameIndex,
            int timestamp,
            Map<String, CpuSimulationProcessSnapshot> processSnapshots,
            String runningProcess,
            List<String> readyQueue,
            List<List<String>> mlfqQueues) {
        this.frameIndex = frameIndex;
        this.timestamp = timestamp;
        this.processSnapshots = Collections.unmodifiableMap(new LinkedHashMap<>(processSnapshots));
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

        // Calculate checkpoint cell count:
        // 1. Process state cells
        int cells = this.processSnapshots.size();
        // 2. Active running cell
        if (this.runningProcess != null) {
            cells++;
        }
        // 3. Queue membership cells
        cells += this.readyQueue.size();
        for (List<String> q : this.mlfqQueues) {
            cells += q.size();
        }
        this.cellCount = cells;
    }

    public int getFrameIndex() {
        return frameIndex;
    }

    public int getTimestamp() {
        return timestamp;
    }

    public Map<String, CpuSimulationProcessSnapshot> getProcessSnapshots() {
        return processSnapshots;
    }

    public CpuSimulationProcessSnapshot getProcessSnapshot(String name) {
        return processSnapshots.get(name);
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
}
