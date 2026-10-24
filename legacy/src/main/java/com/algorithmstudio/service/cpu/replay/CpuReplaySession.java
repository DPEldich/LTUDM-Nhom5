package com.algorithmstudio.service.cpu.replay;

import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.service.cpu.CpuSimulationFrame;
import com.algorithmstudio.service.cpu.CpuSimulationProcessSnapshot;
import com.algorithmstudio.service.cpu.CpuSimulationSnapshot;
import com.algorithmstudio.service.cpu.CpuSimulationTrace;

import java.util.*;
import java.util.function.LongSupplier;

/**
 * Pure Java, UI-independent replay session controller for step-by-step CPU algorithm visualization.
 *
 * <p>Key specifications:
 * <ul>
 *   <li>Accepts immutable trace and an injectable monotonic nanosecond clock (LongSupplier).</li>
 *   <li>Initial state: READY, frame 0, speed 1.0x, no autoplay.</li>
 *   <li>Each positive timestamp interval takes 1.0s wall time at 1.0x regardless of simulation duration.</li>
 *   <li>Adjacent same-timestamp frames advance atomically during playback without division by zero,
 *       while remaining individually accessible via Next/Previous stepping.</li>
 *   <li>Supports strictly 0.5x, 1.0x, 2.0x playback speeds.</li>
 *   <li>Normalized fractional progress (double) is strictly conserved across speed changes without rounding drift.</li>
 *   <li>All control paths ignore stale/backwards clock values, preserving high-water mark anchor while allowing
 *       genuine monotonic paused time to be excluded upon resume.</li>
 *   <li>Step Next/Previous always pause; partial intervals snap to boundary, exact frames move +/- 1.</li>
 *   <li>Frame 0 with fraction 0.0 has canReset == false (even when PAUSED).</li>
 *   <li>Caches reconstructed base checkpoint/delta states for current frame to avoid replaying frames on repeated interpolation ticks.</li>
 * </ul>
 */
public final class CpuReplaySession implements AutoCloseable {

    private final CpuSimulationTrace trace;
    private final LongSupplier nanoClock;
    private final int lastFrameIndex;

    private CpuReplayState state = CpuReplayState.READY;
    private int currentFrameIndex = 0;
    private double playheadFraction = 0.0;
    private double speed = 1.0;
    private boolean hasClockAnchor = false;
    private long lastTickNano = 0L;
    private boolean closed = false;

    // Cache for current milestone frame base state
    private int cachedBaseFrameIndex = -1;
    private Map<String, CpuSimulationProcessSnapshot> cachedProcessSnapshots = Collections.emptyMap();
    private List<String> cachedReadyQueue = Collections.emptyList();
    private List<List<String>> cachedMlfqQueues = Collections.emptyList();

    public CpuReplaySession(CpuSimulationTrace trace) {
        this(trace, System::nanoTime);
    }

    public CpuReplaySession(CpuSimulationTrace trace, LongSupplier nanoClock) {
        this.trace = Objects.requireNonNull(trace, "CpuSimulationTrace không được null.");
        this.nanoClock = Objects.requireNonNull(nanoClock, "Clock LongSupplier không được null.");
        if (trace.getFrameCount() <= 0) {
            throw new IllegalArgumentException("Trace phải chứa ít nhất 1 frame.");
        }
        this.lastFrameIndex = trace.getFrameCount() - 1;
    }

    // =========================================================================
    // Replay Controls
    // =========================================================================

    /**
     * Starts or resumes playback. Transitions state to PLAYING.
     * Does not loop when already FINISHED (reset required).
     */
    public void play() {
        checkNotClosed();
        if (state == CpuReplayState.PLAYING) {
            return;
        }
        if (state == CpuReplayState.FINISHED) {
            return; // No auto-loop from FINISHED
        }

        // Advance atomically past any adjacent same-timestamp frames at current milestone
        advanceZeroDurationFrames();

        if (currentFrameIndex >= lastFrameIndex) {
            state = CpuReplayState.FINISHED;
            playheadFraction = 1.0;
            return;
        }

        state = CpuReplayState.PLAYING;
        long now = nanoClock.getAsLong();
        if (!hasClockAnchor) {
            lastTickNano = now;
            hasClockAnchor = true;
        } else {
            // High-water anchor: never re-anchor into an already consumed past
            lastTickNano = Math.max(lastTickNano, now);
        }
    }

