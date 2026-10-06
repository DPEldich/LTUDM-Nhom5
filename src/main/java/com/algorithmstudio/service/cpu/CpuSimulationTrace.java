package com.algorithmstudio.service.cpu;

import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GanttSegment;
import com.algorithmstudio.model.ProcessMetric;

import java.io.Serializable;
import java.util.*;

/**
 * Complete, immutable result of a step-by-step CPU scheduling simulation.
 * Contains the execution snapshot, ordered sequence of atomic milestone frames,
 * sparse checkpoints, and defensively-copied final scheduling metrics.
 * Full process states and queue states are reconstructed deterministically
 * on demand from periodic checkpoints and sparse deltas.
 */
public final class CpuSimulationTrace implements Serializable {

    private final CpuSimulationSnapshot snapshot;
    private final List<CpuSimulationFrame> frames;
    private final List<CpuSimulationCheckpoint> checkpoints;
    private final CpuResponse response;
    private final int totalOperations;
    private final int totalCheckpointCells;
    private final long totalReasonCharacters;

    public CpuSimulationTrace(
            CpuSimulationSnapshot snapshot,
            List<CpuSimulationFrame> frames,
            List<CpuSimulationCheckpoint> checkpoints,
            CpuResponse response,
            int totalOperations,
            int totalCheckpointCells) {
        this(snapshot, frames, checkpoints, response, totalOperations, totalCheckpointCells, 0L);
    }

