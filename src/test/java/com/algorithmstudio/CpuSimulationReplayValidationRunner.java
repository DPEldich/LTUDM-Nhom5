package com.algorithmstudio;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.service.cpu.replay.*;

import java.util.*;
import java.util.function.LongSupplier;

/**
 * Focused verification runner for ANIM-CPU-02:
 * - Deterministic pure replay controller (CpuReplaySession, CpuReplayState, CpuReplayView, CpuProcessInterpolationRecord)
 * - Genuine fake-clock values, zero Thread.sleep tests
 * - All six scheduling algorithms replay to completion
 * - Initial t0/t0 milestone advance (atomic playing, individually reachable by Next/Previous)
 * - 100ms partial, 500ms pause, 10s paused resume (elapsed paused time strictly excluded)
 * - Speed changes strictly 0.5x, 1.0x, 2.0x; invalid speeds (0, -1, 1.5, NaN, Inf) rejected; playing old-speed settled before change
 * - Delayed callback backlog over several seconds visits each crossed milestone in order once
 * - Exact vs partial Previous/Next boundary snapping
 * - Reset pauses, returns to frame 0, preserves speed and trace identity
 * - Final frame disables Next, does not autoplay loop on resume
 * - Long idle (1 billion units) compresses to 1 wall second
 * - Huge burst timeline calculations overflow-safe via double/long
 * - 300+ frame checkpoint reverse/replay queue equivalence
 * - MLFQ boost collision & higher-queue preemption quantum carry
 * - Round Robin quantum interpolation & CPU time conservation (executed + remaining == burst)
 * - Immutability, hidden completion metrics until COMPLETED, final statistics accessible only when FINISHED, idempotent close
 */
public final class CpuSimulationReplayValidationRunner {

    private static int checks = 0;
    private static final double EPS = 1e-6;

    public static void main(String[] args) throws Exception {
        System.out.println("=== STARTING ANIM-CPU-02 REPLAY CONTROLLER VALIDATION ===");

        CpuSchedulingEngine engine = new CpuSchedulingEngine();

        test1AllSixTracesReplayToCompletion(engine);
        test2InitialSameTAdvanceAndReachable(engine);
        test3PartialInterval100msPause500msResume10s(engine);
        test4SpeedChangesPlayingAndPaused(engine);
        test5DelayedCallbackBacklog(engine);
        test6ExactVsPartialPrevNext(engine);
        test7ResetPreservesTraceIdentityAndSpeed(engine);
        test8FinalFrameDisableNextAndNoAutoloop(engine);
        test9LongIdleOneBillionCompressesToOneWallSecond(engine);
        test10HugeBurstOverflowSafety(engine);
        test11SparseReconstructionAndCheckpointEquivalence300Frames(engine);
        test12MlfqBoostAndHigherPreemptQuantumCarry(engine);
        test13RoundRobinMidArrivalQuantumInterpolationAndConservation(engine);
        test14ImmutabilityUnavailableStatsAndIdempotentClose(engine);

        System.out.println("=========================================================");
        System.out.println("  ANIM_CPU_02_PASS checks=" + checks);
        System.out.println("=========================================================");
    }