    /**
     * Pauses playback. Settles clock elapsed to current instant and transitions to PAUSED.
     */
    public void pause() {
        checkNotClosed();
        if (state == CpuReplayState.PLAYING) {
            long now = nanoClock.getAsLong();
            if (hasClockAnchor && now > lastTickNano) {
                advanceElapsedWallNanos(now - lastTickNano);
                lastTickNano = now;
            }
            if (state == CpuReplayState.PLAYING) {
                state = CpuReplayState.PAUSED;
            }
        }
    }

    /**
     * Steps forward one milestone. Always pauses.
     * If currently PLAYING, first settles elapsed clock up to now, then steps.
     * If at a partial interval (0 < fraction < 1), snaps to right boundary (frame index + 1).
     * If at an exact frame (fraction == 0.0), steps to frame index + 1.
     */
    public void stepNext() {
        checkNotClosed();
        if (state == CpuReplayState.FINISHED) {
            return;
        }

        if (state == CpuReplayState.PLAYING) {
            pause();
        } else if (state == CpuReplayState.READY) {
            state = CpuReplayState.PAUSED;
        }

        if (currentFrameIndex >= lastFrameIndex) {
            state = CpuReplayState.FINISHED;
            playheadFraction = 1.0;
            return;
        }

        currentFrameIndex++;
        playheadFraction = 0.0;

        if (currentFrameIndex >= lastFrameIndex) {
            state = CpuReplayState.FINISHED;
            playheadFraction = 1.0;
        }
    }

    /**
     * Steps backward one milestone. Always pauses.
     * If currently PLAYING, first settles elapsed clock up to now, then steps.
     * If at a partial interval (0 < fraction < 1), snaps to left boundary (same frame index, fraction 0.0).
     * If at an exact frame (fraction == 0.0), steps to frame index - 1.
     */
    public void stepPrevious() {
        checkNotClosed();
        if (state == CpuReplayState.PLAYING) {
            pause();
        } else if (state == CpuReplayState.READY) {
            // Frame 0 in READY: disabled / no-op per roadmap
            return;
        }

        if (isPartialInterval()) {
            // Partial interval: return to left boundary
            playheadFraction = 0.0;
            state = CpuReplayState.PAUSED;
        } else {
            // Exact frame or at FINISHED: move to previous frame
            if (currentFrameIndex > 0) {
                currentFrameIndex--;
                playheadFraction = 0.0;
                state = CpuReplayState.PAUSED;
            }
        }
    }

    /**
     * Resets the replay session to frame 0, fraction 0.0, and state READY.
     * Preserves speed multiplier and trace identity. Does not re-run engine.
     */
    public void reset() {
        checkNotClosed();
        state = CpuReplayState.READY;
        currentFrameIndex = 0;
        playheadFraction = 0.0;
        hasClockAnchor = false;
        lastTickNano = 0L;
    }

    /**
     * Sets playback speed multiplier. Strictly accepts 0.5, 1.0, 2.0.
     * When PLAYING, settles elapsed clock at old speed before applying new speed.
     * When PAUSED, normalized playhead fraction is completely preserved without rounding drift.
     */
    public void setSpeed(double newSpeed) {
        checkNotClosed();
        validateSpeed(newSpeed);
        if (Double.compare(this.speed, newSpeed) == 0) {
            return;
        }

        if (state == CpuReplayState.PLAYING) {
            long now = nanoClock.getAsLong();
            if (hasClockAnchor && now > lastTickNano) {
                advanceElapsedWallNanos(now - lastTickNano);
                lastTickNano = now;
            }
        }

        this.speed = newSpeed;
    }

    public double getSpeed() {
        return speed;
    }

    // =========================================================================
    // Clock and Time Advancement (Explicit tick)
    // =========================================================================

    /**
     * Advances simulation clock using current nano time from configured clock.
     */
    public void tick() {
        checkNotClosed();
        tick(nanoClock.getAsLong());
    }

    /**
     * Advances simulation clock to a specified nanosecond timestamp.
     * Ignores backwards or non-monotonic timestamps without jumping playhead.
     */
    public void tick(long nowNanos) {
        checkNotClosed();
        if (state != CpuReplayState.PLAYING) {
            return;
        }
        if (!hasClockAnchor) {
            lastTickNano = nowNanos;
            hasClockAnchor = true;
            return;
        }
        if (nowNanos <= lastTickNano) {
            return; // Ignore backwards / stale clock tick without jumping playhead
        }

        long elapsedWallNanos = nowNanos - lastTickNano;
        lastTickNano = nowNanos;

        advanceElapsedWallNanos(elapsedWallNanos);
    }

