package com.algorithmstudio;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.service.cpu.replay.*;

import java.util.*;

/**
 * Task ANIM-CPU-04 Verification Runner: Fixtures & Deterministic Replay Integrity.
 * Covers:
 * 1. Non-preemptive arrival retain decisions (FCFS, SJF, Priority lower/higher).
 * 2. Strict equal SRTF t=3 retains P3 (equal remaining) with CT15/8/4/5, WT7/3/0/1, RT0/0/0/1.
 * 3. RR simultaneous arrivals admitted before quantum-expired requeue: [P2, P3, P4, P1].
 * 4. MLFQ canonical 4-process fixture (quanta 4/8/16, boost 5) with UI-valid 4 processes,
 *    running-head FIFO at t=5, prefix P1[0,4], P2[4,5], P2[5,9], P3[9,10].
 * 5. MLFQ higher-queue preemption with quantum carry: P1 preserves remaining quantum in Q1.
 * 6. MLFQ Q2 tail round-robin rotation.
 * 7. MLFQ boost/completion collision: completing process at t=boost not re-admitted or boosted.
 * 8. Merged RR quantum events preserved in trace despite merged Gantt segments.
 * 9. Extreme billion idle jumps without excess frames.
 * 10. Bidirectional replay determinism: forward -> backward -> forward state exact parity.
 */
public final class CpuSimulationQa04FixtureRunner {

    private static int checks = 0;
    private static final double EPS = 1e-9;

    public static void main(String[] args) throws Exception {
        System.out.println("=== STARTING ANIM-CPU-04 FIXTURE & REPLAY VALIDATION ===");

        CpuSchedulingEngine engine = new CpuSchedulingEngine();

        testNonPreemptiveRetainedDecisions(engine);
        testStrictEqualSrtf(engine);
        testRoundRobinArrivalsBeforeRequeue(engine);
        testMlfqCanonicalBoostFixture(engine);
        testMlfqHigherQueuePreemption(engine);
        testMlfqQ2TailRoundRobin(engine);
        testMlfqBoostCompletionCollision(engine);
        testMergedRrQuantumEvents(engine);
        testExtremeBillionIdle(engine);
        testBidirectionalReplayDeterminism(engine);

        System.out.println("=========================================================");
        System.out.println("  CPU_SIMULATION_QA04_FIXTURE_PASS checks=" + checks);
        System.out.println("=========================================================");
    }

