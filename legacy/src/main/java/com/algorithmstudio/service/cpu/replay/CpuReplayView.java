package com.algorithmstudio.service.cpu.replay;

import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GanttSegment;
import com.algorithmstudio.model.ProcessMetric;
import com.algorithmstudio.service.cpu.CpuSimulationEvent;

import java.io.Serializable;
import java.util.*;

/**
 * Complete, immutable view of the CPU replay session at a specific instant.
 *
 * <p>Invariants:
 * <ul>
 *   <li>All collections (events, queues, process lists, maps) are unmodifiable.</li>
 *   <li>Querying getters never consumes the clock or alters session state.</li>
 *   <li>Final execution statistics and response metrics are accessible strictly when state is FINISHED.</li>
 *   <li>Defensively copies CpuResponse on construction and on every external getter so external DTO mutations
 *       never affect the captured view or future views.</li>
 * </ul>
 */
public final class CpuReplayView implements Serializable {

    private final int currentFrameIndex;
    private final int lastFrameIndex;
    private final int frameCount;
    private final CpuReplayState state;
    private final double playheadFraction;
    private final double simulatedTime;
    private final int currentMilestoneTimestamp;
    private final int nextMilestoneTimestamp;
    private final double speed;
    private final String runningProcess;
    private final boolean isIdle;
    private final List<CpuSimulationEvent> currentEvents;
    private final List<String> readyQueue;
    private final List<List<String>> mlfqQueues;
    private final Map<String, CpuProcessInterpolationRecord> processStates;
    private final List<CpuProcessInterpolationRecord> orderedProcessStates;
    private final boolean canPlay;
    private final boolean canPause;
    private final boolean canStepNext;
    private final boolean canStepPrevious;
    private final boolean canReset;

    // Defensively-copied final response and immutable scalar statistics
    private final CpuResponse finalResponse;
    private final double avgWait;
    private final double avgCompletion;
    private final double avgTurnaround;
    private final double avgResponse;
    private final double throughput;
    private final int makespan;

    public CpuReplayView(
            int currentFrameIndex,
            int lastFrameIndex,
            int frameCount,
            CpuReplayState state,
            double playheadFraction,
            double simulatedTime,
            int currentMilestoneTimestamp,
            int nextMilestoneTimestamp,
            double speed,
            String runningProcess,
            List<CpuSimulationEvent> currentEvents,
            List<String> readyQueue,
            List<List<String>> mlfqQueues,
            Map<String, CpuProcessInterpolationRecord> processStates,
            List<CpuProcessInterpolationRecord> orderedProcessStates,
            boolean canPlay,
            boolean canPause,
            boolean canStepNext,
            boolean canStepPrevious,
            boolean canReset,
            CpuResponse finalResponse) {
        this.currentFrameIndex = currentFrameIndex;
        this.lastFrameIndex = lastFrameIndex;
        this.frameCount = frameCount;
        this.state = Objects.requireNonNull(state, "CpuReplayState không được null.");
        this.playheadFraction = playheadFraction;
        this.simulatedTime = simulatedTime;
        this.currentMilestoneTimestamp = currentMilestoneTimestamp;
        this.nextMilestoneTimestamp = nextMilestoneTimestamp;
        this.speed = speed;
        this.runningProcess = runningProcess;
        this.isIdle = (runningProcess == null);
        this.currentEvents = currentEvents != null
                ? Collections.unmodifiableList(new ArrayList<>(currentEvents))
                : Collections.emptyList();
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

        this.processStates = processStates != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(processStates))
                : Collections.emptyMap();
        this.orderedProcessStates = orderedProcessStates != null
                ? Collections.unmodifiableList(new ArrayList<>(orderedProcessStates))
                : Collections.emptyList();

        this.canPlay = canPlay;
        this.canPause = canPause;
        this.canStepNext = canStepNext;
        this.canStepPrevious = canStepPrevious;
        this.canReset = canReset;