    private void advanceElapsedWallNanos(long wallNanos) {
        if (wallNanos <= 0 || state != CpuReplayState.PLAYING) {
            return;
        }

        advanceZeroDurationFrames();
        if (currentFrameIndex >= lastFrameIndex) {
            state = CpuReplayState.FINISHED;
            playheadFraction = 1.0;
            return;
        }

        double addedFraction = (double) wallNanos * speed / 1_000_000_000.0;
        double currentTotalFraction = playheadFraction + addedFraction;

        while (currentTotalFraction >= 1.0 && state == CpuReplayState.PLAYING) {
            currentTotalFraction -= 1.0;
            currentFrameIndex++;
            playheadFraction = 0.0;

            advanceZeroDurationFrames();
            if (currentFrameIndex >= lastFrameIndex) {
                state = CpuReplayState.FINISHED;
                playheadFraction = 1.0;
                return;
            }
        }

        playheadFraction = currentTotalFraction;
    }

    /**
     * Advances atomically past any adjacent frames that share the same simulation timestamp.
     * Guaranteed no division by zero during playback.
     */
    private void advanceZeroDurationFrames() {
        while (currentFrameIndex < lastFrameIndex) {
            int tCurrent = trace.getFrame(currentFrameIndex).getTimestamp();
            int tNext = trace.getFrame(currentFrameIndex + 1).getTimestamp();
            if (tNext == tCurrent) {
                currentFrameIndex++;
                playheadFraction = 0.0;
            } else {
                break;
            }
        }
    }

    // =========================================================================
    // Query Getters (Never consume clock)
    // =========================================================================

    public CpuReplayState getState() {
        return state;
    }

    public int getCurrentFrameIndex() {
        return currentFrameIndex;
    }

    public int getLastFrameIndex() {
        return lastFrameIndex;
    }

    public int getFrameCount() {
        return trace.getFrameCount();
    }

    public double getPlayheadFraction() {
        return playheadFraction;
    }

    public boolean isPartialInterval() {
        return currentFrameIndex < lastFrameIndex && playheadFraction > 0.0 && playheadFraction < 1.0;
    }

    public CpuSimulationTrace getTrace() {
        return trace;
    }

    public double getSimulatedTime() {
        if (currentFrameIndex >= lastFrameIndex) {
            return trace.getFrame(lastFrameIndex).getTimestamp();
        }
        int tCurrent = trace.getFrame(currentFrameIndex).getTimestamp();
        int tNext = trace.getFrame(currentFrameIndex + 1).getTimestamp();
        int deltaT = tNext - tCurrent;
        if (deltaT == 0) {
            return tCurrent;
        }
        return tCurrent + playheadFraction * (double) deltaT;
    }

