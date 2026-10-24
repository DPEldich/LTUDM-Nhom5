package com.algorithmstudio;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.cpu.*;

import java.util.*;

/**
 * Focused verification runner for ANIM-CPU-01:
 * - Single scheduling loop validation across all six algorithms (FCFS, SJF, Priority, RR, SRTF, MLFQ)
 * - Trace response identical to normal schedule response across all metrics and Gantt segments
 * - Fixture 1: Non-preemptive arrivals during burst (FCFS, SJF, Priority lower/higher)
 * - Fixture 2: SRTF preemption & strict tie equal remaining retention
 * - Fixture 3: RR quantum end & arrival order before requeue
 * - Fixture 4: MLFQ boost collision & arrival at boost milestone
 * - Fixture 5: MLFQ higher queue preemption with quantum carry & return to front
 * - Fixture 6: Idle periods with large jumps without excess frames
 * - Fixture 7: Single process consecutive quantum slices with preserved events
 * - Fixture 8: Pure engine single process support
 * - Fixture 9: Reason details deep immutability & nested mutation protection
 * - Fixture 10: Snapshot immutability & Run applicability validation
 * - Fixture 11: Sparse queue reconstruction & checkpoint consistency across >= 256 frames
 * - Fixture 12: Trace safety budgets (10k frames, 100k operations, 200k checkpoint cells)
 * - Fixture 13: Bounded thread interruption during recording and checkpoints
 */
public final class CpuSimulationTraceValidationRunner {

    private static int checks = 0;
    private static final double EPS = 1e-9;

    public static void main(String[] args) throws Exception {
        System.out.println("=== STARTING ANIM-CPU-01 TRACE ENGINE VALIDATION ===");

        CpuSchedulingEngine engine = new CpuSchedulingEngine();

        testFixture1NonPreemptiveArrivals(engine);
        testFixture2SrtfPreemptionAndTie(engine);
        testFixture3RoundRobinArrivalsAndRequeue(engine);
        testFixture4MlfqBoostCollision(engine);
        testFixture5MlfqQuantumCarryPreempt(engine);
        testFixture6IdleJumpsAndScale(engine);
        testFixture7MergedSegmentsPreserveEvents(engine);
        testFixture8SingleProcessPureEngine(engine);
        testFixture9ReasonDetailsDeepImmutability();
        testFixture10SnapshotImmutabilityAndRunApplicability();
        testFixture11SparseQueueReconstructionAndCheckpoints(engine);
        testFixture12TraceBudgetsProtection(engine);
        testFixture13ThreadInterruption(engine);
        testFixture14FullEquivalenceAllSixAlgorithms(engine);

        System.out.println("=========================================================");
        System.out.println("  ANIM_CPU_01_PASS checks=" + checks);
        System.out.println("=========================================================");
    }