        if (finalResponse != null) {
            this.finalResponse = defensivelyCopyResponse(finalResponse);
            this.avgWait = finalResponse.getAvgWait();
            this.avgCompletion = finalResponse.getAvgCompletion();
            this.avgTurnaround = finalResponse.getAvgTurnaround();
            this.avgResponse = finalResponse.getAvgResponse();
            this.throughput = finalResponse.getThroughput();
            this.makespan = finalResponse.getMakespan();
        } else {
            this.finalResponse = null;
            this.avgWait = 0.0;
            this.avgCompletion = 0.0;
            this.avgTurnaround = 0.0;
            this.avgResponse = 0.0;
            this.throughput = 0.0;
            this.makespan = 0;
        }
    }

    public int getCurrentFrameIndex() {
        return currentFrameIndex;
    }

    public int getLastFrameIndex() {
        return lastFrameIndex;
    }

    public int getFrameCount() {
        return frameCount;
    }

    public CpuReplayState getState() {
        return state;
    }

    public double getPlayheadFraction() {
        return playheadFraction;
    }

    public boolean isPartialInterval() {
        return currentFrameIndex < lastFrameIndex && playheadFraction > 0.0 && playheadFraction < 1.0;
    }

    public double getSimulatedTime() {
        return simulatedTime;
    }

    public int getCurrentMilestoneTimestamp() {
        return currentMilestoneTimestamp;
    }

    public int getNextMilestoneTimestamp() {
        return nextMilestoneTimestamp;
    }

    public double getSpeed() {
        return speed;
    }

    public String getRunningProcess() {
        return runningProcess;
    }

    public boolean isRunning() {
        return runningProcess != null;
    }

    public boolean isIdle() {
        return isIdle;
    }

    public List<CpuSimulationEvent> getCurrentEvents() {
        return currentEvents;
    }

    public List<String> getReadyQueue() {
        return readyQueue;
    }

    public List<List<String>> getMlfqQueues() {
        return mlfqQueues;
    }

    public Map<String, CpuProcessInterpolationRecord> getProcessStates() {
        return processStates;
    }

    public List<CpuProcessInterpolationRecord> getOrderedProcessStates() {
        return orderedProcessStates;
    }

    public CpuProcessInterpolationRecord getProcess(String name) {
        return processStates.get(name);
    }

    public boolean canPlay() {
        return canPlay;
    }

    public boolean canPause() {
        return canPause;
    }

    public boolean canStepNext() {
        return canStepNext;
    }

    public boolean canStepPrevious() {
        return canStepPrevious;
    }

    public boolean canReset() {
        return canReset;
    }

    // =========================================================================
    // Final statistics access (strictly available when FINISHED)
    // =========================================================================

    public boolean isFinalStatisticsAvailable() {
        return state == CpuReplayState.FINISHED && finalResponse != null;
    }

    public Optional<CpuResponse> getFinalResponse() {
        if (!isFinalStatisticsAvailable()) {
            return Optional.empty();
        }
        return Optional.of(defensivelyCopyResponse(finalResponse));
    }

    public CpuResponse getFinalResponseOrThrow() {
        return getFinalResponse().orElseThrow(() ->
                new IllegalStateException("Thống kê cuối chỉ có thể truy cập khi phiên phát ở trạng thái FINISHED."));
    }

    public OptionalDouble getAvgWait() {
        if (!isFinalStatisticsAvailable()) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(avgWait);
    }

    public OptionalDouble getAvgCompletion() {
        if (!isFinalStatisticsAvailable()) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(avgCompletion);
    }

    public OptionalDouble getAvgTurnaround() {
        if (!isFinalStatisticsAvailable()) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(avgTurnaround);
    }

    public OptionalDouble getAvgResponse() {
        if (!isFinalStatisticsAvailable()) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(avgResponse);
    }

    public OptionalDouble getThroughput() {
        if (!isFinalStatisticsAvailable()) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(throughput);
    }

    public OptionalInt getMakespan() {
        if (!isFinalStatisticsAvailable()) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(makespan);
    }

    public double getAvgWaitOrThrow() {
        return getAvgWait().orElseThrow(() ->
                new IllegalStateException("Thời gian chờ trung bình (Avg Wait) chỉ có thể truy cập khi FINISHED."));
    }

    public double getAvgCompletionOrThrow() {
        return getAvgCompletion().orElseThrow(() ->
                new IllegalStateException("Thời gian hoàn tất trung bình (Avg Completion) chỉ có thể truy cập khi FINISHED."));
    }

    public double getAvgTurnaroundOrThrow() {
        return getAvgTurnaround().orElseThrow(() ->
                new IllegalStateException("Thời gian lưu lại trung bình (Avg TAT) chỉ có thể truy cập khi FINISHED."));
    }

    public double getAvgResponseOrThrow() {
        return getAvgResponse().orElseThrow(() ->
                new IllegalStateException("Thời gian phản hồi trung bình (Avg RT) chỉ có thể truy cập khi FINISHED."));
    }

    public double getThroughputOrThrow() {
        return getThroughput().orElseThrow(() ->
                new IllegalStateException("Thông lượng (Throughput) chỉ có thể truy cập khi FINISHED."));
    }

    public int getMakespanOrThrow() {
        return getMakespan().orElseThrow(() ->
                new IllegalStateException("Makespan chỉ có thể truy cập khi FINISHED."));
    }

    private static CpuResponse defensivelyCopyResponse(CpuResponse r) {
        if (r == null) {
            return null;
        }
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
}