    /**
     * Builds and returns a complete, immutable snapshot view of the current replay state.
     * Does NOT consume the clock or modify internal session state.
     */
    public CpuReplayView getView() {
        ensureBaseCache(currentFrameIndex);

        CpuSimulationFrame currentFrame = trace.getFrame(currentFrameIndex);
        int tCurrent = currentFrame.getTimestamp();
        int tNext = (currentFrameIndex < lastFrameIndex)
                ? trace.getFrame(currentFrameIndex + 1).getTimestamp()
                : tCurrent;

        int deltaT = tNext - tCurrent;
        double simTime = (deltaT == 0 || currentFrameIndex >= lastFrameIndex)
                ? tCurrent
                : tCurrent + playheadFraction * (double) deltaT;

        double simElapsedInInterval = (deltaT == 0 || currentFrameIndex >= lastFrameIndex)
                ? 0.0
                : playheadFraction * (double) deltaT;

        String runningProcess = currentFrame.getRunningProcess();

        // Build interpolated process states
        List<CpuSimulationSnapshot.SnapshotProcess> inputProcesses = trace.getSnapshot().getSnapshotProcesses();
        Map<String, CpuProcessInterpolationRecord> statesMap = new LinkedHashMap<>(inputProcesses.size());
        List<CpuProcessInterpolationRecord> orderedList = new ArrayList<>(inputProcesses.size());

        for (CpuSimulationSnapshot.SnapshotProcess p : inputProcesses) {
            CpuSimulationProcessSnapshot baseSnapshot = cachedProcessSnapshots.get(p.name());
            if (baseSnapshot == null) {
                continue;
            }

            boolean isCurrentRunning = (runningProcess != null && runningProcess.equals(p.name()));
            double remBurst;
            double execBurst;
            double remQuantum;

            if (isCurrentRunning) {
                // Interpolate preview ONLY for running process decremented by actual simulated elapsed
                remBurst = Math.max(0.0, baseSnapshot.remainingBurst() - simElapsedInInterval);
                execBurst = (double) baseSnapshot.burst() - remBurst;
                remQuantum = baseSnapshot.remainingQuantum() > 0
                        ? Math.max(0.0, baseSnapshot.remainingQuantum() - simElapsedInInterval)
                        : 0.0;
            } else {
                // Other process states unchanged
                remBurst = (double) baseSnapshot.remainingBurst();
                execBurst = (double) (baseSnapshot.burst() - baseSnapshot.remainingBurst());
                remQuantum = (double) baseSnapshot.remainingQuantum();
            }

            CpuProcessInterpolationRecord record = new CpuProcessInterpolationRecord(
                    baseSnapshot.name(),
                    baseSnapshot.arrival(),
                    baseSnapshot.burst(),
                    baseSnapshot.priority(),
                    remBurst,
                    execBurst,
                    baseSnapshot.status(),
                    baseSnapshot.currentQueue(),
                    remQuantum,
                    baseSnapshot.firstStart(),
                    baseSnapshot.completionTime()
            );

            statesMap.put(p.name(), record);
            orderedList.add(record);
        }

        // Capabilities matching roadmap:
        // canReset is false at exact frame 0 (currentFrameIndex == 0 && playheadFraction == 0.0) even when PAUSED
        boolean canPlay = (state == CpuReplayState.READY || state == CpuReplayState.PAUSED);
        boolean canPause = (state == CpuReplayState.PLAYING);
        boolean canStepNext = (state != CpuReplayState.FINISHED && currentFrameIndex < lastFrameIndex);
        boolean canStepPrevious = (currentFrameIndex > 0 || playheadFraction > 0.0);
        boolean canReset = (currentFrameIndex > 0 || playheadFraction > 0.0);

        CpuResponse finalResp = (state == CpuReplayState.FINISHED) ? trace.getResponse() : null;

        return new CpuReplayView(
                currentFrameIndex,
                lastFrameIndex,
                trace.getFrameCount(),
                state,
                playheadFraction,
                simTime,
                tCurrent,
                tNext,
                speed,
                runningProcess,
                currentFrame.getEvents(),
                cachedReadyQueue,
                cachedMlfqQueues,
                statesMap,
                orderedList,
                canPlay,
                canPause,
                canStepNext,
                canStepPrevious,
                canReset,
                finalResp
        );
    }

    // =========================================================================
    // Cache management
    // =========================================================================

    private void ensureBaseCache(int frameIndex) {
        if (cachedBaseFrameIndex == frameIndex) {
            return;
        }
        cachedProcessSnapshots = trace.getProcessStatesAt(frameIndex);
        cachedReadyQueue = trace.getReadyQueueAt(frameIndex);
        cachedMlfqQueues = trace.getMlfqQueuesAt(frameIndex);
        cachedBaseFrameIndex = frameIndex;
    }

    // =========================================================================
    // Lifecycle & Utilities
    // =========================================================================

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        if (state == CpuReplayState.PLAYING) {
            state = CpuReplayState.PAUSED;
        }
    }

    public void dispose() {
        close();
    }

    public boolean isClosed() {
        return closed;
    }

    private void checkNotClosed() {
        if (closed) {
            throw new IllegalStateException("Phiên phát lại đã bị đóng (closed).");
        }
    }

    public static long intervalDurationNanos(double speed) {
        validateSpeed(speed);
        if (Double.compare(speed, 0.5) == 0) return 2_000_000_000L;
        if (Double.compare(speed, 1.0) == 0) return 1_000_000_000L;
        if (Double.compare(speed, 2.0) == 0) return 500_000_000L;
        throw new IllegalArgumentException("Tốc độ phát không hợp lệ: " + speed);
    }

    public static void validateSpeed(double speed) {
        if (Double.isNaN(speed) || Double.isInfinite(speed)) {
            throw new IllegalArgumentException("Tốc độ phát không thể là NaN hoặc Infinity: " + speed);
        }
        if (Double.compare(speed, 0.5) != 0 && Double.compare(speed, 1.0) != 0 && Double.compare(speed, 2.0) != 0) {
            throw new IllegalArgumentException("Tốc độ phát không hợp lệ: " + speed + ". Chỉ hỗ trợ 0.5, 1.0, 2.0.");
        }
    }
}