    public CpuSimulationTrace(
            CpuSimulationSnapshot snapshot,
            List<CpuSimulationFrame> frames,
            List<CpuSimulationCheckpoint> checkpoints,
            CpuResponse response,
            int totalOperations,
            int totalCheckpointCells,
            long totalReasonCharacters) {
        this.snapshot = Objects.requireNonNull(snapshot, "Snapshot không được null.");
        this.frames = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(frames, "Frames không được null.")));
        this.checkpoints = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(checkpoints, "Checkpoints không được null.")));
        this.response = defensivelyCopyResponse(Objects.requireNonNull(response, "CpuResponse không được null."));
        this.totalOperations = totalOperations;
        this.totalCheckpointCells = totalCheckpointCells;
        this.totalReasonCharacters = totalReasonCharacters;
    }

    public CpuSimulationSnapshot getSnapshot() {
        return snapshot;
    }

    public long getTotalReasonCharacters() {
        return totalReasonCharacters;
    }

    public List<CpuSimulationFrame> getFrames() {
        return frames;
    }

    public int getFrameCount() {
        return frames.size();
    }

    public CpuSimulationFrame getFrame(int index) {
        if (index < 0 || index >= frames.size()) {
            throw new IndexOutOfBoundsException("Frame index ngoài phạm vi [0, " + (frames.size() - 1) + "]: " + index);
        }
        return frames.get(index);
    }

    public List<CpuSimulationCheckpoint> getCheckpoints() {
        return checkpoints;
    }

    public int getCheckpointCount() {
        return checkpoints.size();
    }

    public int getTotalOperations() {
        return totalOperations;
    }

    public int getTotalCheckpointCells() {
        return totalCheckpointCells;
    }

    /**
     * Returns a defensively-copied CpuResponse. Mutating segments or metrics
     * on the returned instance does not affect the internal trace state.
     */
    public CpuResponse getResponse() {
        return defensivelyCopyResponse(this.response);
    }

    /**
     * Reconstructs the full process state map at a specified frame index by locating
     * the nearest prior checkpoint and applying intermediate sparse deltas.
     */
    public Map<String, CpuSimulationProcessSnapshot> getProcessStatesAt(int frameIndex) {
        if (frameIndex < 0 || frameIndex >= frames.size()) {
            throw new IndexOutOfBoundsException("Frame index ngoài phạm vi [0, " + (frames.size() - 1) + "]: " + frameIndex);
        }

        CpuSimulationFrame targetFrame = frames.get(frameIndex);
        int cpIndex = targetFrame.getCheckpointIndex();
        CpuSimulationCheckpoint cp = checkpoints.get(cpIndex);

        // Copy initial state from checkpoint
        Map<String, MutableProcessState> working = new LinkedHashMap<>();
        for (Map.Entry<String, CpuSimulationProcessSnapshot> entry : cp.getProcessSnapshots().entrySet()) {
            working.put(entry.getKey(), new MutableProcessState(entry.getValue()));
        }

        // Apply intermediate deltas from checkpoint frame + 1 up to target frame
        for (int i = cp.getFrameIndex() + 1; i <= frameIndex; i++) {
            CpuSimulationDelta delta = frames.get(i).getDelta();
            for (CpuSimulationDelta.ProcessStateDelta pd : delta.getProcessDeltas()) {
                MutableProcessState st = working.get(pd.name());
                if (st != null) {
                    st.applyDelta(pd);
                }
            }
        }

        // Freeze into immutable snapshots
        Map<String, CpuSimulationProcessSnapshot> result = new LinkedHashMap<>();
        for (Map.Entry<String, MutableProcessState> entry : working.entrySet()) {
            result.put(entry.getKey(), entry.getValue().toSnapshot());
        }
        return Collections.unmodifiableMap(result);
    }

    public CpuSimulationProcessSnapshot getProcessStateAt(int frameIndex, String processName) {
        Map<String, CpuSimulationProcessSnapshot> states = getProcessStatesAt(frameIndex);
        return states.get(processName);
    }

    /**
     * Reconstructs the ready queue at the specified frame index by replaying
     * sparse queue operations from the nearest checkpoint.
     */
    public List<String> getReadyQueueAt(int frameIndex) {
        if (frameIndex < 0 || frameIndex >= frames.size()) {
            throw new IndexOutOfBoundsException("Frame index ngoài phạm vi [0, " + (frames.size() - 1) + "]: " + frameIndex);
        }

        CpuSimulationFrame targetFrame = frames.get(frameIndex);
        int cpIndex = targetFrame.getCheckpointIndex();
        CpuSimulationCheckpoint cp = checkpoints.get(cpIndex);

        Deque<String> queue = new ArrayDeque<>(cp.getReadyQueue());

        for (int i = cp.getFrameIndex() + 1; i <= frameIndex; i++) {
            CpuSimulationDelta delta = frames.get(i).getDelta();
            for (CpuSimulationQueueOperation qo : delta.getQueueOperations()) {
                if (qo.getQueueIndex() < 0) {
                    applyQueueOperation(queue, qo);
                }
            }
        }

        return Collections.unmodifiableList(new ArrayList<>(queue));
    }

    /**
     * Reconstructs the MLFQ queues (Q0, Q1, Q2) at the specified frame index by replaying
     * sparse queue operations from the nearest checkpoint.
     */
    public List<List<String>> getMlfqQueuesAt(int frameIndex) {
        if (frameIndex < 0 || frameIndex >= frames.size()) {
            throw new IndexOutOfBoundsException("Frame index ngoài phạm vi [0, " + (frames.size() - 1) + "]: " + frameIndex);
        }

        CpuSimulationFrame targetFrame = frames.get(frameIndex);
        int cpIndex = targetFrame.getCheckpointIndex();
        CpuSimulationCheckpoint cp = checkpoints.get(cpIndex);

        @SuppressWarnings("unchecked")
        Deque<String>[] queues = new Deque[3];
        for (int q = 0; q < 3; q++) {
            List<String> src = q < cp.getMlfqQueues().size() ? cp.getMlfqQueues().get(q) : Collections.emptyList();
            queues[q] = new ArrayDeque<>(src);
        }

        for (int i = cp.getFrameIndex() + 1; i <= frameIndex; i++) {
            CpuSimulationDelta delta = frames.get(i).getDelta();
            for (CpuSimulationQueueOperation qo : delta.getQueueOperations()) {
                int qIdx = qo.getQueueIndex();
                if (qIdx >= 0 && qIdx < 3) {
                    applyQueueOperation(queues[qIdx], qo);
                }
            }
        }

        List<List<String>> result = new ArrayList<>(3);
        for (int q = 0; q < 3; q++) {
            result.add(Collections.unmodifiableList(new ArrayList<>(queues[q])));
        }
        return Collections.unmodifiableList(result);
    }

    private static void applyQueueOperation(Deque<String> queue, CpuSimulationQueueOperation qo) {
        switch (qo.getType()) {
            case ADD_TAIL -> queue.addLast(qo.getProcessName());
            case ADD_HEAD -> queue.addFirst(qo.getProcessName());
            case POLL_HEAD -> queue.pollFirst();
            case REMOVE -> queue.remove(qo.getProcessName());
            case CLEAR_AND_SET -> {
                queue.clear();
                queue.addAll(qo.getProcessNames());
            }
        }
    }

    private static CpuResponse defensivelyCopyResponse(CpuResponse r) {
        List<GanttSegment> segCopy = new ArrayList<>(r.getSegments().size());
        for (GanttSegment s : r.getSegments()) {
            segCopy.add(new GanttSegment(s.getName(), s.getStart(), s.getEnd()));
        }

        List<ProcessMetric> metCopy = new ArrayList<>(r.getMetrics().size());
        for (ProcessMetric m : r.getMetrics()) {
            metCopy.add(new ProcessMetric(
                    m.getProcessName(),
                    m.getArrival(),
                    m.getBurst(),
                    m.getPriority(),
                    m.getCompletion(),
                    m.getWaiting(),
                    m.getFirstStart(),
                    m.getTurnaround(),
                    m.getResponse()
            ));
        }

        return new CpuResponse(
                r.getAlgorithm(),
                r.getQuantum(),
                segCopy,
                metCopy,
                r.getAvgWait(),
                r.getAvgCompletion(),
                r.getThroughput(),
                r.getMakespan(),
                r.getAvgTurnaround(),
                r.getAvgResponse()
        );
    }

    private static final class MutableProcessState {
        String name;
        int arrival;
        int burst;
        int priority;
        int remainingBurst;
        CpuSimulationProcessStatus status;
        int currentQueue;
        int remainingQuantum;
        int firstStart;
        int completionTime;

        MutableProcessState(CpuSimulationProcessSnapshot s) {
            this.name = s.name();
            this.arrival = s.arrival();
            this.burst = s.burst();
            this.priority = s.priority();
            this.remainingBurst = s.remainingBurst();
            this.status = s.status();
            this.currentQueue = s.currentQueue();
            this.remainingQuantum = s.remainingQuantum();
            this.firstStart = s.firstStart();
            this.completionTime = s.completionTime();
        }

        void applyDelta(CpuSimulationDelta.ProcessStateDelta d) {
            this.remainingBurst = d.remainingBurst();
            this.status = d.status();
            this.currentQueue = d.currentQueue();
            this.remainingQuantum = d.remainingQuantum();
            this.firstStart = d.firstStart();
            this.completionTime = d.completionTime();
        }

        CpuSimulationProcessSnapshot toSnapshot() {
            return new CpuSimulationProcessSnapshot(
                    name,
                    arrival,
                    burst,
                    priority,
                    remainingBurst,
                    status,
                    currentQueue,
                    remainingQuantum,
                    firstStart,
                    completionTime
            );
        }
    }
}