    private static void require(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("ASSERTION FAILED: " + message);
        }
    }

    private static void near(double actual, double expected, String message) {
        checks++;
        if (Math.abs(actual - expected) > 1e-4) {
            throw new AssertionError(String.format(Locale.US,
                    "ASSERTION FAILED: %s (expected: %.4f, actual: %.4f)", message, expected, actual));
        }
    }

    // =========================================================================
    // 1. Non-preemptive Retained Decisions: FCFS, SJF, Priority modes
    // Dataset: P1(0,5), P2(1,2), P3(2,1), P4(3,1)
    // =========================================================================
    private static void testNonPreemptiveRetainedDecisions(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 1. Non-preemptive Retained Decisions (FCFS, SJF, Priority)");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 5, 3),
                new ProcessTask("P2", 1, 2, 1),
                new ProcessTask("P3", 2, 1, 4),
                new ProcessTask("P4", 3, 1, 2)
        );

        // FCFS: P1 runs [0,5], arrivals at t1, t2, t3 emit NON_PREEMPTIVE_RETAIN
        CpuRequest fcfsReq = new CpuRequest("FCFS", 3, "Lower number = higher priority", tasks);
        CpuSimulationTrace fcfsTrace = engine.scheduleWithTrace(fcfsReq);

        require(fcfsTrace.getFrameCount() == 9, "FCFS frame count == 9");
        for (int t : new int[]{1, 2, 3}) {
            CpuSimulationFrame ft = findFrameAtTimestamp(fcfsTrace, t);
            require(ft != null, "FCFS frame at t=" + t + " exists");
            require("P1".equals(ft.getRunningProcess()), "FCFS P1 retained at t=" + t);
            boolean hasRetain = ft.getEvents().stream().anyMatch(e ->
                    e.type() == CpuSimulationEventType.RETAIN &&
                    "NON_PREEMPTIVE_RETAIN".equals(e.reason().getCode()));
            require(hasRetain, "FCFS t=" + t + " emits NON_PREEMPTIVE_RETAIN");
        }
        // At t=5, P1 completes, P2 dispatched (arrived at 1)
        CpuSimulationFrame fcfsT5 = findFrameAtTimestamp(fcfsTrace, 5);
        require("P2".equals(fcfsT5.getRunningProcess()), "FCFS t=5 dispatches P2");

        // SJF: tie between P3(burst=1, arr=2) and P4(burst=1, arr=3) broken by arrival time -> P3
        CpuRequest sjfReq = new CpuRequest("SJF", 3, "Lower number = higher priority", tasks);
        CpuSimulationTrace sjfTrace = engine.scheduleWithTrace(sjfReq);
        CpuSimulationFrame sjfT5 = findFrameAtTimestamp(sjfTrace, 5);
        require("P3".equals(sjfT5.getRunningProcess()), "SJF t=5 dispatches P3 (burst 1, arrival 2 before arrival 3)");

        // Priority (Lower = higher): at t=5, ready has P2(prio 1), P4(prio 2), P3(prio 4) -> dispatches P2
        CpuRequest prioLowerReq = new CpuRequest("Priority", 3, "Lower number = higher priority", tasks);
        CpuSimulationTrace prioLowerTrace = engine.scheduleWithTrace(prioLowerReq);
        require("P2".equals(findFrameAtTimestamp(prioLowerTrace, 5).getRunningProcess()), "Priority Lower dispatches P2 (prio 1)");

        // Priority (Higher = higher): at t=5, ready has P3(prio 4), P4(prio 2), P2(prio 1) -> dispatches P3
        CpuRequest prioHigherReq = new CpuRequest("Priority", 3, "Higher number = higher priority", tasks);
        CpuSimulationTrace prioHigherTrace = engine.scheduleWithTrace(prioHigherReq);
        require("P3".equals(findFrameAtTimestamp(prioHigherTrace, 5).getRunningProcess()), "Priority Higher dispatches P3 (prio 4)");
    }

    // =========================================================================
    // 2. Strict Equal SRTF: t=3 retains P3 with CT15/8/4/5, WT7/3/0/1, RT0/0/0/1
    // Dataset: P1(0,8), P2(1,4), P3(2,2), P4(3,1)
    // =========================================================================
    private static void testStrictEqualSrtf(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 2. Strict Equal SRTF");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 8, 1),
                new ProcessTask("P2", 1, 4, 1),
                new ProcessTask("P3", 2, 2, 1),
                new ProcessTask("P4", 3, 1, 1)
        );

        CpuRequest req = new CpuRequest("SRTF", 3, "Lower number = higher priority", tasks);
        CpuResponse normal = engine.schedule(req);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        // Verify normal response matches hand calculation
        require(normal.getMakespan() == 15, "SRTF makespan == 15");
        Map<String, ProcessMetric> metricMap = new HashMap<>();
        for (ProcessMetric m : normal.getMetrics()) {
            metricMap.put(m.getProcessName(), m);
        }

        // Expected CT: P1=15, P2=8, P3=4, P4=5
        require(metricMap.get("P1").getCompletion() == 15, "P1 CT == 15");
        require(metricMap.get("P2").getCompletion() == 8, "P2 CT == 8");
        require(metricMap.get("P3").getCompletion() == 4, "P3 CT == 4");
        require(metricMap.get("P4").getCompletion() == 5, "P4 CT == 5");

        // Expected WT: P1=7, P2=3, P3=0, P4=1
        require(metricMap.get("P1").getWaiting() == 7, "P1 WT == 7");
        require(metricMap.get("P2").getWaiting() == 3, "P2 WT == 3");
        require(metricMap.get("P3").getWaiting() == 0, "P3 WT == 0");
        require(metricMap.get("P4").getWaiting() == 1, "P4 WT == 1");

        // Expected RT: P1=0, P2=0, P3=0, P4=1
        require(metricMap.get("P1").getResponse() == 0, "P1 RT == 0");
        require(metricMap.get("P2").getResponse() == 0, "P2 RT == 0");
        require(metricMap.get("P3").getResponse() == 0, "P3 RT == 0");
        require(metricMap.get("P4").getResponse() == 1, "P4 RT == 1");

        // Frame at t=3: P3 running has remaining 1, P4 arrives with burst 1. Tie: P3 retains!
        CpuSimulationFrame fT3 = findFrameAtTimestamp(trace, 3);
        require(fT3 != null, "Frame at t=3 exists");
        require("P3".equals(fT3.getRunningProcess()), "P3 retained at t=3 on equal remaining burst");
        boolean equalRetainFound = fT3.getEvents().stream().anyMatch(e ->
                e.reason() != null && "SRTF_EQUAL_RETAIN".equals(e.reason().getCode()));
        require(equalRetainFound, "SRTF_EQUAL_RETAIN event recorded at t=3");

        // Replay view completion metrics gated until completed
        CpuReplaySession session = new CpuReplaySession(trace);
        // At Frame 0, all completion metrics empty
        for (var rec : session.getView().getProcessStates().values()) {
            require(!rec.hasCompletionMetrics(), "No metrics at Frame 0 for " + rec.name());
        }
        while (session.getView().canStepNext()) {
            session.stepNext();
            int currentT = (int) session.getView().getSimulatedTime();
            if (currentT == 4 && session.getView().getCurrentFrameIndex() > 0) {
                var p3 = session.getView().getProcessStates().get("P3");
                if (p3.status() == CpuSimulationProcessStatus.COMPLETED) {
                    require(p3.hasCompletionMetrics(), "P3 completed at t=4 has completion metrics");
                    require(p3.rawCompletionTime() == 4, "P3 CT == 4 in replay");
                    require(p3.getWaitingTime().orElse(-1) == 0, "P3 WT == 0 in replay");
                }
            }
        }
        require(session.getState() == CpuReplayState.FINISHED, "Replay reaches FINISHED");
        near(session.getView().getAvgWaitOrThrow(), normal.getAvgWait(), "Avg wait matches engine");
        near(session.getView().getAvgTurnaroundOrThrow(), normal.getAvgTurnaround(), "Avg TAT matches engine");
        session.close();
    }

    // =========================================================================
    // 3. RR Arrivals-Before-Requeue: t=2 queue order [P2, P3, P4, P1]
    // Dataset: P1(0,4), P2(2,1), P3(2,1), P4(2,1), q=2
    // =========================================================================
    private static void testRoundRobinArrivalsBeforeRequeue(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 3. Round Robin Arrivals-Before-Requeue");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 4, 1),
                new ProcessTask("P2", 2, 1, 1),
                new ProcessTask("P3", 2, 1, 1),
                new ProcessTask("P4", 2, 1, 1)
        );

        CpuRequest req = new CpuRequest("RR", 2, "Lower number = higher priority", tasks);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        // Find frame at t=2
        int idxT2 = -1;
        for (int i = 0; i < trace.getFrameCount(); i++) {
            if (trace.getFrame(i).getTimestamp() == 2) {
                idxT2 = i;
                break;
            }
        }
        require(idxT2 >= 0, "Frame at t=2 exists");
        CpuSimulationFrame fT2 = trace.getFrame(idxT2);
        require("P2".equals(fT2.getRunningProcess()), "P2 is dispatched at t=2");

        // Queue after dispatching P2 must be [P3, P4, P1]
        List<String> readyQueueT2 = trace.getReadyQueueAt(idxT2);
        require(List.of("P3", "P4", "P1").equals(readyQueueT2), "Ready queue after dispatch at t=2 is [P3, P4, P1]");

        // Ordered events at t=2: ARRIVAL P2, P3, P4 -> QUANTUM_EXPIRED P1 -> REQUEUE P1 -> DISPATCH P2
        List<CpuSimulationEvent> events = fT2.getEvents();
        require(events.get(0).type() == CpuSimulationEventType.ARRIVAL && "P2".equals(events.get(0).processName()), "Event 0: ARRIVAL P2");
        require(events.get(1).type() == CpuSimulationEventType.ARRIVAL && "P3".equals(events.get(1).processName()), "Event 1: ARRIVAL P3");
        require(events.get(2).type() == CpuSimulationEventType.ARRIVAL && "P4".equals(events.get(2).processName()), "Event 2: ARRIVAL P4");
        require(events.get(3).type() == CpuSimulationEventType.QUANTUM_EXPIRED && "P1".equals(events.get(3).processName()), "Event 3: QUANTUM_EXPIRED P1");
        require(events.get(4).type() == CpuSimulationEventType.REQUEUE && "P1".equals(events.get(4).processName()), "Event 4: REQUEUE P1");
        require(events.get(5).type() == CpuSimulationEventType.DISPATCH && "P2".equals(events.get(5).processName()), "Event 5: DISPATCH P2");
    }

    // =========================================================================
    // 4. MLFQ Canonical Boost Fixture (UI-valid 4 processes)
    // Dataset: P1(0,10), P2(0,10), P3(5,1), P4(30,1), quanta 4/8/16, boost 5
    // Prefix: P1[0,4], P2[4,5], P2[5,9], P3[9,10]
    // =========================================================================
    private static void testMlfqCanonicalBoostFixture(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 4. MLFQ Canonical Boost Fixture (quanta 4/8/16, boost 5)");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 10, 1),
                new ProcessTask("P2", 0, 10, 1),
                new ProcessTask("P3", 5, 1, 1),
                new ProcessTask("P4", 30, 1, 1)
        );

        CpuRequest req = new CpuRequest("MLFQ", 4, "Lower number = higher priority", tasks, 4, 8, 16, 5);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        // Check Gantt segments prefix
        List<GanttSegment> segments = trace.getResponse().getSegments();
        require(segments.size() >= 4, "At least 4 segments in prefix");
        require("P1".equals(segments.get(0).getName()) && segments.get(0).getStart() == 0 && segments.get(0).getEnd() == 4, "Prefix 0: P1[0,4]");
        require("P2".equals(segments.get(1).getName()) && segments.get(1).getStart() == 4 && segments.get(1).getEnd() == 5, "Prefix 1: P2[4,5]");
        require("P2".equals(segments.get(2).getName()) && segments.get(2).getStart() == 5 && segments.get(2).getEnd() == 9, "Prefix 2: P2[5,9]");
        require("P3".equals(segments.get(3).getName()) && segments.get(3).getStart() == 9 && segments.get(3).getEnd() == 10, "Prefix 3: P3[9,10]");

        // Milestone at t=5 exists in trace despite merged Gantt
        int idxT5 = -1;
        for (int i = 0; i < trace.getFrameCount(); i++) {
            if (trace.getFrame(i).getTimestamp() == 5) {
                idxT5 = i;
                break;
            }
        }
        require(idxT5 >= 0, "Trace milestone at t=5 exists");
        CpuSimulationFrame fT5 = trace.getFrame(idxT5);
        require("P2".equals(fT5.getRunningProcess()), "P2 is running-head at t=5");

        // Verify BOOST event occurs at t=5
        boolean hasBoost = fT5.getEvents().stream().anyMatch(e -> e.type() == CpuSimulationEventType.BOOST);
        require(hasBoost, "BOOST event recorded at t=5");

        // Queues at t=5: P3 arrived in Q0, P1 boosted to Q0. Q0 ready = [P3, P1], Q1 = [], Q2 = []
        List<List<String>> mlfqT5 = trace.getMlfqQueuesAt(idxT5);
        require(List.of("P3", "P1").equals(mlfqT5.get(0)), "Q0 after dispatch at t=5 is [P3, P1]");
        require(mlfqT5.get(1).isEmpty(), "Q1 empty after boost at t=5");
        require(mlfqT5.get(2).isEmpty(), "Q2 empty after boost at t=5");

        // P2 remaining quantum reset to 4 in Q0
        require(trace.getProcessStateAt(idxT5, "P2").remainingQuantum() == 4, "P2 remaining quantum reset to full Q0 quantum 4 upon boost");
    }

    // =========================================================================
    // 5. MLFQ Higher-Queue Preemption: carries Q1 q3
    // Dataset: P1(0,10), P2(3,1), quanta 2/4/8, boost 100
    // =========================================================================
    private static void testMlfqHigherQueuePreemption(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 5. MLFQ Higher-Queue Preemption with Quantum Carry");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 10, 1),
                new ProcessTask("P2", 3, 1, 1)
        );

        CpuRequest req = new CpuRequest("MLFQ", 2, "Lower number = higher priority", tasks, 2, 4, 8, 100);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        // P1 runs Q0[0,2], demoted to Q1 at t=2.
        // P1 runs Q1[2,3] (consumed 1 of 4 quantum, 3 remaining).
        // At t=3: P2 arrives in Q0. Preempts P1.
        int idxT3 = -1;
        for (int i = 0; i < trace.getFrameCount(); i++) {
            if (trace.getFrame(i).getTimestamp() == 3) {
                idxT3 = i;
                break;
            }
        }
        require(idxT3 >= 0, "Frame at t=3 exists");
        CpuSimulationFrame fT3 = trace.getFrame(idxT3);
        require("P2".equals(fT3.getRunningProcess()), "P2 preempts P1 at t=3");

        // P1 placed at head of Q1 with remaining quantum 3 preserved
        List<List<String>> mlfqT3 = trace.getMlfqQueuesAt(idxT3);
        require(List.of("P1").equals(mlfqT3.get(1)), "P1 returned to Q1");
        require(trace.getProcessStateAt(idxT3, "P1").remainingQuantum() == 3, "P1 preserves carried remaining quantum 3 in Q1");

        // P2 completes at t=4. P1 resumes at t=4 with remaining quantum 3
        int idxT4 = -1;
        for (int i = 0; i < trace.getFrameCount(); i++) {
            if (trace.getFrame(i).getTimestamp() == 4) {
                idxT4 = i;
                break;
            }
        }
        require(idxT4 >= 0, "Frame at t=4 exists");
        require("P1".equals(trace.getFrame(idxT4).getRunningProcess()), "P1 resumes at t=4");
        require(trace.getProcessStateAt(idxT4, "P1").remainingQuantum() == 3, "P1 resumes in Q1 with carried quantum 3");
    }

    // =========================================================================
    // 6. MLFQ Q2 Tail Round-Robin Rotation
    // =========================================================================
    private static void testMlfqQ2TailRoundRobin(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 6. MLFQ Q2 Tail Round-Robin Rotation");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 30, 1),
                new ProcessTask("P2", 0, 30, 1)
        );

        CpuRequest req = new CpuRequest("MLFQ", 2, "Lower number = higher priority", tasks, 2, 4, 8, 1000);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        // Both demote to Q2 after consuming Q0(2) + Q1(4) = 6 units each.
        // At t=12, both are in Q2.
        // Find milestone where Q2 quantum expires and rotates:
        boolean q2RequeueObserved = false;
        for (CpuSimulationFrame frame : trace.getFrames()) {
            for (CpuSimulationEvent ev : frame.getEvents()) {
                if (ev.type() == CpuSimulationEventType.REQUEUE &&
                    ev.reason() != null &&
                    "MLFQ_Q2_REQUEUE".equals(ev.reason().getCode())) {
                    q2RequeueObserved = true;
                    break;
                }
            }
        }
        require(q2RequeueObserved, "Q2 tail requeue observed in MLFQ");
    }

    // =========================================================================
    // 7. MLFQ Boost / Completion Collision
    // Process completes at exactly t = boost: must not be boosted or re-admitted
    // =========================================================================
    private static void testMlfqBoostCompletionCollision(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 7. MLFQ Boost / Completion Collision");

        // P1(0,5), P2(0,10), P3(5,1), P4(30,1), quanta 4/8/16, boost 5
        // P1 runs Q0[0,4], demotes to Q1, runs Q1[4,5] and COMPLETES at t=5.
        // Boost occurs at t=5.
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 5, 1),
                new ProcessTask("P2", 5, 10, 1),
                new ProcessTask("P3", 5, 1, 1),
                new ProcessTask("P4", 30, 1, 1)
        );

        CpuRequest req = new CpuRequest("MLFQ", 4, "Lower number = higher priority", tasks, 4, 8, 16, 5);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        CpuSimulationFrame fT5 = findFrameAtTimestamp(trace, 5);
        require(fT5 != null, "Frame at t=5 exists");

        // P1 must be COMPLETED at t=5
        CpuSimulationProcessSnapshot p1AtT5 = trace.getProcessStateAt(fT5.getIndex(), "P1");
        require(p1AtT5.isCompleted(), "P1 is COMPLETED at t=5");
        require(p1AtT5.remainingBurst() == 0, "P1 remaining burst == 0");

        // Completed P1 must NOT be in any ready queue
        List<List<String>> mlfqT5 = trace.getMlfqQueuesAt(fT5.getIndex());
        require(!mlfqT5.get(0).contains("P1"), "Completed P1 not in Q0");
        require(!mlfqT5.get(1).contains("P1"), "Completed P1 not in Q1");
        require(!mlfqT5.get(2).contains("P1"), "Completed P1 not in Q2");
    }

    // =========================================================================
    // 8. Merged RR Quantum Events Preserved in Trace
    // =========================================================================
    private static void testMergedRrQuantumEvents(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 8. Merged RR Quantum Events Preserved in Trace");

        List<ProcessTask> tasks = List.of(new ProcessTask("P1", 0, 6, 1));
        CpuRequest req = new CpuRequest("RR", 2, "Lower number = higher priority", tasks);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        // Segments: P1[0,2], P1[2,4], P1[4,6]
        require(trace.getResponse().getSegments().size() == 3, "RR has 3 Gantt segments P1[0,2], P1[2,4], P1[4,6]");

        // Trace must have milestones at t=0, t=2, t=4, t=6
        require(findFrameAtTimestamp(trace, 2) != null, "Trace milestone at t=2 exists");
        require(findFrameAtTimestamp(trace, 4) != null, "Trace milestone at t=4 exists");
        require(findFrameAtTimestamp(trace, 6) != null, "Trace milestone at t=6 exists");

        boolean qExpiredAtT2 = findFrameAtTimestamp(trace, 2).getEvents().stream()
                .anyMatch(e -> e.type() == CpuSimulationEventType.QUANTUM_EXPIRED);
        boolean qExpiredAtT4 = findFrameAtTimestamp(trace, 4).getEvents().stream()
                .anyMatch(e -> e.type() == CpuSimulationEventType.QUANTUM_EXPIRED);
        require(qExpiredAtT2, "QUANTUM_EXPIRED event preserved at t=2");
        require(qExpiredAtT4, "QUANTUM_EXPIRED event preserved at t=4");
    }

    // =========================================================================
    // 9. Extreme Billion Idle Jumps
    // =========================================================================
    private static void testExtremeBillionIdle(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 9. Extreme Billion Idle Jumps");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 1, 1),
                new ProcessTask("P2", 1_000_000_000, 1, 1)
        );
        CpuRequest req = new CpuRequest("FCFS", 3, "Lower number = higher priority", tasks);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        require(trace.getFrameCount() <= 6, "Extreme billion idle generates <= 6 frames (actual: " + trace.getFrameCount() + ")");
        require(trace.getResponse().getMakespan() == 1_000_000_001, "Makespan matches 1,000,000,001");
    }

    // =========================================================================
    // 10. Bidirectional Replay Determinism: forward -> backward -> forward
    // =========================================================================
    private static void testBidirectionalReplayDeterminism(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 10. Bidirectional Replay Determinism");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 10, 1),
                new ProcessTask("P2", 0, 10, 1),
                new ProcessTask("P3", 5, 1, 1),
                new ProcessTask("P4", 30, 1, 1)
        );
        CpuRequest req = new CpuRequest("MLFQ", 4, "Lower number = higher priority", tasks, 4, 8, 16, 5);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        CpuReplaySession session = new CpuReplaySession(trace);

        // Forward pass 1: record state signatures at each frame milestone
        List<String> signaturesPass1 = new ArrayList<>();
        while (true) {
            signaturesPass1.add(captureViewSignature(session.getView()));
            if (!session.getView().canStepNext()) break;
            session.stepNext();
        }
        require(session.getState() == CpuReplayState.FINISHED, "Replay reached FINISHED on pass 1");

        // Backward pass: step back to Frame 0
        int expectedIndex = signaturesPass1.size() - 1;
        while (session.getView().canStepPrevious()) {
            require(captureViewSignature(session.getView()).equals(signaturesPass1.get(expectedIndex)),
                    "Backward step at index " + expectedIndex + " matches forward signature");
            session.stepPrevious();
            expectedIndex--;
        }
        require(expectedIndex == 0, "Backward step reached Frame 0");
        require(captureViewSignature(session.getView()).equals(signaturesPass1.get(0)), "Frame 0 signature exact match");

        // Forward pass 2: step forward again, assert exact match against pass 1
        for (int i = 0; i < signaturesPass1.size(); i++) {
            require(captureViewSignature(session.getView()).equals(signaturesPass1.get(i)),
                    "Forward step pass 2 at index " + i + " matches pass 1");
            if (session.getView().canStepNext()) {
                session.stepNext();
            }
        }
        session.close();
    }

    private static String captureViewSignature(CpuReplayView view) {
        StringBuilder sb = new StringBuilder();
        sb.append("frame=").append(view.getCurrentFrameIndex())
          .append("|simT=").append(view.getSimulatedTime())
          .append("|running=").append(view.getRunningProcess())
          .append("|readyQ=").append(view.getReadyQueue())
          .append("|mlfq=").append(view.getMlfqQueues());
        for (var p : view.getProcessStates().entrySet()) {
            sb.append("|").append(p.getKey()).append("=").append(p.getValue().status())
              .append(",rem=").append(p.getValue().remainingBurst())
              .append(",q=").append(p.getValue().remainingQuantum());
        }
        return sb.toString();
    }

    private static CpuSimulationFrame findFrameAtTimestamp(CpuSimulationTrace trace, int timestamp) {
        for (CpuSimulationFrame f : trace.getFrames()) {
            if (f.getTimestamp() == timestamp) {
                return f;
            }
        }
        return null;
    }
}