    private static void require(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("ASSERTION FAILED: " + message);
        }
    }

    // =========================================================================
    // Fixture 1: Non-preemptive Arrivals During Burst
    // P1(0,5), P2(1,2), P3(2,1), P4(3,1)
    // =========================================================================
    private static void testFixture1NonPreemptiveArrivals(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture 1: Non-preemptive arrivals during burst (FCFS, SJF, Priority)");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 5, 2),
                new ProcessTask("P2", 1, 2, 1),
                new ProcessTask("P3", 2, 1, 4),
                new ProcessTask("P4", 3, 1, 3)
        );

        // --- FCFS ---
        CpuRequest fcfsReq = new CpuRequest("FCFS", 3, "Lower number = higher priority", tasks);
        CpuResponse fcfsNormal = engine.schedule(fcfsReq);
        CpuSimulationTrace fcfsTrace = engine.scheduleWithTrace(fcfsReq);

        assertResponsesEqual(fcfsNormal, fcfsTrace.getResponse(), "FCFS Equivalence");
        require(fcfsTrace.getFrameCount() == 9, "FCFS frame count == 9 (frame0 + t0 + t1 + t2 + t3 + t5 + t7 + t8 + t9)");

        // Frame 0: t=0, pre-arrival
        CpuSimulationFrame f0 = fcfsTrace.getFrame(0);
        require(f0.getTimestamp() == 0, "F0 t=0");
        require(f0.isIdle(), "F0 idle");
        require(f0.getEvents().get(0).type() == CpuSimulationEventType.INITIALIZE, "F0 INITIALIZE");
        require(fcfsTrace.getReadyQueueAt(0).isEmpty(), "F0 ready empty");

        // Frame 1: t=0, admission P1, dispatch P1
        CpuSimulationFrame f1 = fcfsTrace.getFrame(1);
        require(f1.getTimestamp() == 0, "F1 t=0");
        require("P1".equals(f1.getRunningProcess()), "F1 running P1");
        require(f1.getEvents().size() == 2, "F1 2 events (ARRIVAL, DISPATCH)");
        require(fcfsTrace.getReadyQueueAt(1).isEmpty(), "F1 ready empty after dispatch");

        // Frame 2: t=1, arrival P2 during P1's burst
        CpuSimulationFrame f2 = fcfsTrace.getFrame(2);
        require(f2.getTimestamp() == 1, "F2 t=1");
        require("P1".equals(f2.getRunningProcess()), "F2 P1 still running");
        require(f2.getEvents().get(0).type() == CpuSimulationEventType.ARRIVAL, "F2 ARRIVAL P2");
        require(f2.getEvents().get(1).type() == CpuSimulationEventType.RETAIN, "F2 RETAIN P1");
        require("NON_PREEMPTIVE_RETAIN".equals(f2.getEvents().get(1).reason().getCode()), "F2 non-preemptive retain reason code");
        require(List.of("P2").equals(fcfsTrace.getReadyQueueAt(2)), "F2 ready [P2]");
        require(fcfsTrace.getProcessStateAt(2, "P1").remainingBurst() == 4, "F2 P1 remaining=4");

        // Frame 3: t=2, arrival P3
        CpuSimulationFrame f3 = fcfsTrace.getFrame(3);
        require(f3.getTimestamp() == 2, "F3 t=2");
        require(List.of("P2", "P3").equals(fcfsTrace.getReadyQueueAt(3)), "F3 ready [P2, P3]");

        // Frame 4: t=3, arrival P4
        CpuSimulationFrame f4 = fcfsTrace.getFrame(4);
        require(f4.getTimestamp() == 3, "F4 t=3");
        require(List.of("P2", "P3", "P4").equals(fcfsTrace.getReadyQueueAt(4)), "F4 ready [P2, P3, P4]");

        // Frame 5: t=5, P1 completes, P2 dispatched
        CpuSimulationFrame f5 = fcfsTrace.getFrame(5);
        require(f5.getTimestamp() == 5, "F5 t=5");
        require("P2".equals(f5.getRunningProcess()), "F5 running P2");
        require(fcfsTrace.getProcessStateAt(5, "P1").isCompleted(), "F5 P1 completed");
        require(List.of("P3", "P4").equals(fcfsTrace.getReadyQueueAt(5)), "F5 ready [P3, P4]");

        // --- SJF ---
        CpuRequest sjfReq = new CpuRequest("SJF", 3, "Lower number = higher priority", tasks);
        CpuResponse sjfNormal = engine.schedule(sjfReq);
        CpuSimulationTrace sjfTrace = engine.scheduleWithTrace(sjfReq);

        assertResponsesEqual(sjfNormal, sjfTrace.getResponse(), "SJF Equivalence");
        // At t=5, SJF ready pool has P2(burst=2), P3(burst=1), P4(burst=1).
        // Tie between P3(arr=2) and P4(arr=3) broken by earlier arrival -> P3 chosen!
        CpuSimulationFrame sjfF5 = sjfTrace.getFrame(5);
        require("P3".equals(sjfF5.getRunningProcess()), "SJF t=5 dispatches P3 (burst 1, arrival 2)");
        require(sjfF5.getEvents().get(1).reason().getDetails().containsKey("tieBroken"), "SJF tieBroken recorded");
        require(Boolean.TRUE.equals(sjfF5.getEvents().get(1).reason().getDetails().get("tieBroken")), "SJF tieBroken == true");

        // --- Priority (Lower = higher) ---
        CpuRequest prioLowerReq = new CpuRequest("Priority", 3, "Lower number = higher priority", tasks);
        CpuResponse prioLowerNormal = engine.schedule(prioLowerReq);
        CpuSimulationTrace prioLowerTrace = engine.scheduleWithTrace(prioLowerReq);
        assertResponsesEqual(prioLowerNormal, prioLowerTrace.getResponse(), "Priority Lower Equivalence");

        // At t=5, ready has P2(prio=1), P4(prio=3), P3(prio=4) -> P2 chosen!
        require("P2".equals(prioLowerTrace.getFrame(5).getRunningProcess()), "Priority Lower t=5 dispatches P2 (prio 1)");

        // --- Priority (Higher = higher) ---
        CpuRequest prioHigherReq = new CpuRequest("Priority", 3, "Higher number = higher priority", tasks);
        CpuResponse prioHigherNormal = engine.schedule(prioHigherReq);
        CpuSimulationTrace prioHigherTrace = engine.scheduleWithTrace(prioHigherReq);
        assertResponsesEqual(prioHigherNormal, prioHigherTrace.getResponse(), "Priority Higher Equivalence");

        // At t=5, ready has P3(prio=4), P4(prio=3), P2(prio=1) -> P3 chosen!
        require("P3".equals(prioHigherTrace.getFrame(5).getRunningProcess()), "Priority Higher t=5 dispatches P3 (prio 4)");
    }

    // =========================================================================
    // Fixture 2: SRTF Preemption & Strict Tie Equal Remaining Retention
    // P1(0,8), P2(1,4), P3(2,2), P4(3,1)
    // =========================================================================
    private static void testFixture2SrtfPreemptionAndTie(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture 2: SRTF preemption & strict tie equal remaining retention");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 8, 2),
                new ProcessTask("P2", 1, 4, 1),
                new ProcessTask("P3", 2, 2, 4),
                new ProcessTask("P4", 3, 1, 3)
        );

        CpuRequest req = new CpuRequest("SRTF", 3, "Lower number = higher priority", tasks);
        CpuResponse normal = engine.schedule(req);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        assertResponsesEqual(normal, trace.getResponse(), "SRTF Equivalence");

        // Hand-calculated expected timeline:
        // P1[0,1], P2[1,2], P3[2,4], P4[4,5], P2[5,8], P1[8,15]
        // CT: P1=15, P2=8, P3=4, P4=5
        // WT: P1=7, P2=3, P3=0, P4=1
        // RT: P1=0, P2=0, P3=0, P4=1
        require(normal.getMakespan() == 15, "SRTF makespan == 15");
        require(Math.abs(normal.getAvgWait() - 2.75) < EPS, "SRTF Avg WT == 2.75");
        require(Math.abs(normal.getAvgTurnaround() - 6.50) < EPS, "SRTF Avg TAT == 6.50");

        // Frame at t=3: P3 running (rem=1). P4 arrives (burst=1, rem=1).
        // P4 remaining == P3 remaining -> NO preemption! P3 retained!
        CpuSimulationFrame fT3 = null;
        for (CpuSimulationFrame f : trace.getFrames()) {
            if (f.getTimestamp() == 3) {
                fT3 = f;
                break;
            }
        }
        require(fT3 != null, "Frame at t=3 exists");
        require("P3".equals(fT3.getRunningProcess()), "P3 retained at t=3");
        boolean equalRetainFound = false;
        for (CpuSimulationEvent ev : fT3.getEvents()) {
            if ("SRTF_EQUAL_RETAIN".equals(ev.reason().getCode())) {
                equalRetainFound = true;
                break;
            }
        }
        require(equalRetainFound, "SRTF_EQUAL_RETAIN event present at t=3");
    }

    // =========================================================================
    // Fixture 3: Round Robin Quantum End & Arrival Order Before Requeue
    // P1(0,4), P2(2,1), P3(2,1), P4(2,1), q=2
    // =========================================================================
    private static void testFixture3RoundRobinArrivalsAndRequeue(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture 3: RR quantum end & arrival order before requeue");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 4, 1),
                new ProcessTask("P2", 2, 1, 1),
                new ProcessTask("P3", 2, 1, 1),
                new ProcessTask("P4", 2, 1, 1)
        );

        CpuRequest req = new CpuRequest("RR", 2, "Lower number = higher priority", tasks);
        CpuResponse normal = engine.schedule(req);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        assertResponsesEqual(normal, trace.getResponse(), "RR Equivalence");

        // Timeline: P1[0,2], P2[2,3], P3[3,4], P4[4,5], P1[5,7]
        // At t=2: P1 quantum expires. P2, P3, P4 arrive in input order.
        // Queue before dispatch of P2: [P2, P3, P4, P1]
        // Queue after dispatch of P2: [P3, P4, P1]
        CpuSimulationFrame fT2 = null;
        int frameIndexT2 = -1;
        for (int i = 0; i < trace.getFrameCount(); i++) {
            if (trace.getFrame(i).getTimestamp() == 2) {
                fT2 = trace.getFrame(i);
                frameIndexT2 = i;
                break;
            }
        }
        require(fT2 != null, "Frame at t=2 exists");
        require("P2".equals(fT2.getRunningProcess()), "Running process at t=2 is P2");
        List<String> readyQueueT2 = trace.getReadyQueueAt(frameIndexT2);
        require(List.of("P3", "P4", "P1").equals(readyQueueT2), "Ready queue after dispatch at t=2 is [P3, P4, P1]");

        // Verify events order at t=2: ARRIVAL P2, P3, P4 -> QUANTUM_EXPIRED P1 -> REQUEUE P1 -> DISPATCH P2
        List<CpuSimulationEvent> eventsT2 = fT2.getEvents();
        require(eventsT2.size() >= 5, "Events at t=2 count >= 5");
        require(eventsT2.get(0).type() == CpuSimulationEventType.ARRIVAL && "P2".equals(eventsT2.get(0).processName()), "First event ARRIVAL P2");
        require(eventsT2.get(1).type() == CpuSimulationEventType.ARRIVAL && "P3".equals(eventsT2.get(1).processName()), "Second event ARRIVAL P3");
        require(eventsT2.get(2).type() == CpuSimulationEventType.ARRIVAL && "P4".equals(eventsT2.get(2).processName()), "Third event ARRIVAL P4");
        require(eventsT2.get(3).type() == CpuSimulationEventType.QUANTUM_EXPIRED && "P1".equals(eventsT2.get(3).processName()), "Fourth event QUANTUM_EXPIRED P1");
        require(eventsT2.get(4).type() == CpuSimulationEventType.REQUEUE && "P1".equals(eventsT2.get(4).processName()), "Fifth event REQUEUE P1");
        require(eventsT2.get(5).type() == CpuSimulationEventType.DISPATCH && "P2".equals(eventsT2.get(5).processName()), "Sixth event DISPATCH P2");

        // Verify direct RR contract: full quantum on dispatch, decrement at intermediate arrival, completion before arrival
        CpuRequest directReq = new CpuRequest("RR", 2, "Lower number = higher priority",
                List.of(new ProcessTask("R1", 0, 4, 1), new ProcessTask("R2", 1, 1, 1),
                        new ProcessTask("R3", 3, 1, 1), new ProcessTask("R4", 9, 1, 1)));
        CpuSimulationTrace directTrace = engine.scheduleWithTrace(directReq);
        require(directTrace.getProcessStateAt(1, "R1").remainingQuantum() == 2, "RR dispatch records full allocated quantum 2");

        for (CpuSimulationFrame frame : directTrace.getFrames()) {
            if (frame.getTimestamp() == 1) {
                require(directTrace.getProcessStateAt(frame.getIndex(), "R1").remainingQuantum() == 1, "RR quantum decrements to 1 at intermediate arrival");
                boolean hasRetain = frame.getEvents().stream().anyMatch(e -> e.type() == CpuSimulationEventType.RETAIN && "RR_RETAIN".equals(e.reason().getCode()));
                require(hasRetain, "RR mid-quantum arrival emits RR_RETAIN event");
            }
            int compIdx = -1, arrIdx = -1;
            for (int e = 0; e < frame.getEvents().size(); e++) {
                if (frame.getEvents().get(e).type() == CpuSimulationEventType.COMPLETE) compIdx = e;
                if (frame.getEvents().get(e).type() == CpuSimulationEventType.ARRIVAL && arrIdx < 0) arrIdx = e;
            }
            if (compIdx >= 0 && arrIdx >= 0) {
                require(compIdx < arrIdx, "Completion event strictly precedes same-time arrival in RR");
            }
        }
    }

    // =========================================================================
    // Fixture 4: MLFQ Boost Collision & Arrival at Boost Milestone
    // P1(0,10), P2(0,10), P3(5,1), quanta 4/8/16, boost 5
    // =========================================================================
    private static void testFixture4MlfqBoostCollision(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture 4: MLFQ boost collision & arrival at boost milestone");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 10, 1),
                new ProcessTask("P2", 0, 10, 1),
                new ProcessTask("P3", 5, 1, 1)
        );

        CpuRequest req = new CpuRequest("MLFQ", 4, "Lower number = higher priority", tasks, 4, 8, 16, 5);
        CpuResponse normal = engine.schedule(req);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        assertResponsesEqual(normal, trace.getResponse(), "MLFQ Boost Collision Equivalence");

        // Hand trace:
        // P1[0,4] in Q0 -> demoted to Q1
        // P2[4,5] in Q0 (runs 1 unit, remaining quantum 3, nominalEnd 8, but boost at 5)
        // At t=5: P3 arrives at t=5. Boost milestone 5 occurs.
        // Q0 after boost: P2 (running level 0, quantum reset to 4), P3 (new arrival), P1 (boosted from Q1)
        // P2 continues running [5, 9]!
        // At t=9: P2 demoted to Q1. P3 runs [9, 10] and completes.
        CpuSimulationFrame fT5 = null;
        int idxT5 = -1;
        for (int i = 0; i < trace.getFrameCount(); i++) {
            if (trace.getFrame(i).getTimestamp() == 5) {
                fT5 = trace.getFrame(i);
                idxT5 = i;
                break;
            }
        }
        require(fT5 != null, "Frame at t=5 exists");
        require("P2".equals(fT5.getRunningProcess()), "Running process at t=5 is P2");

        List<List<String>> mlfqT5 = trace.getMlfqQueuesAt(idxT5);
        require(List.of("P3", "P1").equals(mlfqT5.get(0)), "Q0 after dispatch at t=5 is [P3, P1]");
        require(mlfqT5.get(1).isEmpty(), "Q1 empty after boost");
        require(mlfqT5.get(2).isEmpty(), "Q2 empty after boost");

        // Verify BOOST event recorded
        boolean boostFound = false;
        for (CpuSimulationEvent ev : fT5.getEvents()) {
            if (ev.type() == CpuSimulationEventType.BOOST) {
                boostFound = true;
                break;
            }
        }
        require(boostFound, "BOOST event found at t=5");
    }

    // =========================================================================
    // Fixture 5: MLFQ Higher Queue Preemption with Quantum Carry & Return to Front
    // P1(0,10), P2(3,1), Q2/Q4/Q8, boost 100
    // =========================================================================
    private static void testFixture5MlfqQuantumCarryPreempt(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture 5: MLFQ higher queue preemption with quantum carry");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 10, 1),
                new ProcessTask("P2", 3, 1, 1)
        );

        CpuRequest req = new CpuRequest("MLFQ", 2, "Lower number = higher priority", tasks, 2, 4, 8, 100);
        CpuResponse normal = engine.schedule(req);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        assertResponsesEqual(normal, trace.getResponse(), "MLFQ Preempt Carry Equivalence");

        // P1 runs Q0[0,2], demoted to Q1 (quantum 4)
        // P1 runs Q1[2,3] (1 unit, remaining quantum 3)
        // At t=3: P2 arrives in Q0. P1 preempted, quantum carry 3, returned to FRONT of Q1!
        // P2 runs Q0[3,4] and completes at 4.
        // At t=4: P1 resumes from front of Q1 with remaining quantum 3, runs [4, 7]!
        CpuSimulationFrame fT3 = null;
        int idxT3 = -1;
        for (int i = 0; i < trace.getFrameCount(); i++) {
            if (trace.getFrame(i).getTimestamp() == 3) {
                fT3 = trace.getFrame(i);
                idxT3 = i;
                break;
            }
        }
        require(fT3 != null, "Frame at t=3 exists");
        require("P2".equals(fT3.getRunningProcess()), "P2 dispatched at t=3");

        List<List<String>> mlfqT3 = trace.getMlfqQueuesAt(idxT3);
        require(List.of("P1").equals(mlfqT3.get(1)), "P1 returned to FRONT of Q1 at t=3");
        require(trace.getProcessStateAt(idxT3, "P1").remainingQuantum() == 3, "P1 quantum carry == 3");

        // Frame at t=4: P2 completes, P1 resumed from Q1 with quantum 3
        CpuSimulationFrame fT4 = null;
        int idxT4 = -1;
        for (int i = 0; i < trace.getFrameCount(); i++) {
            if (trace.getFrame(i).getTimestamp() == 4) {
                fT4 = trace.getFrame(i);
                idxT4 = i;
                break;
            }
        }
        require(fT4 != null, "Frame at t=4 exists");
        require("P1".equals(fT4.getRunningProcess()), "P1 resumed at t=4");
        require(trace.getProcessStateAt(idxT4, "P1").remainingQuantum() == 3, "P1 quantum still 3 upon dispatch");
    }

    // =========================================================================
    // Fixture 6: Idle Periods and Scale Jump
    // =========================================================================
    private static void testFixture6IdleJumpsAndScale(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture 6: Idle periods with large jumps without excess frames");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 1, 1),
                new ProcessTask("P2", 1000, 1, 1),
                new ProcessTask("P3", 50000, 1, 1)
        );

        CpuRequest req = new CpuRequest("FCFS", 3, "Lower number = higher priority", tasks);
        CpuResponse normal = engine.schedule(req);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        assertResponsesEqual(normal, trace.getResponse(), "Idle Jump FCFS Equivalence");
        require(normal.getMakespan() == 50001, "Makespan == 50001");
        require(trace.getFrameCount() <= 12, "Frame count is compact (<= 12 frames), not 50000 frames!");
    }

    // =========================================================================
    // Fixture 7: Single Process Consecutive Quantum Slices Preserves Events
    // =========================================================================
    private static void testFixture7MergedSegmentsPreserveEvents(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture 7: Single process consecutive quantum slices preserve events");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 6, 1)
        );

        CpuRequest req = new CpuRequest("RR", 2, "Lower number = higher priority", tasks);
        CpuResponse normal = engine.schedule(req);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        assertResponsesEqual(normal, trace.getResponse(), "RR Single Process Equivalence");

        // Segments: P1[0,2], P1[2,4], P1[4,6]
        require(normal.getSegments().size() == 3, "3 Gantt segments");
        // Verify QUANTUM_EXPIRED events at t=2 and t=4
        boolean expiredAt2 = false;
        boolean expiredAt4 = false;
        for (CpuSimulationFrame f : trace.getFrames()) {
            if (f.getTimestamp() == 2) {
                for (CpuSimulationEvent ev : f.getEvents()) {
                    if (ev.type() == CpuSimulationEventType.QUANTUM_EXPIRED) expiredAt2 = true;
                }
            }
            if (f.getTimestamp() == 4) {
                for (CpuSimulationEvent ev : f.getEvents()) {
                    if (ev.type() == CpuSimulationEventType.QUANTUM_EXPIRED) expiredAt4 = true;
                }
            }
        }
        require(expiredAt2, "QUANTUM_EXPIRED event preserved at t=2");
        require(expiredAt4, "QUANTUM_EXPIRED event preserved at t=4");
    }

    // =========================================================================
    // Fixture 8: Pure Engine Single Process Support
    // =========================================================================
    private static void testFixture8SingleProcessPureEngine(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture 8: Pure engine single process support across all six algorithms");

        List<ProcessTask> tasks = List.of(new ProcessTask("P1", 0, 5, 1));
        List<String> algs = List.of("FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ");

        for (String alg : algs) {
            CpuRequest req = new CpuRequest(alg, 2, "Lower number = higher priority", tasks, 2, 4, 8, 20);
            CpuResponse normal = engine.schedule(req);
            CpuSimulationTrace trace = engine.scheduleWithTrace(req);
            assertResponsesEqual(normal, trace.getResponse(), alg + " Single Process Equivalence");
            require(trace.getFrameCount() >= 2, alg + " frame count >= 2");
        }
    }

    // =========================================================================
    // Fixture 9: Reason Details Deep Immutability & Nested Mutation Protection
    // =========================================================================
    private static void testFixture9ReasonDetailsDeepImmutability() {
        System.out.println("--> Testing Fixture 9: Reason details deep immutability & nested mutation protection");

        Map<String, Object> inputMap = new LinkedHashMap<>();
        List<String> innerList = new ArrayList<>(List.of("val1", "val2"));
        inputMap.put("listKey", innerList);
        Map<String, Object> innerMap = new LinkedHashMap<>();
        innerMap.put("subKey", "subVal");
        inputMap.put("mapKey", innerMap);

        CpuSimulationReason reason = new CpuSimulationReason(
                "CUSTOM_REASON",
                "P1",
                null,
                0,
                5,
                2,
                1,
                "Test description",
                inputMap
        );

        // Mutate original outer map
        inputMap.put("newKey", "injected");
        require(!reason.getDetails().containsKey("newKey"), "External map mutation does not affect details");

        // Mutate original inner list
        innerList.add("injectedList");
        @SuppressWarnings("unchecked")
        List<String> detailsList = (List<String>) reason.getDetails().get("listKey");
        require(detailsList.size() == 2, "External inner list mutation does not affect details list");

        // Mutate original inner map
        innerMap.put("injectedSubKey", "injectedSubVal");
        @SuppressWarnings("unchecked")
        Map<String, Object> detailsSubMap = (Map<String, Object>) reason.getDetails().get("mapKey");
        require(!detailsSubMap.containsKey("injectedSubKey"), "External inner map mutation does not affect details submap");

        // Attempt direct modification of returned details
        try {
            reason.getDetails().put("direct", "fail");
            require(false, "Direct modification of getDetails() must throw UnsupportedOperationException");
        } catch (UnsupportedOperationException expected) {
            checks++;
        }

        // Attempt direct modification of returned nested list
        try {
            detailsList.add("fail");
            require(false, "Direct modification of details nested list must throw UnsupportedOperationException");
        } catch (UnsupportedOperationException expected) {
            checks++;
        }

        // Attempt direct modification of returned nested map
        try {
            detailsSubMap.put("fail", "fail");
            require(false, "Direct modification of details nested map must throw UnsupportedOperationException");
        } catch (UnsupportedOperationException expected) {
            checks++;
        }

        // Verify mutable Number handling: AtomicInteger frozen to immutable scalar
        var mutableNum = new java.util.concurrent.atomic.AtomicInteger(42);
        CpuSimulationReason numReason = new CpuSimulationReason(
                "NUM_TEST", "P1", null, 0, 5, 2, 1, "Num test",
                Map.of("counter", mutableNum)
        );
        mutableNum.set(999);
        require(Integer.valueOf(42).equals(numReason.getDetails().get("counter")), "AtomicInteger frozen to immutable scalar value 42");

        // Verify unsupported mutable Number subclass rejection
        class CustomMutableNumber extends Number {
            private int val = 10;
            @Override public int intValue() { return val; }
            @Override public long longValue() { return val; }
            @Override public float floatValue() { return val; }
            @Override public double doubleValue() { return val; }
        }
        try {
            new CpuSimulationReason(
                    "CUSTOM_NUM", "P1", null, 0, 5, 2, 1, "Custom num",
                    Map.of("custom", new CustomMutableNumber())
            );
            require(false, "Unsupported mutable Number subclass must throw IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            checks++;
        }
    }

    // =========================================================================
    // Fixture 10: Snapshot Immutability & Run Applicability Validation
    // =========================================================================
    private static void testFixture10SnapshotImmutabilityAndRunApplicability() {
        System.out.println("--> Testing Fixture 10: Snapshot immutability & Run applicability validation");

        List<ProcessTask> tasks = new ArrayList<>(List.of(
                new ProcessTask("P1", 0, 5, 2),
                new ProcessTask("P2", 1, 3, 1)
        ));

        CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.fromProcesses(
                tasks, "FCFS", -1, "InvalidMode", -5, 0, 0, -10
        );

        // FCFS Run applicability: does not fail on unneeded MLFQ/quantum/priorityMode
        require("FCFS".equals(snapshot.getAlgorithm()), "FCFS snapshot accepted with invalid unused params");

        // Mutate external list
        tasks.add(new ProcessTask("P3", 2, 1, 1));
        require(snapshot.getProcessCount() == 2, "External task list mutation does not alter snapshot");

        // Mutate returned list
        List<ProcessTask> returnedTasks = snapshot.getProcesses();
        returnedTasks.get(0).setBurst(999);
        require(snapshot.getSnapshotProcesses().get(0).burst() == 5, "Mutation of getProcesses() does not alter snapshot");

        // RR requires quantum > 0
        try {
            CpuSimulationSnapshot.fromProcesses(tasks, "RR", 0, null, 2, 4, 8, 20);
            require(false, "RR with quantum 0 must throw CpuSimulationException");
        } catch (CpuSimulationException expected) {
            checks++;
        }

        // Priority requires valid mode
        try {
            CpuSimulationSnapshot.fromProcesses(tasks, "Priority", 3, "Bogus", 2, 4, 8, 20);
            require(false, "Priority with bogus mode must throw CpuSimulationException");
        } catch (CpuSimulationException expected) {
            checks++;
        }

        // MLFQ requires all positive
        try {
            CpuSimulationSnapshot.fromProcesses(tasks, "MLFQ", 3, null, 2, 0, 8, 20);
            require(false, "MLFQ with Q1=0 must throw CpuSimulationException");
        } catch (CpuSimulationException expected) {
            checks++;
        }
    }

    // =========================================================================
    // Fixture 11: Sparse Queue Reconstruction & Checkpoint Consistency Across >= 256 Frames
    // =========================================================================
    private static void testFixture11SparseQueueReconstructionAndCheckpoints(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture 11: Sparse queue reconstruction & checkpoints across >= 256 frames");

        // Generate a scenario with many short round robin slices to exceed 256 frames
        List<ProcessTask> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(new ProcessTask("P" + (i + 1), i, 30, 1));
        }

        CpuRequest req = new CpuRequest("RR", 1, "Lower number = higher priority", tasks);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        require(trace.getFrameCount() >= 300, "Frame count >= 300 (actual: " + trace.getFrameCount() + ")");
        require(trace.getCheckpointCount() >= 3, "Checkpoint count >= 3 (checkpoints at 0, 128, 256)");

        // Verify Checkpoint 0, 1, 2 frame indices
        require(trace.getCheckpoints().get(0).getFrameIndex() == 0, "CP0 at frame 0");
        require(trace.getCheckpoints().get(1).getFrameIndex() == 128, "CP1 at frame 128");
        require(trace.getCheckpoints().get(2).getFrameIndex() == 256, "CP2 at frame 256");

        // Verify Checkpoint cell count calculation includes process state + running + queue membership
        CpuSimulationCheckpoint cp1 = trace.getCheckpoints().get(1);
        int expectedCells = cp1.getProcessSnapshots().size()
                + (cp1.getRunningProcess() != null ? 1 : 0)
                + cp1.getReadyQueue().size()
                + cp1.getMlfqQueues().stream().mapToInt(List::size).sum();
        require(cp1.getCellCount() == expectedCells, "Checkpoint cell count matches exact sum");
        require(trace.getTotalCheckpointCells() > 0, "Total checkpoint cells charged > 0");

        // Verify deterministic queue and state reconstruction across checkpoint boundaries
        for (int testFrame : List.of(50, 127, 128, 129, 200, 255, 256, 257)) {
            Map<String, CpuSimulationProcessSnapshot> states = trace.getProcessStatesAt(testFrame);
            require(states.size() == 20, "Reconstructed states at frame " + testFrame + " has 20 processes");
            List<String> queue = trace.getReadyQueueAt(testFrame);
            require(queue != null, "Reconstructed queue at frame " + testFrame + " is non-null");

            // Frame invariants: running is not in ready queue
            String running = trace.getFrame(testFrame).getRunningProcess();
            if (running != null) {
                require(!queue.contains(running), "Running process " + running + " not in ready queue at frame " + testFrame);
            }
        }
    }

    // =========================================================================
    // Fixture 12: Trace Safety Budgets Protection
    // =========================================================================
    private static void testFixture12TraceBudgetsProtection(CpuSchedulingEngine engine) {
        System.out.println("--> Testing Fixture 12: Trace safety budgets (10k frames, 100k operations, 200k checkpoint cells)");

        // Verify budget constants
        require(CpuTraceRecorder.MAX_FRAMES == 10_000, "MAX_FRAMES == 10000");
        require(CpuTraceRecorder.MAX_OPERATIONS == 100_000, "MAX_OPERATIONS == 100000");
        require(CpuTraceRecorder.MAX_CHECKPOINT_CELLS == 200_000, "MAX_CHECKPOINT_CELLS == 200000");
        require(CpuTraceRecorder.MAX_REASON_CHARACTERS == 4_000_000L, "MAX_REASON_CHARACTERS == 4000000");

        // Test normal run is completely unaffected by trace budget limits
        List<ProcessTask> tasks = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            tasks.add(new ProcessTask("P" + i, 0, 20, 1));
        }

        CpuRequest req = new CpuRequest("RR", 1, "Lower number = higher priority", tasks);
        // Normal schedule executes 1,000 segments (within MAX_SEGMENTS=2000)
        try {
            CpuResponse res = engine.schedule(req);
            require(res != null && res.getMakespan() == 1000, "Normal schedule succeeds (makespan 1000)");
        } catch (Exception ex) {
            require(false, "Normal schedule should succeed: " + ex.getMessage());
        }

        // Test trace budget overflow: create workload where trace operations exceed 100,000
        // e.g. MLFQ with many processes and frequent boosts that exceed 100,000 operations
        List<ProcessTask> largeTasks = new ArrayList<>();
        for (int i = 0; i < 800; i++) {
            largeTasks.add(new ProcessTask("P" + i, 0, 50, 1));
        }
        // Quantum 1, boost 2 -> each boost touches 800 processes, easily exceeding 100,000 operations
        CpuRequest overflowReq = new CpuRequest("MLFQ", 1, "Lower number = higher priority", largeTasks, 1, 1, 1, 2);
        try {
            engine.scheduleWithTrace(overflowReq);
            require(false, "Trace exceeding 100,000 operations must throw CpuSimulationException");
        } catch (CpuSimulationException expected) {
            checks++;
            require(expected.getMessage().contains("ngân sách"), "Exception message mentions ngân sách");
        } catch (Exception unexpected) {
            require(false, "Expected CpuSimulationException but received: " + unexpected.getClass().getName());
        }

        // Test pending operations budget enforced before frame commit
        CpuSimulationSnapshot snap = CpuSimulationSnapshot.fromRequest(new CpuRequest("FCFS", 1, null, List.of(new ProcessTask("P1", 0, 1, 1))));
        CpuTraceRecorder testRec = new CpuTraceRecorder(snap);
        try {
            testRec.initFrame0(List.of(new ProcessWorkingState(new ProcessTask("P1", 0, 1, 1), 0)));
            boolean pendingBounded = false;
            for (int i = 0; i <= CpuTraceRecorder.MAX_OPERATIONS; i++) {
                try {
                    testRec.addEvent(new CpuSimulationEvent(0, CpuSimulationEventType.ARRIVAL, "P1", CpuSimulationReason.arrival("P1", 0, 1, 1, -1)));
                } catch (CpuSimulationException ex) {
                    pendingBounded = true;
                    break;
                }
            }
            require(pendingBounded, "Pending event budget enforced before frame commit");
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }

        // Test reason characters budget overflow with long process names
        var longNameReq = new CpuRequest("RR", 1, "Lower number = higher priority", List.of(
                new ProcessTask("A".repeat(60_000), 0, 64, 1),
                new ProcessTask("B", 100, 1, 1),
                new ProcessTask("C", 101, 1, 1),
                new ProcessTask("D", 102, 1, 1)));
        try {
            CpuResponse normal = engine.schedule(longNameReq);
            require(normal.getMakespan() == 103, "Normal schedule succeeds on long names");
        } catch (Exception ex) {
            require(false, "Normal schedule must accept long names: " + ex.getMessage());
        }
        try {
            engine.scheduleWithTrace(longNameReq);
            require(false, "Trace exceeding 4,000,000 reason characters must throw CpuSimulationException");
        } catch (CpuSimulationException expected) {
            checks++;
            require(expected.getMessage().contains("ngân sách"), "Exception message mentions ngân sách");
        } catch (Exception unexpected) {
            require(false, "Expected CpuSimulationException but received: " + unexpected.getClass().getName());
        }
    }

    // =========================================================================
    // Fixture 13: Bounded Thread Interruption
    // =========================================================================
    private static void testFixture13ThreadInterruption(CpuSchedulingEngine engine) {
        System.out.println("--> Testing Fixture 13: Bounded thread interruption during recording");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 100, 1),
                new ProcessTask("P2", 0, 100, 1)
        );
        CpuRequest req = new CpuRequest("RR", 1, "Lower number = higher priority", tasks);

        // Pre-interrupt thread
        Thread.currentThread().interrupt();
        try {
            engine.scheduleWithTrace(req);
            require(false, "Must throw InterruptedException when interrupted");
        } catch (InterruptedException expected) {
            checks++;
        } catch (Exception other) {
            require(false, "Expected InterruptedException but received: " + other.getClass().getName());
        } finally {
            Thread.interrupted(); // Clear interrupted status
        }
    }

    // =========================================================================
    // Fixture 14: Full Equivalence Across All Six Algorithms
    // =========================================================================
    private static void testFixture14FullEquivalenceAllSixAlgorithms(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture 14: Full equivalence across all six algorithms (Fixture A dataset)");

        List<ProcessTask> fixtureA = List.of(
                new ProcessTask("P1", 0, 8, 2),
                new ProcessTask("P2", 1, 4, 1),
                new ProcessTask("P3", 2, 2, 4),
                new ProcessTask("P4", 3, 1, 3)
        );

        List<String> algs = List.of("FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ");

        for (String alg : algs) {
            CpuRequest req = new CpuRequest(alg, 3, "Lower number = higher priority", fixtureA, 2, 4, 8, 20);
            CpuResponse normal = engine.schedule(req);
            CpuSimulationTrace trace = engine.scheduleWithTrace(req);

            assertResponsesEqual(normal, trace.getResponse(), "Fixture A " + alg + " Equivalence");
            require(trace.getFrameCount() > 0, alg + " has positive frame count");
            require(trace.getTotalOperations() > 0, alg + " has positive operations count");
            require(trace.getTotalCheckpointCells() > 0, alg + " has positive checkpoint cells count");
        }
    }

    // =========================================================================
    // Helper: Verify identical Gantt segments and Metrics
    // =========================================================================
    private static void assertResponsesEqual(CpuResponse expected, CpuResponse actual, String label) {
        require(expected.getAlgorithm().equals(actual.getAlgorithm()), label + " Algorithm matches");
        require(expected.getQuantum() == actual.getQuantum(), label + " Quantum matches");
        require(expected.getMakespan() == actual.getMakespan(), label + " Makespan matches");
        require(Math.abs(expected.getThroughput() - actual.getThroughput()) < EPS, label + " Throughput matches");
        require(Math.abs(expected.getAvgWait() - actual.getAvgWait()) < EPS, label + " AvgWait matches");
        require(Math.abs(expected.getAvgCompletion() - actual.getAvgCompletion()) < EPS, label + " AvgCompletion matches");
        require(Math.abs(expected.getAvgTurnaround() - actual.getAvgTurnaround()) < EPS, label + " AvgTurnaround matches");
        require(Math.abs(expected.getAvgResponse() - actual.getAvgResponse()) < EPS, label + " AvgResponse matches");

        // Gantt segments
        require(expected.getSegments().size() == actual.getSegments().size(), label + " Segment count matches");
        for (int i = 0; i < expected.getSegments().size(); i++) {
            GanttSegment sExp = expected.getSegments().get(i);
            GanttSegment sAct = actual.getSegments().get(i);
            require(sExp.getName().equals(sAct.getName()), label + " Segment " + i + " name matches (" + sExp.getName() + ")");
            require(sExp.getStart() == sAct.getStart(), label + " Segment " + i + " start matches (" + sExp.getStart() + ")");
            require(sExp.getEnd() == sAct.getEnd(), label + " Segment " + i + " end matches (" + sExp.getEnd() + ")");
        }

        // Metrics
        require(expected.getMetrics().size() == actual.getMetrics().size(), label + " Metric rows match");
        for (int i = 0; i < expected.getMetrics().size(); i++) {
            ProcessMetric mExp = expected.getMetrics().get(i);
            ProcessMetric mAct = actual.getMetrics().get(i);
            require(mExp.getProcessName().equals(mAct.getProcessName()), label + " Metric " + i + " processName matches");
            require(mExp.getArrival() == mAct.getArrival(), label + " Metric " + i + " arrival matches");
            require(mExp.getBurst() == mAct.getBurst(), label + " Metric " + i + " burst matches");
            require(mExp.getPriority() == mAct.getPriority(), label + " Metric " + i + " priority matches");
            require(mExp.getCompletion() == mAct.getCompletion(), label + " Metric " + i + " completion matches");
            require(mExp.getWaiting() == mAct.getWaiting(), label + " Metric " + i + " waiting matches");
            require(mExp.getFirstStart() == mAct.getFirstStart(), label + " Metric " + i + " firstStart matches");
            require(mExp.getTurnaround() == mAct.getTurnaround(), label + " Metric " + i + " turnaround matches");
            require(mExp.getResponse() == mAct.getResponse(), label + " Metric " + i + " response matches");
        }
    }
}