    private static void require(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("ASSERTION FAILED: " + message);
        }
    }

    // =========================================================================
    // Test Nano Clock Helper (Monotonic, deterministic, zero sleeps)
    // =========================================================================

    private static final class TestNanoClock implements LongSupplier {
        private long currentNano = 0L;

        public TestNanoClock() {
            this(0L);
        }

        public TestNanoClock(long initialNano) {
            this.currentNano = initialNano;
        }

        public void advanceNanos(long nanos) {
            if (nanos < 0) throw new IllegalArgumentException("Cannot advance negative nanos");
            this.currentNano += nanos;
        }

        public void advanceMillis(long millis) {
            advanceNanos(millis * 1_000_000L);
        }

        public void advanceSeconds(double seconds) {
            advanceNanos((long) (seconds * 1_000_000_000.0));
        }

        public void setNano(long nano) {
            this.currentNano = nano;
        }

        @Override
        public long getAsLong() {
            return currentNano;
        }
    }

    // =========================================================================
    // Suite 1: All six scheduling algorithms replay to completion
    // =========================================================================

    private static void test1AllSixTracesReplayToCompletion(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 1: All six traces replay to completion...");

        List<ProcessTask> baseTasks = List.of(
                new ProcessTask("P1", 0, 5, 2),
                new ProcessTask("P2", 1, 3, 1),
                new ProcessTask("P3", 2, 8, 3),
                new ProcessTask("P4", 3, 2, 2)
        );

        String[] algorithms = {"FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ"};

        for (String alg : algorithms) {
            CpuRequest req = new CpuRequest(
                    alg,
                    2, // quantum
                    "Lower number = higher priority",
                    baseTasks,
                    2, 4, 8, 20
            );

            CpuSimulationTrace trace = engine.scheduleWithTrace(req);
            require(trace != null, "Trace không được null cho thuật toán: " + alg);
            require(trace.getFrameCount() >= 2, "Trace phải có ít nhất 2 frames: " + alg);

            TestNanoClock clock = new TestNanoClock(1_000_000_000L);
            CpuReplaySession session = new CpuReplaySession(trace, clock);

            require(session.getState() == CpuReplayState.READY, "Khởi đầu phải READY cho " + alg);
            require(session.getCurrentFrameIndex() == 0, "Khởi đầu ở frame 0 cho " + alg);
            require(Math.abs(session.getPlayheadFraction() - 0.0) < EPS, "Khởi đầu fraction 0 cho " + alg);
            require(Math.abs(session.getSpeed() - 1.0) < EPS, "Khởi đầu speed 1x cho " + alg);

            session.play();
            require(session.getState() == CpuReplayState.PLAYING, "Sau play phải PLAYING cho " + alg);

            // Advance until FINISHED
            int safetyTicks = 0;
            while (session.getState() != CpuReplayState.FINISHED && safetyTicks < 1000) {
                clock.advanceMillis(100);
                session.tick();
                safetyTicks++;
            }

            require(session.getState() == CpuReplayState.FINISHED, "Phiên phải đạt FINISHED cho " + alg);
            require(session.getCurrentFrameIndex() == trace.getFrameCount() - 1, "Phiên phải ở frame cuối cho " + alg);

            CpuReplayView view = session.getView();
            require(view.getState() == CpuReplayState.FINISHED, "View state phải FINISHED cho " + alg);
            require(view.isFinalStatisticsAvailable(), "Thống kê cuối phải sẵn sàng cho " + alg);
            require(view.getFinalResponse().isPresent(), "Final response phải có giá trị cho " + alg);

            CpuResponse resp = view.getFinalResponse().get();
            require(resp.getMakespan() == trace.getResponse().getMakespan(), "Makespan phải khớp cho " + alg);
            require(Math.abs(resp.getAvgWait() - trace.getResponse().getAvgWait()) < EPS, "Avg wait phải khớp cho " + alg);
            require(Math.abs(resp.getAvgTurnaround() - trace.getResponse().getAvgTurnaround()) < EPS, "Avg TAT phải khớp cho " + alg);

            // Verify all processes completed and metrics match
            for (ProcessMetric pm : resp.getMetrics()) {
                CpuProcessInterpolationRecord pRec = view.getProcess(pm.getProcessName());
                require(pRec != null, "Tiến trình " + pm.getProcessName() + " phải có mặt");
                require(pRec.isCompleted(), "Tiến trình " + pm.getProcessName() + " phải COMPLETED");
                require(pRec.hasCompletionMetrics(), "Tiến trình phải có completion metrics");
                require(pRec.getCompletionTime().orElse(-1) == pm.getCompletion(), "CT phải khớp cho " + pm.getProcessName());
                require(pRec.getTurnaroundTime().orElse(-1) == pm.getTurnaround(), "TAT phải khớp cho " + pm.getProcessName());
                require(pRec.getWaitingTime().orElse(-1) == pm.getWaiting(), "WT phải khớp cho " + pm.getProcessName());
                require(pRec.getResponseTime().orElse(-1) == pm.getResponse(), "RT phải khớp cho " + pm.getProcessName());
                require(pRec.isCpuTimeConserved(), "Bảo toàn CPU phải đúng cho " + pm.getProcessName());
            }

            require(!view.canStepNext(), "FINISHED phải vô hiệu Bước tiếp cho " + alg);
            require(!view.canPlay(), "FINISHED phải vô hiệu Play cho " + alg);
            require(view.canReset(), "FINISHED phải cho phép Làm lại cho " + alg);
            require(view.canStepPrevious(), "FINISHED phải cho phép Bước trước cho " + alg);
        }
    }

    // =========================================================================
    // Suite 2: Initial t0/t0 milestone advance (atomic playing, individually reachable)
    // =========================================================================

    private static void test2InitialSameTAdvanceAndReachable(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 2: Initial t0/t0 advance and individually reachable...");

        CpuRequest req = new CpuRequest(
                "FCFS",
                0,
                null,
                List.of(
                        new ProcessTask("P1", 0, 5, 0),
                        new ProcessTask("P2", 1, 2, 0)
                ),
                2, 4, 8, 20
        );

        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        require(trace.getFrame(0).getTimestamp() == 0, "Frame 0 phải t=0");
        require(trace.getFrame(1).getTimestamp() == 0, "Frame 1 phải t=0");

        TestNanoClock clock = new TestNanoClock(0L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        // Frame 0 in READY
        require(session.getState() == CpuReplayState.READY, "State ban đầu READY");
        require(session.getCurrentFrameIndex() == 0, "Frame ban đầu 0");
        CpuReplayView v0 = session.getView();
        require(v0.isIdle(), "Frame 0 preadmission phải IDLE");
        require(!v0.canStepPrevious(), "Frame 0 READY phải vô hiệu Bước trước");
        require(!v0.canReset(), "Frame 0 READY phải vô hiệu Làm lại");
        require(v0.canStepNext(), "Frame 0 phải cho phép Bước tiếp");
        require(v0.canPlay(), "Frame 0 phải cho phép Bắt đầu");

        // Step Next to Frame 1 (same t=0 milestone, individually reachable!)
        session.stepNext();
        require(session.getState() == CpuReplayState.PAUSED, "Sau stepNext phải PAUSED");
        require(session.getCurrentFrameIndex() == 1, "Phải đến Frame 1");
        CpuReplayView v1 = session.getView();
        require(v1.getCurrentMilestoneTimestamp() == 0, "Frame 1 timestamp phải 0");
        require("P1".equals(v1.getRunningProcess()), "Frame 1 P1 phải được dispatch");
        require(v1.canStepPrevious(), "Frame 1 phải cho phép Bước trước");
        require(v1.canReset(), "Frame 1 phải cho phép Làm lại");

        // Step Previous back to Frame 0
        session.stepPrevious();
        require(session.getCurrentFrameIndex() == 0, "Bước trước từ Frame 1 phải về Frame 0");
        require(session.getView().isIdle(), "Trở về Frame 0 preadmission");

        // Step Next again to Frame 1, then step Next to Frame 2
        session.stepNext();
        require(session.getCurrentFrameIndex() == 1, "Bước tiếp lại về Frame 1");
        session.stepNext();
        require(session.getCurrentFrameIndex() == 2, "Bước tiếp từ Frame 1 phải đến Frame 2");
        require(session.getView().getCurrentMilestoneTimestamp() == 1, "Frame 2 timestamp phải 1 (arrival P2)");

        // Reset
        session.reset();
        require(session.getState() == CpuReplayState.READY, "Sau reset phải READY");
        require(session.getCurrentFrameIndex() == 0, "Sau reset phải ở Frame 0");

        // Now test atomic playing advance across same-t frames
        session.play();
        require(session.getState() == CpuReplayState.PLAYING, "State phải PLAYING");
        require(session.getCurrentFrameIndex() == 1, "Play từ Frame 0 phải tự động chuyển nguyên tử qua Frame 1 vì cùng t=0");
        require("P1".equals(session.getView().getRunningProcess()), "P1 đang chạy tại Frame 1");
    }

    // =========================================================================
    // Suite 3: 100ms partial, 500ms pause, 10s paused resume
    // =========================================================================

    private static void test3PartialInterval100msPause500msResume10s(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 3: 100ms partial, 500ms pause, 10s paused resume...");

        CpuRequest req = new CpuRequest(
                "FCFS",
                0,
                null,
                List.of(
                        new ProcessTask("P1", 0, 10, 0),
                        new ProcessTask("P2", 5, 2, 0)
                ),
                2, 4, 8, 20
        );

        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        // Frame 0: t=0 (preadmission)
        // Frame 1: t=0 (dispatch P1)
        // Frame 2: t=5 (arrival P2) -> positive interval from t=0 to t=5 (length 5)
        require(trace.getFrame(1).getTimestamp() == 0, "Frame 1 t=0");
        require(trace.getFrame(2).getTimestamp() == 5, "Frame 2 t=5");

        TestNanoClock clock = new TestNanoClock(100_000_000L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        session.play();
        require(session.getCurrentFrameIndex() == 1, "Sau play ở Frame 1");

        // 100ms partial tick at 1x speed (interval wall duration is 1,000ms)
        clock.advanceMillis(100);
        session.tick();

        require(session.getCurrentFrameIndex() == 1, "Vẫn ở Frame 1");
        require(Math.abs(session.getPlayheadFraction() - 0.1) < 1e-4, "Fraction phải là 0.1 (100ms / 1000ms): " + session.getPlayheadFraction());
        require(session.isPartialInterval(), "Phải là partial interval");
        // Simulated time: 0 + 0.1 * (5 - 0) = 0.5
        require(Math.abs(session.getSimulatedTime() - 0.5) < 1e-4, "Simulated time phải 0.5: " + session.getSimulatedTime());

        CpuReplayView vPartial = session.getView();
        CpuProcessInterpolationRecord p1 = vPartial.getProcess("P1");
        require(p1 != null, "P1 phải tồn tại");
        require(Math.abs(p1.remainingBurst() - 9.5) < 1e-4, "Remaining burst P1 phải 9.5: " + p1.remainingBurst());
        require(Math.abs(p1.executedBurst() - 0.5) < 1e-4, "Executed burst P1 phải 0.5: " + p1.executedBurst());
        require(p1.isCpuTimeConserved(), "Bảo toàn CPU phải thỏa mãn");

        // Pause
        session.pause();
        require(session.getState() == CpuReplayState.PAUSED, "State phải PAUSED");
        require(Math.abs(session.getPlayheadFraction() - 0.1) < 1e-4, "Fraction giữ nguyên khi pause");

        // 500ms while paused
        clock.advanceMillis(500);
        session.tick(); // Calling tick while paused must not advance
        require(Math.abs(session.getPlayheadFraction() - 0.1) < 1e-4, "Fraction không đổi khi paused 500ms");
        require(Math.abs(session.getSimulatedTime() - 0.5) < 1e-4, "Simulated time không đổi khi paused 500ms");

        // 10s while paused
        clock.advanceSeconds(10.0);
        session.tick();
        require(Math.abs(session.getPlayheadFraction() - 0.1) < 1e-4, "Fraction không đổi khi paused 10s");

        // Resume play
        session.play();
        require(session.getState() == CpuReplayState.PLAYING, "State phải PLAYING");
        require(Math.abs(session.getPlayheadFraction() - 0.1) < 1e-4, "Fraction giữ nguyên ngay sau resume");

        // Advance 400ms at 1x: total interval elapsed is 100ms + 400ms = 500ms (fraction 0.5)
        clock.advanceMillis(400);
        session.tick();

        require(session.getCurrentFrameIndex() == 1, "Vẫn ở Frame 1");
        require(Math.abs(session.getPlayheadFraction() - 0.5) < 1e-4, "Fraction phải là 0.5: " + session.getPlayheadFraction());
        require(Math.abs(session.getSimulatedTime() - 2.5) < 1e-4, "Simulated time phải 2.5: " + session.getSimulatedTime());

        CpuProcessInterpolationRecord p1Resume = session.getView().getProcess("P1");
        require(Math.abs(p1Resume.remainingBurst() - 7.5) < 1e-4, "Remaining burst P1 phải 7.5");
        require(Math.abs(p1Resume.executedBurst() - 2.5) < 1e-4, "Executed burst P1 phải 2.5");
        require(p1Resume.isCpuTimeConserved(), "Bảo toàn CPU sau resume");
    }

    // =========================================================================
    // Suite 4: Speed changes strictly 0.5x, 1.0x, 2.0x (playing and paused)
    // =========================================================================

    private static void test4SpeedChangesPlayingAndPaused(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 4: Speed changes (0.5x, 1.0x, 2.0x) playing and paused...");

        CpuRequest req = new CpuRequest(
                "FCFS",
                0,
                null,
                List.of(
                        new ProcessTask("P1", 0, 10, 0),
                        new ProcessTask("P2", 4, 2, 0)
                ),
                2, 4, 8, 20
        );
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        TestNanoClock clock = new TestNanoClock(0L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        // Reject invalid speeds
        double[] invalidSpeeds = {0.0, -1.0, 1.5, 0.75, 3.0, -0.5, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (double badSpeed : invalidSpeeds) {
            boolean caught = false;
            try {
                session.setSpeed(badSpeed);
            } catch (IllegalArgumentException e) {
                caught = true;
            }
            require(caught, "Phải từ chối tốc độ không hợp lệ: " + badSpeed);
        }

        // Start playing at 1x
        session.play();
        clock.advanceMillis(200); // 200ms -> fraction 0.2 at 1x
        session.tick();
        require(Math.abs(session.getPlayheadFraction() - 0.2) < 1e-4, "Fraction ban đầu 0.2");

        // Pause and change speed to 2.0x: playhead fraction must NOT change
        session.pause();
        session.setSpeed(2.0);
        require(Math.abs(session.getSpeed() - 2.0) < EPS, "Speed phải là 2.0");
        require(Math.abs(session.getPlayheadFraction() - 0.2) < 1e-4, "Fraction khi pause không được đổi khi đổi speed");

        // Resume at 2.0x: advance 150ms. At 2x, 150ms is 150 / 500 = 0.3 fraction!
        session.play();
        clock.advanceMillis(150);
        session.tick();
        require(Math.abs(session.getPlayheadFraction() - 0.5) < 1e-4, "Fraction sau 150ms tại 2x phải là 0.5: " + session.getPlayheadFraction());

        // Change speed while PLAYING to 0.5x:
        // Clock has advanced 100ms at 2x before setSpeed is called!
        // At 2x, 100ms is 0.2 fraction -> fraction before change settles to 0.7!
        clock.advanceMillis(100);
        session.setSpeed(0.5); // Settles old speed elapsed to 0.7
        require(Math.abs(session.getSpeed() - 0.5) < EPS, "Speed phải là 0.5");
        require(Math.abs(session.getPlayheadFraction() - 0.7) < 1e-4, "Old-speed elapsed phải được settle: " + session.getPlayheadFraction());

        // Now advance 200ms at 0.5x: total interval wall duration is 2,000ms. 200ms is 0.1 fraction!
        clock.advanceMillis(200);
        session.tick();
        require(Math.abs(session.getPlayheadFraction() - 0.8) < 1e-4, "Fraction phải là 0.8: " + session.getPlayheadFraction());
    }

    // =========================================================================
    // Suite 5: Delayed callback backlog across multiple milestones
    // =========================================================================

    private static void test5DelayedCallbackBacklog(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 5: Delayed callback backlog across boundaries...");

        // 4 positive intervals:
        // Frame 1: t=0, Frame 2: t=1, Frame 3: t=2, Frame 4: t=3, Frame 5: t=4
        CpuRequest req = new CpuRequest(
                "FCFS",
                0,
                null,
                List.of(
                        new ProcessTask("P1", 0, 1, 0),
                        new ProcessTask("P2", 1, 1, 0),
                        new ProcessTask("P3", 2, 1, 0),
                        new ProcessTask("P4", 3, 1, 0)
                ),
                2, 4, 8, 20
        );

        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        TestNanoClock clock = new TestNanoClock(0L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        session.play();
        require(session.getCurrentFrameIndex() == 1, "Ở Frame 1 sau play");

        // Backlog: clock jumps by 2.65 seconds in a single tick!
        // Interval 1->2 takes 1.0s (remaining 1.65s)
        // Interval 2->3 takes 1.0s (remaining 0.65s)
        // Interval 3->4 takes 1.0s. 0.65s < 1.0s -> lands at Frame 3 with fraction 0.65!
        clock.advanceSeconds(2.65);
        session.tick();

        require(session.getCurrentFrameIndex() == 3, "Phải ở Frame 3 sau backlog 2.65s: " + session.getCurrentFrameIndex());
        require(Math.abs(session.getPlayheadFraction() - 0.65) < 1e-4, "Fraction phải là 0.65: " + session.getPlayheadFraction());

        // Backlog jump of another 3 seconds: should finish the entire simulation cleanly to FINISHED
        clock.advanceSeconds(3.0);
        session.tick();

        require(session.getState() == CpuReplayState.FINISHED, "Phải kết thúc FINISHED");
        require(session.getCurrentFrameIndex() == trace.getFrameCount() - 1, "Phải ở frame cuối");
    }

    // =========================================================================
    // Suite 6: Exact vs partial Previous and Next stepping
    // =========================================================================

    private static void test6ExactVsPartialPrevNext(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 6: Exact vs partial Prev/Next...");

        CpuRequest req = new CpuRequest(
                "FCFS",
                0,
                null,
                List.of(
                        new ProcessTask("P1", 0, 4, 0),
                        new ProcessTask("P2", 2, 2, 0)
                ),
                2, 4, 8, 20
        );

        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        TestNanoClock clock = new TestNanoClock(0L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        // Frame 0 exact: stepNext -> Frame 1
        session.stepNext();
        require(session.getCurrentFrameIndex() == 1, "StepNext từ 0 đến 1");
        require(Math.abs(session.getPlayheadFraction() - 0.0) < EPS, "Fraction exact 0");

        // Frame 1 exact: stepNext -> Frame 2
        session.stepNext();
        require(session.getCurrentFrameIndex() == 2, "StepNext từ 1 đến 2");
        require(Math.abs(session.getPlayheadFraction() - 0.0) < EPS, "Fraction exact 0");

        // Frame 2 exact: stepPrevious -> Frame 1
        session.stepPrevious();
        require(session.getCurrentFrameIndex() == 1, "StepPrevious từ 2 về 1");
        require(Math.abs(session.getPlayheadFraction() - 0.0) < EPS, "Fraction exact 0");

        // Partial interval test: play and advance 250ms into interval 1->2
        session.play();
        clock.advanceMillis(250);
        session.tick();
        require(session.getCurrentFrameIndex() == 1, "Vẫn ở Frame 1");
        require(Math.abs(session.getPlayheadFraction() - 0.25) < 1e-4, "Fraction là 0.25");

        // Step Previous from partial: must return to left boundary (Frame 1, fraction 0.0)!
        session.stepPrevious();
        require(session.getCurrentFrameIndex() == 1, "StepPrevious từ partial phải về left boundary (Frame 1)");
        require(Math.abs(session.getPlayheadFraction() - 0.0) < EPS, "Fraction phải là 0.0");
        require(session.getState() == CpuReplayState.PAUSED, "State phải PAUSED");

        // Play and advance 400ms into interval 1->2
        session.play();
        clock.advanceMillis(400);
        session.tick();
        require(Math.abs(session.getPlayheadFraction() - 0.4) < 1e-4, "Fraction là 0.4");

        // Step Next from partial: must snap to right boundary (Frame 2, fraction 0.0)!
        session.stepNext();
        require(session.getCurrentFrameIndex() == 2, "StepNext từ partial phải sang right boundary (Frame 2)");
        require(Math.abs(session.getPlayheadFraction() - 0.0) < EPS, "Fraction phải là 0.0");
        require(session.getState() == CpuReplayState.PAUSED, "State phải PAUSED");
    }

    // =========================================================================
    // Suite 7: Reset preserves trace identity and speed
    // =========================================================================

    private static void test7ResetPreservesTraceIdentityAndSpeed(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 7: Reset preserves trace identity and speed...");

        CpuRequest req = new CpuRequest(
                "SJF",
                0,
                null,
                List.of(
                        new ProcessTask("P1", 0, 4, 0),
                        new ProcessTask("P2", 1, 2, 0)
                ),
                2, 4, 8, 20
        );

        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        TestNanoClock clock = new TestNanoClock(0L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        session.setSpeed(2.0);
        session.play();
        clock.advanceMillis(300);
        session.tick();

        require(session.getCurrentFrameIndex() > 0, "Đã chạy qua frame 0");
        require(session.getState() == CpuReplayState.PLAYING, "Đang PLAYING");

        session.reset();

        require(session.getState() == CpuReplayState.READY, "Sau reset phải READY");
        require(session.getCurrentFrameIndex() == 0, "Sau reset ở Frame 0");
        require(Math.abs(session.getPlayheadFraction() - 0.0) < EPS, "Fraction 0");
        require(Math.abs(session.getSpeed() - 2.0) < EPS, "Tốc độ 2.0x được giữ nguyên");
        require(session.getTrace() == trace, "Trace identity phải được giữ nguyên");

        CpuReplayView v = session.getView();
        require(v.canPlay(), "Có thể Play");
        require(!v.canPause(), "Không thể Pause");
        require(!v.canReset(), "Frame 0 READY không cần Reset");
        require(!v.canStepPrevious(), "Frame 0 READY không thể lùi");
        require(v.canStepNext(), "Có thể tiến");
    }

    // =========================================================================
    // Suite 8: Final frame disables Next and does not autoplay loop
    // =========================================================================

    private static void test8FinalFrameDisableNextAndNoAutoloop(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 8: Final frame disable Next and no autoplay loop...");

        CpuRequest req = new CpuRequest(
                "FCFS",
                0,
                null,
                List.of(
                        new ProcessTask("P1", 0, 2, 0),
                        new ProcessTask("P2", 2, 1, 0)
                ),
                2, 4, 8, 20
        );

        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        TestNanoClock clock = new TestNanoClock(0L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        session.play();
        clock.advanceSeconds(10.0);
        session.tick();

        require(session.getState() == CpuReplayState.FINISHED, "Phiên phải FINISHED");
        require(session.getCurrentFrameIndex() == trace.getFrameCount() - 1, "Ở frame cuối");

        CpuReplayView vFinished = session.getView();
        require(!vFinished.canStepNext(), "FINISHED phải disable Bước tiếp");
        require(!vFinished.canPlay(), "FINISHED phải disable Play");
        require(vFinished.canReset(), "FINISHED phải cho phép Làm lại");
        require(vFinished.canStepPrevious(), "FINISHED phải cho phép Bước trước");

        // Attempting to play from FINISHED must NOT restart or loop
        session.play();
        require(session.getState() == CpuReplayState.FINISHED, "Play khi FINISHED không được loop");
        require(session.getCurrentFrameIndex() == trace.getFrameCount() - 1, "Vẫn ở frame cuối");

        // Stepping previous from FINISHED must step back to lastFrameIndex - 1 and PAUSE
        int lastIdx = trace.getFrameCount() - 1;
        session.stepPrevious();
        require(session.getState() == CpuReplayState.PAUSED, "StepPrevious từ FINISHED phải chuyển sang PAUSED");
        require(session.getCurrentFrameIndex() == lastIdx - 1, "Phải lùi về index - 1: " + session.getCurrentFrameIndex());
        require(session.getView().canStepNext(), "Tại last - 1 có thể Bước tiếp");
        require(session.getView().canPlay(), "Tại last - 1 có thể Play");
    }

    // =========================================================================
    // Suite 9: Long idle (1 billion ticks) compresses to 1 wall second
    // =========================================================================

    private static void test9LongIdleOneBillionCompressesToOneWallSecond(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 9: Long idle 1 billion compresses to 1 wall second...");

        CpuRequest req = new CpuRequest(
                "FCFS",
                0,
                null,
                List.of(
                        new ProcessTask("P1", 0, 1, 0),
                        new ProcessTask("P2", 1_000_000_000, 1, 0)
                ),
                2, 4, 8, 20
        );

        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        // Find frame with IDLE_START event (after P1 finishes at t=1)
        int idleStartFrame = -1;
        for (int i = 0; i < trace.getFrameCount(); i++) {
            if (trace.getFrame(i).getEvents().stream().anyMatch(e -> e.type() == CpuSimulationEventType.IDLE_START)) {
                idleStartFrame = i;
                break;
            }
        }
        require(idleStartFrame >= 0, "Phải có frame IDLE_START");

        TestNanoClock clock = new TestNanoClock(0L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        // Frame 0: t=0 preadmission
        require(session.getCurrentFrameIndex() == 0, "Frame 0 t=0 preadmission");
        session.stepNext();
        // Frame 1: t=0 dispatch P1
        require(session.getCurrentFrameIndex() == 1, "Frame 1 t=0 dispatch P1");
        session.stepNext();
        // Frame 2: t=1 idle start (manualNext twice is idle t1)
        require(session.getCurrentFrameIndex() == 2, "Frame 2 t=1 idle start (manualNext twice is idle t1)");
        require(session.getView().isIdle(), "Trạng thái CPU phải IDLE tại t=1");
        require(Math.abs(session.getSimulatedTime() - 1.0) < EPS, "Simulated time tại idle start phải 1.0");

        // Start playback across this 1 billion idle interval
        session.play();
        // 500ms from play gives 500000000.5
        clock.advanceMillis(500);
        session.tick();

        require(session.getCurrentFrameIndex() == 2, "Vẫn trong interval IDLE tại 500ms");
        require(Math.abs(session.getPlayheadFraction() - 0.5) < 1e-4, "Fraction là 0.5");
        require(Math.abs(session.getSimulatedTime() - 500_000_000.5) < 1.0, "500ms from play gives 500000000.5: " + session.getSimulatedTime());

        // 1 wallsec gives 1b
        clock.advanceMillis(500);
        session.tick();

        require(session.getCurrentFrameIndex() == 3, "1 wallsec gives 1b: Frame 3 dispatch P2 tại t=1_000_000_000");
        require(Math.abs(session.getSimulatedTime() - 1_000_000_000.0) < EPS, "Simulated time đạt 1 tỷ");
    }

    // =========================================================================
    // Suite 10: Huge burst timeline math overflow safety
    // =========================================================================

    private static void test10HugeBurstOverflowSafety(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 10: Huge burst overflow safety...");

        CpuRequest req = new CpuRequest(
                "FCFS",
                0,
                null,
                List.of(
                        new ProcessTask("P1", 0, 500_000_000, 0),
                        new ProcessTask("P2", 100_000_000, 500_000_000, 0)
                ),
                2, 4, 8, 20
        );

        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        TestNanoClock clock = new TestNanoClock(0L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        session.play();
        clock.advanceMillis(250);
        session.tick();

        require(!Double.isNaN(session.getSimulatedTime()), "Simulated time không được NaN");
        require(!Double.isInfinite(session.getSimulatedTime()), "Simulated time không được Infinite");
        require(session.getSimulatedTime() >= 0.0, "Simulated time không được âm");

        CpuProcessInterpolationRecord p1 = session.getView().getProcess("P1");
        require(p1.isCpuTimeConserved(), "Bảo toàn CPU vẫn đúng với huge burst");
        require(p1.remainingBurst() >= 0.0, "Remaining burst không được âm");
        require(p1.executedBurst() >= 0.0, "Executed burst không được âm");
    }

    // =========================================================================
    // Suite 11: 300+ frame checkpoint reverse/replay queue equivalence
    // =========================================================================

    private static void test11SparseReconstructionAndCheckpointEquivalence300Frames(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 11: 300+ frame checkpoint reverse/replay queue equivalence...");

        List<ProcessTask> tasks = new ArrayList<>(20);
        for (int i = 0; i < 20; i++) {
            tasks.add(new ProcessTask("P" + i, i, 30, 0));
        }

        CpuRequest req = new CpuRequest("RR", 1, null, tasks, 2, 4, 8, 20);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        require(trace.getFrameCount() >= 300, "Trace phải có >= 300 frames: " + trace.getFrameCount());

        TestNanoClock clock = new TestNanoClock(0L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        // Advance to frame 200
        while (session.getCurrentFrameIndex() < 200) {
            session.stepNext();
        }
        require(session.getCurrentFrameIndex() == 200, "Đang ở Frame 200");

        // Verify queue and states against trace at frame 200
        CpuReplayView v200 = session.getView();
        require(v200.getReadyQueue().equals(trace.getReadyQueueAt(200)), "Ready queue tại frame 200 phải khớp trace");
        for (ProcessTask t : tasks) {
            CpuProcessInterpolationRecord p = v200.getProcess(t.getName());
            CpuSimulationProcessSnapshot s = trace.getProcessStateAt(200, t.getName());
            require(Math.abs(p.remainingBurst() - s.remainingBurst()) < EPS, "Remaining burst phải khớp tại 200");
            require(p.status() == s.status(), "Status phải khớp tại 200");
        }

        // Step back to frame 100
        while (session.getCurrentFrameIndex() > 100) {
            session.stepPrevious();
        }
        require(session.getCurrentFrameIndex() == 100, "Đang ở Frame 100 sau khi lùi");

        CpuReplayView v100 = session.getView();
        require(v100.getReadyQueue().equals(trace.getReadyQueueAt(100)), "Ready queue tại frame 100 phải khớp trace");

        // Step back to frame 50
        while (session.getCurrentFrameIndex() > 50) {
            session.stepPrevious();
        }
        require(session.getCurrentFrameIndex() == 50, "Đang ở Frame 50");
        require(session.getView().getReadyQueue().equals(trace.getReadyQueueAt(50)), "Ready queue tại frame 50 phải khớp trace");

        // Step forward to frame 250
        while (session.getCurrentFrameIndex() < 250) {
            session.stepNext();
        }
        require(session.getCurrentFrameIndex() == 250, "Đang ở Frame 250 sau khi tiến");
        require(session.getView().getReadyQueue().equals(trace.getReadyQueueAt(250)), "Ready queue tại frame 250 phải khớp trace");
    }

    // =========================================================================
    // Suite 12: MLFQ boost collision & higher-queue preemption quantum carry
    // =========================================================================

    private static void test12MlfqBoostAndHigherPreemptQuantumCarry(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 12: MLFQ boost & higher-queue preemption quantum carry...");

        // Higher-preempt quantum carry fixture:
        // P1(0, 10), P2(3, 1), quanta 2/4/8, boost 100
        CpuRequest reqPreempt = new CpuRequest(
                "MLFQ",
                2,
                null,
                List.of(
                        new ProcessTask("P1", 0, 10, 0),
                        new ProcessTask("P2", 3, 1, 0)
                ),
                2, 4, 8, 100
        );

        CpuSimulationTrace tracePreempt = engine.scheduleWithTrace(reqPreempt);
        TestNanoClock clock = new TestNanoClock(0L);
        CpuReplaySession session = new CpuReplaySession(tracePreempt, clock);

        // Find frame at t=2 (P1 enters Q1 with quantum 4)
        while (session.getSimulatedTime() < 2.0 && session.getState() != CpuReplayState.FINISHED) {
            session.stepNext();
        }
        require(Math.abs(session.getSimulatedTime() - 2.0) < EPS, "Ở mốc t=2");
        CpuReplayView v2 = session.getView();
        require("P1".equals(v2.getRunningProcess()), "P1 đang chạy");
        CpuProcessInterpolationRecord p1At2 = v2.getProcess("P1");
        require(Math.abs(p1At2.remainingQuantum() - 4.0) < EPS, "P1 nhận quantum 4 trong Q1 tại t=2");

        // Interpolation between t=2 and t=3: quantum should decrement from 4.0
        session.play();
        clock.advanceMillis(500); // fraction 0.5 -> simTime 2.5
        session.tick();
        require(Math.abs(session.getSimulatedTime() - 2.5) < 1e-4, "SimTime là 2.5");
        CpuProcessInterpolationRecord p1At25 = session.getView().getProcess("P1");
        require(Math.abs(p1At25.remainingQuantum() - 3.5) < 1e-4, "Quantum nội suy phải là 3.5: " + p1At25.remainingQuantum());

        // Step to t=3 (preemption milestone: P2 arrives in Q0, P1 preempted with carried quantum 3)
        while (session.getSimulatedTime() < 3.0 && session.getState() != CpuReplayState.FINISHED) {
            session.stepNext();
        }
        require(Math.abs(session.getSimulatedTime() - 3.0) < EPS, "Ở mốc t=3");
        CpuReplayView v3 = session.getView();
        require("P2".equals(v3.getRunningProcess()), "P2 được dispatch trong Q0");
        CpuProcessInterpolationRecord p1At3 = v3.getProcess("P1");
        require(p1At3.isReady(), "P1 chuyển sang READY");
        require(Math.abs(p1At3.remainingQuantum() - 3.0) < EPS, "P1 giữ lại quantum 3 (quantum carry!): " + p1At3.remainingQuantum());
        require(v3.getMlfqQueues().get(1).contains("P1"), "P1 nằm trong hàng đợi Q1");

        // MLFQ boost collision fixture:
        // P1(0, 10), P2(0, 10), P3(5, 1), quanta 4/8/16, boost 5
        CpuRequest reqBoost = new CpuRequest(
                "MLFQ",
                4,
                null,
                List.of(
                        new ProcessTask("P1", 0, 10, 0),
                        new ProcessTask("P2", 0, 10, 0),
                        new ProcessTask("P3", 5, 1, 0)
                ),
                4, 8, 16, 5
        );

        CpuSimulationTrace traceBoost = engine.scheduleWithTrace(reqBoost);
        CpuReplaySession sessionBoost = new CpuReplaySession(traceBoost, clock);

        // Step to t=5 milestone
        while (sessionBoost.getSimulatedTime() < 5.0 && sessionBoost.getState() != CpuReplayState.FINISHED) {
            sessionBoost.stepNext();
        }
        require(Math.abs(sessionBoost.getSimulatedTime() - 5.0) < EPS, "Ở mốc boost t=5");
        CpuReplayView vBoost = sessionBoost.getView();
        require("P2".equals(vBoost.getRunningProcess()), "P2 vẫn đang chạy tại t=5 sau boost");
        // Q1 and Q2 must be empty after boost
        require(vBoost.getMlfqQueues().get(1).isEmpty(), "Q1 phải rỗng sau boost");
        require(vBoost.getMlfqQueues().get(2).isEmpty(), "Q2 phải rỗng sau boost");
        // Q0 contains boosted processes
        List<String> q0 = vBoost.getMlfqQueues().get(0);
        require(q0.contains("P1"), "P1 phải được nâng lên Q0 sau boost");
        require(q0.contains("P3"), "P3 mới đến phải nằm trong Q0");
    }

    // =========================================================================
    // Suite 13: Round Robin mid-arrival quantum interpolation & conservation
    // =========================================================================

    private static void test13RoundRobinMidArrivalQuantumInterpolationAndConservation(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 13: RR quantum interpolation & CPU conservation...");

        // RR q=2 fixture: P1(0,4), P2(2,1), P3(2,1), P4(2,1)
        CpuRequest req = new CpuRequest(
                "RR",
                2,
                null,
                List.of(
                        new ProcessTask("P1", 0, 4, 0),
                        new ProcessTask("P2", 2, 1, 0),
                        new ProcessTask("P3", 2, 1, 0),
                        new ProcessTask("P4", 2, 1, 0)
                ),
                2, 4, 8, 20
        );

        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        TestNanoClock clock = new TestNanoClock(0L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        // Frame 1: P1 dispatched at t=0 with quantum 2
        session.stepNext();
        require(session.getCurrentFrameIndex() == 1, "Frame 1");
        CpuReplayView v1 = session.getView();
        require("P1".equals(v1.getRunningProcess()), "P1 chạy tại t=0");
        require(Math.abs(v1.getProcess("P1").remainingQuantum() - 2.0) < EPS, "Quantum ban đầu 2.0");

        // Play and test interpolation across interval [0, 2] at fractions 0.25, 0.5, 0.75
        session.play();

        double[] fractions = {0.25, 0.5, 0.75};
        long prevMillis = 0;
        for (double f : fractions) {
            long targetMillis = (long) (f * 1000.0);
            clock.advanceMillis(targetMillis - prevMillis);
            session.tick();
            prevMillis = targetMillis;

            CpuReplayView vf = session.getView();
            require(Math.abs(vf.getPlayheadFraction() - f) < 1e-4, "Fraction khớp: " + f);
            double expectedQuantum = 2.0 - f * 2.0;
            double expectedRemBurst = 4.0 - f * 2.0;
            double expectedExecBurst = f * 2.0;

            CpuProcessInterpolationRecord p1 = vf.getProcess("P1");
            require(Math.abs(p1.remainingQuantum() - expectedQuantum) < 1e-4, "Remaining quantum nội suy đúng: " + p1.remainingQuantum());
            require(Math.abs(p1.remainingBurst() - expectedRemBurst) < 1e-4, "Remaining burst nội suy đúng: " + p1.remainingBurst());
            require(Math.abs(p1.executedBurst() - expectedExecBurst) < 1e-4, "Executed burst nội suy đúng: " + p1.executedBurst());
            require(p1.isCpuTimeConserved(), "CPU conservation đúng tại fraction " + f);

            // Other processes must not be decremented
            for (String otherName : List.of("P2", "P3", "P4")) {
                CpuProcessInterpolationRecord other = vf.getProcess(otherName);
                require(Math.abs(other.remainingBurst() - 1.0) < EPS, "Process khác không bị giảm: " + otherName);
                require(Math.abs(other.executedBurst() - 0.0) < EPS, "Process khác executed burst = 0: " + otherName);
            }
        }
    }

    // =========================================================================
    // Suite 14: Immutability, hidden stats until COMPLETED/FINISHED, idempotent close
    // =========================================================================

    private static void test14ImmutabilityUnavailableStatsAndIdempotentClose(CpuSchedulingEngine engine) throws Exception {
        System.out.println("-> Running Suite 14: Immutability, hidden stats & idempotent close...");

        CpuRequest req = new CpuRequest(
                "FCFS",
                0,
                null,
                List.of(
                        new ProcessTask("P1", 0, 3, 0),
                        new ProcessTask("P2", 1, 2, 0)
                ),
                2, 4, 8, 20
        );

        CpuSimulationTrace trace = engine.scheduleWithTrace(req);
        TestNanoClock clock = new TestNanoClock(100L);
        CpuReplaySession session = new CpuReplaySession(trace, clock);

        CpuReplayView view0 = session.getView();

        // 1. Immutability checks on view collections
        assertThrowsUnsupported(() -> view0.getCurrentEvents().add(null), "currentEvents");
        assertThrowsUnsupported(() -> view0.getReadyQueue().add("HACK"), "readyQueue");
        assertThrowsUnsupported(() -> view0.getProcessStates().put("HACK", null), "processStates");
        assertThrowsUnsupported(() -> view0.getOrderedProcessStates().add(null), "orderedProcessStates");

        // 2. Hidden completion metrics at Frame 0 (product contract)
        for (CpuProcessInterpolationRecord p : view0.getOrderedProcessStates()) {
            require(!p.hasCompletionMetrics(), "Tiến trình chưa hoàn tất không được có completion metrics");
            require(p.getCompletionTime().isEmpty(), "CT phải empty");
            require(p.getTurnaroundTime().isEmpty(), "TAT phải empty");
            require(p.getWaitingTime().isEmpty(), "WT phải empty");
            require(p.getResponseTime().isEmpty(), "RT phải empty (ẩn theo product contract)");

            assertThrowsIllegalState(p::getCompletionTimeOrThrow, "CT getter throw khi chưa hoàn tất");
            assertThrowsIllegalState(p::getTurnaroundTimeOrThrow, "TAT getter throw khi chưa hoàn tất");
            assertThrowsIllegalState(p::getWaitingTimeOrThrow, "WT getter throw khi chưa hoàn tất");
            assertThrowsIllegalState(p::getResponseTimeOrThrow, "RT getter throw khi chưa hoàn tất");
        }

        // Final statistics hidden when not FINISHED
        require(!view0.isFinalStatisticsAvailable(), "Final stats không được sẵn sàng ở frame 0");
        require(view0.getFinalResponse().isEmpty(), "Final response phải empty");
        require(view0.getAvgWait().isEmpty(), "Avg wait phải empty");
        assertThrowsIllegalState(view0::getFinalResponseOrThrow, "FinalResponse getter throw khi chưa FINISHED");
        assertThrowsIllegalState(view0::getAvgWaitOrThrow, "AvgWait getter throw khi chưa FINISHED");

        // 3. Monotonic backwards clock rejection without jumping playhead
        session.play();
        clock.advanceMillis(100);
        session.tick();
        double frac = session.getPlayheadFraction();
        require(frac > 0.0, "Fraction > 0");

        // Tick with earlier timestamp
        session.tick(50L);
        require(Math.abs(session.getPlayheadFraction() - frac) < EPS, "Tick lùi không được đổi fraction");

        // 4. Query getters do not secretly consume clock
        long timeBefore = clock.getAsLong();
        for (int i = 0; i < 50; i++) {
            session.getView();
            session.getSimulatedTime();
            session.getState();
            session.getPlayheadFraction();
        }
        require(clock.getAsLong() == timeBefore, "Getters không được gọi nanoClock");

        // 5. Idempotent close
        require(!session.isClosed(), "Chưa close");
        session.close();
        require(session.isClosed(), "Đã close");
        session.dispose(); // idempotent
        require(session.isClosed(), "Vẫn closed");

        // Operations after close throw IllegalStateException
        assertThrowsIllegalState(session::play, "play after close");
        assertThrowsIllegalState(session::stepNext, "stepNext after close");
        assertThrowsIllegalState(session::stepPrevious, "stepPrevious after close");
        assertThrowsIllegalState(session::reset, "reset after close");
        assertThrowsIllegalState(() -> session.setSpeed(2.0), "setSpeed after close");
        assertThrowsIllegalState(session::tick, "tick after close");
    }

    private static void assertThrowsUnsupported(Runnable action, String label) {
        boolean caught = false;
        try {
            action.run();
        } catch (UnsupportedOperationException e) {
            caught = true;
        }
        require(caught, "Collection phải immutable (UnsupportedOperationException) cho: " + label);
    }

    private static void assertThrowsIllegalState(Runnable action, String label) {
        boolean caught = false;
        try {
            action.run();
        } catch (IllegalStateException e) {
            caught = true;
        }
        require(caught, "Phải ném IllegalStateException cho: " + label);
    }
}
