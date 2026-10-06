package com.algorithmstudio;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.DemoAlgorithmAdapter;
import com.algorithmstudio.service.cpu.CpuSchedulingBudget;
import com.algorithmstudio.service.cpu.CpuSchedulingEngine;
import com.algorithmstudio.service.input.CpuInputParser;
import com.algorithmstudio.service.input.CpuInputValidator;
import com.algorithmstudio.service.input.InputDiagnostic;
import com.algorithmstudio.service.input.InputValidationException;

import java.util.*;

/**
 * Focused verification runner for ADV-01B:
 * - SRTF event-driven simulation (strict smaller remaining preempts, equal remaining retains running)
 * - Fixture A SRTF independent hand-calculated timeline (WT=2.75, TAT=6.50, RT=0.25)
 * - MLFQ 3-queue event-driven simulation (defaults 2/4/8, boost 20)
 * - MLFQ handworked traces:
 *     * Q0 -> Q1 -> Q2 demotion & Q2 requeue
 *     * Higher queue preempt with quantum carry & return to FRONT of current level
 *     * Priority boost with simultaneous arrival ("arrivals same boost enter Q0 first", top->bottom FIFO)
 *     * Idle jumps skipping idle epochs and absolute next boost
 *     * Arrival / input index tie-breaking at Q0
 *     * Completion coinciding with boost (completed process never requeued)
 *     * Quantum expiration coinciding with boost (boost replaces demotion)
 *     * Custom quanta & boost parameters
 * - Canonical 6 algorithm IDs accepted, unknown rejected in parser and validator
 * - Applicable configuration enforcement (only require applicable fields)
 * - Overloaded parser with MLFQ fields & rejection of invalid MLFQ config
 * - Reserved IDLE process name rejection in validator and engine
 * - Single process supported in engine, adapter min 4 boundary preserved
 * - Invariants & conservation across all 6 algorithms
 * - Budgets (50k events, 2k segments, 32-bit timeline) & thread cancellation
 * - Bounded randomized tick reference oracle (test only) cross-verifying event-driven results
 */
public final class CpuSrtfMlfqValidationRunner {

    private static int checks = 0;
    private static final double EPS = 1e-9;

    public static void main(String[] args) throws Exception {
        System.out.println("=== STARTING ADV-01B SRTF & MLFQ VALIDATION ===");

        CpuSchedulingEngine engine = new CpuSchedulingEngine();
        CpuInputParser parser = new CpuInputParser();
        CpuInputValidator validator = new CpuInputValidator();
        DemoAlgorithmAdapter adapter = new DemoAlgorithmAdapter();

        // 1. Fixture A SRTF
        testFixtureASrtf(engine);

        // 2. SRTF Specific Mechanics & Edge Cases
        testSrtfStrictPreemptionAndEqualRetention(engine);
        testSrtfDeterministicTieBreak(engine);
        testSrtfMultiplePreemptions(engine);
        testSrtfIdlePeriods(engine);
        testSrtfSingleProcess(engine);

        // 3. MLFQ Handworked Traces
        testMlfqTrace1DemotionAndQ2(engine);
        testMlfqTrace2QuantumCarryPreemptAndReturnToFront(engine);
        testMlfqTrace3PriorityBoostAndSimultaneousArrival(engine);
        testMlfqTrace4IdleJumpSkippingBoostMilestones(engine);
        testMlfqTrace5ArrivalAndInputIndexTieBreak(engine);
        testMlfqTrace6CompletionCoincidingWithBoost(engine);
        testMlfqTrace7QuantumExpiryCoincidingWithBoost(engine);
        testMlfqTrace8CustomQuantaAndBoost(engine);
        testMlfqCounterfixtureBoostFifo(engine);
        testMlfqExistingQ0WaitingAndNewArrivalAtBoost(engine);
        testMlfqArrivalInsideQ0QuantumEndingBoost(engine);

        // 4. Canonical IDs, Parser & Validator
        testCanonicalSixAlgorithmIds(parser, validator, engine);
        testApplicableConfigRequirements(parser, validator);
        testOverloadedParserMlfqFields(parser);
        testReservedIdleProcessName(validator, engine);
        testAdapterMinFourPreserved(adapter, engine);

        // 5. Invariants & Conservation Across All 6 Algorithms
        testInvariantsAcrossAllSixAlgorithms(engine);

        // 6. Safety Budgets & Cancellation
        testBudgetsAndCancellation(engine);

        // 7. Bounded Randomized Tick Reference Oracle (Test Only)
        testTickReferenceOracleCrossVerification(engine);

        System.out.println("=========================================================");
        System.out.println("  CPU_SRTF_MLFQ_PASS checks=" + checks);
        System.out.println("=========================================================");
    }

    private static List<ProcessTask> createFixtureA() {
        return List.of(
                new ProcessTask("P1", 0, 8, 2),
                new ProcessTask("P2", 1, 4, 1),
                new ProcessTask("P3", 2, 2, 4),
                new ProcessTask("P4", 3, 1, 3)
        );
    }

    // ---------------------------------------------------------------------------------------------
    // 1. Fixture A SRTF
    // ---------------------------------------------------------------------------------------------
    private static void testFixtureASrtf(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture A: SRTF Hand-calculated timeline");
        CpuRequest req = new CpuRequest("SRTF", 3, "Lower number = higher priority", createFixtureA());
        CpuResponse res = engine.schedule(req);

        require("SRTF".equals(res.getAlgorithm()), "SRTF algorithm label");
        require(res.getSegments().size() == 6, "SRTF segment count == 6");
        assertSegment(res.getSegments().get(0), "P1", 0, 1);
        assertSegment(res.getSegments().get(1), "P2", 1, 2);
        assertSegment(res.getSegments().get(2), "P3", 2, 4); // At t=3, P3 remaining=1 equals P4 remaining=1 -> P3 retained [2, 4]
        assertSegment(res.getSegments().get(3), "P4", 4, 5);
        assertSegment(res.getSegments().get(4), "P2", 5, 8);
        assertSegment(res.getSegments().get(5), "P1", 8, 15);

        require(res.getMakespan() == 15, "SRTF makespan == 15");
        require(Math.abs(res.getThroughput() - (4.0 / 15.0)) < EPS, "SRTF throughput == 4/15");

        assertMetric(res.getMetrics().get(0), "P1", 15, 7, 15, 0);
        assertMetric(res.getMetrics().get(1), "P2", 8, 3, 7, 0);
        assertMetric(res.getMetrics().get(2), "P3", 4, 0, 2, 0);
        assertMetric(res.getMetrics().get(3), "P4", 5, 1, 2, 1);

        require(Math.abs(res.getAvgWait() - 2.75) < EPS, "SRTF avgWait == 2.75");
        require(Math.abs(res.getAvgTurnaround() - 6.50) < EPS, "SRTF avgTurnaround == 6.50");
        require(Math.abs(res.getAvgResponse() - 0.25) < EPS, "SRTF avgResponse == 0.25");
        require(Math.abs(res.getAvgCompletion() - 8.00) < EPS, "SRTF avgCompletion == 8.00");
    }

    // ---------------------------------------------------------------------------------------------
    // 2. SRTF Specific Mechanics & Edge Cases
    // ---------------------------------------------------------------------------------------------
    private static void testSrtfStrictPreemptionAndEqualRetention(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing SRTF: Strict smaller preempts, equal remaining retains running");
        // P1 arrives at 0, burst 5.
        // At t=2, P1 has remaining 3.
        // P2 arrives at 2 with burst 3 (EQUAL remaining): P1 must retain CPU!
        // At t=3, P1 has remaining 2.
        // P3 arrives at 3 with burst 1 (STRICTLY SMALLER remaining): P1 must be PREEMPTED!
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 5, 1),
                new ProcessTask("P2", 2, 3, 1),
                new ProcessTask("P3", 3, 1, 1)
        );
        CpuResponse res = engine.schedule(new CpuRequest("SRTF", 3, "Lower number = higher priority", tasks));

        // Expected:
        // t=0..3: P1 runs (not preempted at t=2 by P2 because burst 3 == remaining 3). Segment P1[0, 3].
        // t=3..4: P3 runs (preempts P1 because burst 1 < remaining 2). Segment P3[3, 4].
        // At t=4: ready set has P1(rem 2) and P2(rem 3). P1 has smaller remaining 2 < 3.
        // t=4..6: P1 finishes [4, 6].
        // t=6..9: P2 finishes [6, 9].
        require(res.getSegments().size() == 4, "SRTF strict preempt segment count == 4");
        assertSegment(res.getSegments().get(0), "P1", 0, 3);
        assertSegment(res.getSegments().get(1), "P3", 3, 4);
        assertSegment(res.getSegments().get(2), "P1", 4, 6);
        assertSegment(res.getSegments().get(3), "P2", 6, 9);
    }

    private static void testSrtfDeterministicTieBreak(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing SRTF: Deterministic tie breaking on ready set");
        // When choosing from ready set: remainingBurst ascending, then arrival ascending, then inputIndex ascending.
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P_Early", 0, 10, 1),
                new ProcessTask("P_Tie1", 2, 2, 1),
                new ProcessTask("P_Tie2", 2, 2, 1)
        );
        CpuResponse res = engine.schedule(new CpuRequest("SRTF", 3, "Lower number = higher priority", tasks));

        // P_Early runs [0, 2]. At t=2, both P_Tie1 and P_Tie2 arrive with burst 2.
        // Remaining of P_Early is 8. Both 2 < 8, so P_Early is preempted.
        // Between P_Tie1 and P_Tie2: equal remaining (2), equal arrival (2). Tie broken by inputIndex -> P_Tie1 first!
        assertSegment(res.getSegments().get(0), "P_Early", 0, 2);
        assertSegment(res.getSegments().get(1), "P_Tie1", 2, 4);
        assertSegment(res.getSegments().get(2), "P_Tie2", 4, 6);
        assertSegment(res.getSegments().get(3), "P_Early", 6, 14);
    }

    private static void testSrtfMultiplePreemptions(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing SRTF: Multiple preemption cascade");
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P_Long", 0, 20, 1),
                new ProcessTask("P_Mid", 2, 5, 1),
                new ProcessTask("P_Short", 4, 1, 1)
        );
        CpuResponse res = engine.schedule(new CpuRequest("SRTF", 3, "Lower number = higher priority", tasks));
        // t=0..2: P_Long runs [0, 2], rem=18.
        // t=2: P_Mid arrives (5 < 18). P_Long preempted!
        // t=2..4: P_Mid runs [2, 4], rem=3.
        // t=4: P_Short arrives (1 < 3). P_Mid preempted!
        // t=4..5: P_Short runs [4, 5], finishes.
        // t=5..8: P_Mid resumes [5, 8], finishes (rem 3).
        // t=8..26: P_Long resumes [8, 26], finishes (rem 18).
        require(res.getSegments().size() == 5, "Multiple preemption segments == 5");
        assertSegment(res.getSegments().get(0), "P_Long", 0, 2);
        assertSegment(res.getSegments().get(1), "P_Mid", 2, 4);
        assertSegment(res.getSegments().get(2), "P_Short", 4, 5);
        assertSegment(res.getSegments().get(3), "P_Mid", 5, 8);
        assertSegment(res.getSegments().get(4), "P_Long", 8, 26);
    }

    private static void testSrtfIdlePeriods(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing SRTF: Initial and intermediate IDLE periods");
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 2, 3, 1),
                new ProcessTask("P2", 10, 2, 1)
        );
        CpuResponse res = engine.schedule(new CpuRequest("SRTF", 3, "Lower number = higher priority", tasks));
        require(res.getSegments().size() == 4, "SRTF idle segment count == 4");
        assertSegment(res.getSegments().get(0), "IDLE", 0, 2);
        assertSegment(res.getSegments().get(1), "P1", 2, 5);
        assertSegment(res.getSegments().get(2), "IDLE", 5, 10);
        assertSegment(res.getSegments().get(3), "P2", 10, 12);
        require(res.getMakespan() == 12, "Makespan == 12");
    }

    private static void testSrtfSingleProcess(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing SRTF: Single process allowed in pure engine");
        List<ProcessTask> tasks = List.of(new ProcessTask("P1", 0, 5, 1));
        CpuResponse res = engine.schedule(new CpuRequest("SRTF", 3, "Lower number = higher priority", tasks));
        require(res.getSegments().size() == 1, "Single process 1 segment");
        assertSegment(res.getSegments().get(0), "P1", 0, 5);
        assertMetric(res.getMetrics().get(0), "P1", 5, 0, 5, 0);
    }

    // ---------------------------------------------------------------------------------------------
    // 3. MLFQ Handworked Traces
    // ---------------------------------------------------------------------------------------------
    private static void testMlfqTrace1DemotionAndQ2(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing MLFQ Trace 1: Q0 -> Q1 -> Q2 demotion & Q2 requeue");
        // P1 burst 16. Defaults: Q0=2, Q1=4, Q2=8, boost=20.
        // Runs [0, 2] in Q0 (demoted to Q1).
        // Runs [2, 6] in Q1 (demoted to Q2).
        // Runs [6, 14] in Q2 (requeued at tail of Q2).
        // Runs [14, 16] in Q2 (finishes).
        List<ProcessTask> tasks = List.of(new ProcessTask("P1", 0, 16, 1));
        CpuResponse res = engine.schedule(new CpuRequest("MLFQ", 3, "Lower number = higher priority", tasks));

        require("MLFQ".equals(res.getAlgorithm()), "MLFQ algorithm label");
        require(res.getSegments().size() == 4, "Trace 1 segment count == 4");
        assertSegment(res.getSegments().get(0), "P1", 0, 2);
        assertSegment(res.getSegments().get(1), "P1", 2, 6);
        assertSegment(res.getSegments().get(2), "P1", 6, 14);
        assertSegment(res.getSegments().get(3), "P1", 14, 16);

        assertMetric(res.getMetrics().get(0), "P1", 16, 0, 16, 0);
        require(res.getMakespan() == 16, "Trace 1 makespan == 16");
    }

    private static void testMlfqTrace2QuantumCarryPreemptAndReturnToFront(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing MLFQ Trace 2: Higher queue preempt, quantum carry & return to FRONT");
        // Defaults: Q0=2, Q1=4, Q2=8, boost=20.
        // P1: arrival=0, burst=10.
        // P2: arrival=3, burst=1.
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 10, 1),
                new ProcessTask("P2", 3, 1, 1)
        );
        CpuResponse res = engine.schedule(new CpuRequest("MLFQ", 3, "Lower number = higher priority", tasks));

        require(res.getSegments().size() == 5, "Trace 2 segment count == 5");
        assertSegment(res.getSegments().get(0), "P1", 0, 2);  // Q0 (rem 8, demoted to Q1, q=4)
        assertSegment(res.getSegments().get(1), "P1", 2, 3);  // Q1 (ran 1 unit, preempted by P2 at t=3, carries 3, front of Q1)
        assertSegment(res.getSegments().get(2), "P2", 3, 4);  // Q0 (P2 finishes at t=4)
        assertSegment(res.getSegments().get(3), "P1", 4, 7);  // Q1 (resumes from FRONT with carried quantum 3! finishes Q1 quantum at 7, demoted to Q2)
        assertSegment(res.getSegments().get(4), "P1", 7, 11); // Q2 (runs remaining 4 units, finishes at 11)

        assertMetric(res.getMetrics().get(0), "P1", 11, 1, 11, 0);
        assertMetric(res.getMetrics().get(1), "P2", 4, 0, 1, 0);
        require(res.getMakespan() == 11, "Trace 2 makespan == 11");
    }

    private static void testMlfqTrace3PriorityBoostAndSimultaneousArrival(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing MLFQ Trace 3: Priority boost with simultaneous arrival ('arrivals same boost enter Q0 first')");
        // Defaults: Q0=2, Q1=4, Q2=8, boost=20.
        // P1: arrival=0, burst=25.
        // P2: arrival=20, burst=2.
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 25, 1),
                new ProcessTask("P2", 20, 2, 1)
        );
        CpuResponse res = engine.schedule(new CpuRequest("MLFQ", 3, "Lower number = higher priority", tasks));

        require(res.getSegments().size() == 7, "Trace 3 segment count == 7");
        assertSegment(res.getSegments().get(0), "P1", 0, 2);   // Q0
        assertSegment(res.getSegments().get(1), "P1", 2, 6);   // Q1
        assertSegment(res.getSegments().get(2), "P1", 6, 14);  // Q2 (quantum 8)
        assertSegment(res.getSegments().get(3), "P1", 14, 20); // Q2 (runs 6 units until boost milestone 20)
        // At t=20: P2 arrives. Boost triggers. P2 enters Q0 first! P1 boosted to Q0 behind P2.
        assertSegment(res.getSegments().get(4), "P2", 20, 22); // Q0 (P2 runs first, finishes at 22)
        assertSegment(res.getSegments().get(5), "P1", 22, 24); // Q0 (P1 runs quantum 2 in Q0, rem 3, demoted to Q1)
        assertSegment(res.getSegments().get(6), "P1", 24, 27); // Q1 (P1 runs remaining 3 units, finishes at 27)

        assertMetric(res.getMetrics().get(0), "P1", 27, 2, 27, 0);
        assertMetric(res.getMetrics().get(1), "P2", 22, 0, 2, 0);
        require(res.getMakespan() == 27, "Trace 3 makespan == 27");
    }

    private static void testMlfqTrace4IdleJumpSkippingBoostMilestones(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing MLFQ Trace 4: Idle jumps skip idle epochs and calculate absolute next boost");
        // P1: arrival=0, burst=2.
        // P2: arrival=45, burst=3.
        // Boost=20.
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 2, 1),
                new ProcessTask("P2", 45, 3, 1)
        );
        CpuResponse res = engine.schedule(new CpuRequest("MLFQ", 3, "Lower number = higher priority", tasks));

        require(res.getSegments().size() == 4, "Trace 4 segment count == 4");
        assertSegment(res.getSegments().get(0), "P1", 0, 2);
        assertSegment(res.getSegments().get(1), "IDLE", 2, 45); // Skips boost milestones 20 and 40 without looping
        assertSegment(res.getSegments().get(2), "P2", 45, 47);  // Q0 (demoted to Q1)
        assertSegment(res.getSegments().get(3), "P2", 47, 48);  // Q1 (finishes)

        assertMetric(res.getMetrics().get(0), "P1", 2, 0, 2, 0);
        assertMetric(res.getMetrics().get(1), "P2", 48, 0, 3, 0);
        require(res.getMakespan() == 48, "Trace 4 makespan == 48");
    }

    private static void testMlfqTrace5ArrivalAndInputIndexTieBreak(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing MLFQ Trace 5: Simultaneous arrivals and input index tie break at Q0");
        List<ProcessTask> tasks = List.of(
                new ProcessTask("PA", 0, 3, 1),
                new ProcessTask("PB", 0, 3, 1)
        );
        CpuResponse res = engine.schedule(new CpuRequest("MLFQ", 3, "Lower number = higher priority", tasks));

        // Both enter Q0 in input order: PA then PB.
        // PA runs [0, 2] in Q0, demoted to Q1.
        // PB runs [2, 4] in Q0, demoted to Q1.
        // Q0 empty. Q1 has PA then PB.
        // PA runs [4, 5] in Q1, finishes.
        // PB runs [5, 6] in Q1, finishes.
        require(res.getSegments().size() == 4, "Trace 5 segment count == 4");
        assertSegment(res.getSegments().get(0), "PA", 0, 2);
        assertSegment(res.getSegments().get(1), "PB", 2, 4);
        assertSegment(res.getSegments().get(2), "PA", 4, 5);
        assertSegment(res.getSegments().get(3), "PB", 5, 6);
    }

    private static void testMlfqTrace6CompletionCoincidingWithBoost(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing MLFQ Trace 6: Process completion coinciding with boost");
        // P1 burst 14, P2 burst 25. Boost=20.
        // P1 runs: Q0[0,2], Q1[4,8], Q2[12,20]. At t=20, P1 completes (total run = 2+4+8 = 14).
        // P1 completes exactly at t=20. At t=20 (boost time), P1 is completed and must NOT be requeued!
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 14, 1),
                new ProcessTask("P2", 0, 25, 1)
        );
        CpuResponse res = engine.schedule(new CpuRequest("MLFQ", 3, "Lower number = higher priority", tasks));

        // P1 and P2 enter Q0.
        // P1 runs [0, 2], demoted to Q1.
        // P2 runs [2, 4], demoted to Q1.
        // P1 runs [4, 8], demoted to Q2 (burst left 14).
        // P2 runs [8, 12], demoted to Q2 (burst left 19).
        // P1 runs [12, 20] in Q2 (ran 8 units, burst left 6, wait... burst=20 so 2+4+8 = 14, rem 6! So at 20 rem is 0!)
        // P1 finishes at t=20!
        // At t=20, boost occurs: P1 is completed, so ONLY P2 is boosted to Q0!
        GanttSegment lastSeg = res.getSegments().get(res.getSegments().size() - 1);
        require(lastSeg.getName().equals("P2"), "P2 finishes last");
        require(res.getMetrics().get(0).getCompletion() == 20, "P1 completed at 20");
    }

    private static void testMlfqTrace7QuantumExpiryCoincidingWithBoost(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing MLFQ Trace 7: Quantum expiration coinciding with boost (boost replaces demotion)");
        // Custom MLFQ: Q0=2, Q1=4, Q2=8, boost=6.
        // P1 burst 20.
        // Runs [0, 2] in Q0 (demoted to Q1).
        // Runs [2, 6] in Q1 (uses full 4 units of Q1 quantum).
        // At t=6, quantum expires AND boost milestone 6 triggers!
        // Boost replaces demotion -> P1 boosted back to Q0 (not demoted to Q2)!
        // Next segment must be in Q0 (slice <= 2)!
        CpuRequest req = new CpuRequest("MLFQ", 3, "Lower number = higher priority",
                List.of(new ProcessTask("P1", 0, 20, 1)), 2, 4, 8, 6);
        CpuResponse res = engine.schedule(req);

        assertSegment(res.getSegments().get(0), "P1", 0, 2);
        assertSegment(res.getSegments().get(1), "P1", 2, 6);
        assertSegment(res.getSegments().get(2), "P1", 6, 8); // Runs 2 units in Q0!
    }

    private static void testMlfqTrace8CustomQuantaAndBoost(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing MLFQ Trace 8: Custom quanta [1, 2, 3] and boost 5");
        CpuRequest req = new CpuRequest("MLFQ", 3, "Lower number = higher priority",
                List.of(new ProcessTask("P1", 0, 7, 1)), 1, 2, 3, 5);
        CpuResponse res = engine.schedule(req);

        // t=0..1: Q0 [0, 1] (demote to Q1)
        // t=1..3: Q1 [1, 3] (demote to Q2)
        // t=3..5: Q2 [3, 5] (runs 2 units until boost milestone 5)
        // t=5: boosted to Q0! Quantum reset to 1.
        // t=5..6: Q0 [5, 6] (demote to Q1)
        // t=6..7: Q1 [6, 7] (finishes, rem 0)
        require(res.getSegments().size() == 5, "Custom MLFQ segment count == 5");
        assertSegment(res.getSegments().get(0), "P1", 0, 1);
        assertSegment(res.getSegments().get(1), "P1", 1, 3);
        assertSegment(res.getSegments().get(2), "P1", 3, 5);
        assertSegment(res.getSegments().get(3), "P1", 5, 6);
        assertSegment(res.getSegments().get(4), "P1", 6, 7);
    }

    private static void testMlfqCounterfixtureBoostFifo(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing MLFQ Counterfixture: P1(0,10), P2(0,10), P3(5,1) boost=5");
        // Counterfixture: P1(0,10), P2(0,10), P3(5,1); q0=4, q1=8, q2=16, boost=5.
        // t=0..4: P1 runs in Q0 (demoted to Q1).
        // t=4..5: P2 runs in Q0 (level 0).
        // At t=5: Boost milestone triggers. P3 arrives at t=5.
        // Correct order at boost:
        // 1. Unfinished running level 0: P2 (head of Q0!)
        // 2. Existing Q0: empty
        // 3. New arrivals at milestone t: P3
        // 4. Running level 1 / existing Q1: P1
        // Thus P2 resumes at t=5 BEFORE P3!
        // Expected prefix: P1[0,4], P2[4,5], P2[5,9], P3[9,10]
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 10, 1),
                new ProcessTask("P2", 0, 10, 1),
                new ProcessTask("P3", 5, 1, 1)
        );
        CpuRequest req = new CpuRequest("MLFQ", 3, "Lower number = higher priority", tasks, 4, 8, 16, 5);
        CpuResponse res = engine.schedule(req);

        require(res.getSegments().size() >= 4, "Counterfixture has at least 4 segments");
        assertSegment(res.getSegments().get(0), "P1", 0, 4);
        assertSegment(res.getSegments().get(1), "P2", 4, 5);
        assertSegment(res.getSegments().get(2), "P2", 5, 9);   // P2 resumes at 5 BEFORE P3!
        assertSegment(res.getSegments().get(3), "P3", 9, 10);  // P3 runs next in Q0

        // Negative proof: P3 did NOT run at t=5
        for (GanttSegment seg : res.getSegments()) {
            if ("P3".equals(seg.getName())) {
                require(seg.getStart() == 9, "Negative proof: P3 starts at 9, not at boost milestone 5");
            }
        }
    }

    private static void testMlfqExistingQ0WaitingAndNewArrivalAtBoost(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing MLFQ: Existing Q0 waiting processes run BEFORE new arrivals at boost");
        // Workload: P1(0,10), P2(0,10), P3(0,10), P4(5,1); q0=3, q1=6, q2=12, boost=5.
        // t=0..3: P1 in Q0 (demoted to Q1).
        // t=3..5: P2 runs in Q0 (level 0). P3 is waiting in Q0!
        // At t=5: Boost milestone triggers. P4 arrives at t=5.
        // Correct order at boost:
        // 1. P2 (running level 0, quantum reset to 3) -> runs [5, 8]
        // 2. P3 (existing Q0 waiting, quantum reset to 3) -> runs [8, 11]
        // 3. P4 (new arrival at t=5, quantum 3) -> runs [11, 12] (finishes)
        // 4. P1 (in Q1) -> runs [12, 15]
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 10, 1),
                new ProcessTask("P2", 0, 10, 1),
                new ProcessTask("P3", 0, 10, 1),
                new ProcessTask("P4", 5, 1, 1)
        );
        CpuRequest req = new CpuRequest("MLFQ", 3, "Lower number = higher priority", tasks, 3, 6, 12, 5);
        CpuResponse res = engine.schedule(req);

        require(res.getSegments().size() >= 6, "Segments count >= 6");
        assertSegment(res.getSegments().get(0), "P1", 0, 3);
        assertSegment(res.getSegments().get(1), "P2", 3, 5);
        assertSegment(res.getSegments().get(2), "P2", 5, 8);   // P2 resumes
        assertSegment(res.getSegments().get(3), "P3", 8, 10);  // P3 runs until next boost milestone 10
        assertSegment(res.getSegments().get(4), "P3", 10, 13); // P3 continues running in Q0 after boost 10
        assertSegment(res.getSegments().get(5), "P4", 13, 14); // P4 runs after P3 finishes Q0!
    }

    private static void testMlfqArrivalInsideQ0QuantumEndingBoost(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing MLFQ: Arrival inside Q0 quantum ending at boost milestone preserves FIFO");
        // Workload: P1(0,10), P2(2,5), P3(5,1); q0=5, q1=10, q2=20, boost=5.
        // t=0..5: P1 runs in Q0 (its full 5-unit quantum ends at t=5).
        // At t=2: P2 arrives inside P1's Q0 quantum. Enqueued at tail of Q0 (existing Q0).
        // At t=5: P1 quantum expires AND boost milestone 5 triggers. P3 arrives at t=5.
        // Boost replaces demotion -> P1 is head of Q0.
        // Order at boost:
        // 1. P1 (running level 0, quantum reset to 5) -> runs [5, 10]
        // 2. P2 (arrived at 2, was in Q0 waiting) -> runs [10, 15]
        // 3. P3 (arrived at 5, new arrival) -> runs [15, 16] (finishes)
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 10, 1),
                new ProcessTask("P2", 2, 5, 1),
                new ProcessTask("P3", 5, 1, 1)
        );
        CpuRequest req = new CpuRequest("MLFQ", 3, "Lower number = higher priority", tasks, 5, 10, 20, 5);
        CpuResponse res = engine.schedule(req);

        require(res.getSegments().size() >= 4, "Segments count >= 4");
        assertSegment(res.getSegments().get(0), "P1", 0, 5);
        assertSegment(res.getSegments().get(1), "P1", 5, 10);
        assertSegment(res.getSegments().get(2), "P2", 10, 15);
        assertSegment(res.getSegments().get(3), "P3", 15, 16);
    }

    // ---------------------------------------------------------------------------------------------
    // 4. Canonical IDs, Parser & Validator
    // ---------------------------------------------------------------------------------------------
    private static void testCanonicalSixAlgorithmIds(CpuInputParser parser, CpuInputValidator validator, CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing canonical 6 algorithm IDs accepted, unknown rejected");

        List<String> canonicals = List.of("FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ");
        require(CpuInputValidator.CANONICAL_ALGORITHMS.size() == 6, "Validator has exact 6 canonical algorithms");
        for (String id : canonicals) {
            require(CpuInputValidator.CANONICAL_ALGORITHMS.contains(id), "Canonical set contains " + id);
        }

        String sample = "P1 0 4 1\nP2 1 3 2\nP3 2 2 3\nP4 3 1 4";

        for (String alg : canonicals) {
            CpuRequest req = parser.parse(sample, "Plaintext", alg, "3", "Lower number = higher priority");
            require(validator.validate(req).isEmpty(), "Validator accepts canonical algorithm " + alg);
            CpuResponse res = engine.schedule(req);
            require(res != null && res.getMakespan() == 10, "Engine schedules canonical algorithm " + alg);
        }

        // Unknown algorithm rejection
        reject(() -> parser.parse(sample, "Plaintext", "UNKNOWN", "3", "Lower number = higher priority"),
                "Parser rejects unknown algorithm");

        CpuRequest unknownReq = new CpuRequest("UNKNOWN", 3, "Lower number = higher priority", createFixtureA());
        List<InputDiagnostic> diag = validator.validate(unknownReq);
        require(diag.stream().anyMatch(d -> d.location().equals("algorithm")), "Validator flags unknown algorithm");

        reject(() -> {
            try {
                engine.schedule(unknownReq);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "Engine rejects unknown algorithm");
    }

    private static void testApplicableConfigRequirements(CpuInputParser parser, CpuInputValidator validator) {
        System.out.println("--> Testing applicable configuration enforcement");

        String sampleNoPriority = "P1 0 4\nP2 1 3\nP3 2 2\nP4 3 1";

        // SRTF, SJF, FCFS do not require priority, quantum, or MLFQ
        for (String alg : List.of("FCFS", "SJF", "SRTF")) {
            CpuRequest req = parser.parse(sampleNoPriority, "Plaintext", alg, "invalid_quantum", "invalid_priority_mode");
            require(validator.validate(req).isEmpty(), alg + " does not require non-applicable configs");
        }

        // Priority requires priorityMode
        CpuRequest pReq = parser.parse("P1 0 4 1\nP2 1 3 2\nP3 2 2 3\nP4 3 1 4", "Plaintext", "Priority", "3", "InvalidMode");
        require(validator.validate(pReq).stream().anyMatch(d -> d.location().equals("priorityMode")), "Priority requires valid priorityMode");

        // RR requires quantum > 0
        CpuRequest rrReq = parser.parse(sampleNoPriority, "Plaintext", "RR", "0", "Lower number = higher priority");
        require(validator.validate(rrReq).stream().anyMatch(d -> d.location().equals("quantum")), "RR requires quantum > 0");

        // MLFQ requires all 4 fields > 0
        CpuRequest mlfqReqBadQ0 = new CpuRequest("MLFQ", 3, "Lower number = higher priority", createFixtureA(), 0, 4, 8, 20);
        require(validator.validate(mlfqReqBadQ0).stream().anyMatch(d -> d.location().equals("mlfqQ0")), "MLFQ flags Q0 <= 0");

        CpuRequest mlfqReqBadBoost = new CpuRequest("MLFQ", 3, "Lower number = higher priority", createFixtureA(), 2, 4, 8, -5);
        require(validator.validate(mlfqReqBadBoost).stream().anyMatch(d -> d.location().equals("mlfqBoost")), "MLFQ flags Boost <= 0");
    }

    private static void testOverloadedParserMlfqFields(CpuInputParser parser) {
        System.out.println("--> Testing overloaded parser with MLFQ fields");
        String sample = "P1 0 4 1\nP2 1 3 2\nP3 2 2 3\nP4 3 1 4";

        // Valid 9-param parse
        CpuRequest req = parser.parse(sample, "Plaintext", "MLFQ", "3", "Lower number = higher priority", "1", "3", "5", "10");
        require(req.getMlfqQ0() == 1, "Parsed MLFQ Q0 == 1");
        require(req.getMlfqQ1() == 3, "Parsed MLFQ Q1 == 3");
        require(req.getMlfqQ2() == 5, "Parsed MLFQ Q2 == 5");
        require(req.getMlfqBoost() == 10, "Parsed MLFQ Boost == 10");

        // 5-param parse with MLFQ maintains defaults
        CpuRequest defReq = parser.parse(sample, "Plaintext", "MLFQ", "3", "Lower number = higher priority");
        require(defReq.getMlfqQ0() == 2 && defReq.getMlfqBoost() == 20, "5-param parse retains MLFQ defaults");

        // Invalid MLFQ field in MLFQ mode rejected
        reject(() -> parser.parse(sample, "Plaintext", "MLFQ", "3", "Lower number = higher priority", "abc", "4", "8", "20"),
                "Parser rejects non-integer MLFQ Q0");
        reject(() -> parser.parse(sample, "Plaintext", "MLFQ", "3", "Lower number = higher priority", "0", "4", "8", "20"),
                "Parser rejects non-positive MLFQ Q0");
    }

    private static void testReservedIdleProcessName(CpuInputValidator validator, CpuSchedulingEngine engine) {
        System.out.println("--> Testing reserved 'IDLE' process name rejection");

        List<ProcessTask> tasksWithIdle = List.of(
                new ProcessTask("IDLE", 0, 4, 1),
                new ProcessTask("P2", 1, 3, 2),
                new ProcessTask("P3", 2, 2, 3),
                new ProcessTask("P4", 3, 1, 4)
        );
        CpuRequest req = new CpuRequest("FCFS", 3, "Lower number = higher priority", tasksWithIdle);
        List<InputDiagnostic> diag = validator.validate(req);
        require(diag.stream().anyMatch(d -> d.title().contains("Tên tiến trình được bảo lưu")), "Validator reserves IDLE name");

        reject(() -> {
            try {
                engine.schedule(req);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "Engine rejects process named IDLE");

        // Case-insensitive check: "idle"
        List<ProcessTask> tasksWithLowerIdle = List.of(
                new ProcessTask("idle", 0, 4, 1),
                new ProcessTask("P2", 1, 3, 2),
                new ProcessTask("P3", 2, 2, 3),
                new ProcessTask("P4", 3, 1, 4)
        );
        require(validator.validate(new CpuRequest("FCFS", 3, "Lower number = higher priority", tasksWithLowerIdle))
                .stream().anyMatch(d -> d.title().contains("Tên tiến trình được bảo lưu")), "Validator reserves lowercase 'idle'");
    }

    private static void testAdapterMinFourPreserved(DemoAlgorithmAdapter adapter, CpuSchedulingEngine engine) {
        System.out.println("--> Testing adapter min 4 boundary preserved while pure engine accepts < 4");

        List<ProcessTask> threeTasks = List.of(
                new ProcessTask("P1", 0, 4, 1),
                new ProcessTask("P2", 1, 3, 2),
                new ProcessTask("P3", 2, 2, 3)
        );
        CpuRequest req = new CpuRequest("FCFS", 3, "Lower number = higher priority", threeTasks);

        // Adapter rejects < 4
        reject(() -> {
            try {
                adapter.scheduleCpu(req);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "Adapter enforces min 4 processes");

        // Pure engine accepts < 4
        try {
            CpuResponse res = engine.schedule(req);
            require(res != null && res.getMetrics().size() == 3, "Engine accepts 3 processes");
        } catch (Exception e) {
            throw new AssertionError("Engine should accept 3 processes", e);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 5. Invariants & Conservation Across All 6 Algorithms
    // ---------------------------------------------------------------------------------------------
    private static void testInvariantsAcrossAllSixAlgorithms(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing invariants and conservation across all 6 algorithms");

        List<String> algs = List.of("FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ");
        List<ProcessTask> workload = List.of(
                new ProcessTask("A", 0, 7, 2),
                new ProcessTask("B", 2, 4, 1),
                new ProcessTask("C", 4, 6, 3),
                new ProcessTask("D", 8, 3, 4),
                new ProcessTask("E", 15, 2, 1)
        );

        long expectedTotalBurst = workload.stream().mapToLong(ProcessTask::getBurst).sum();

        for (String alg : algs) {
            CpuRequest req = new CpuRequest(alg, 3, "Lower number = higher priority", workload);
            CpuResponse res1 = engine.schedule(req);
            CpuResponse res2 = engine.schedule(req);

            // Determinism
            require(res1.getSegments().size() == res2.getSegments().size(), alg + " deterministic segment count");
            require(res1.getMakespan() == res2.getMakespan(), alg + " deterministic makespan");
            require(Math.abs(res1.getAvgWait() - res2.getAvgWait()) < EPS, alg + " deterministic avgWait");

            // Conservation of CPU busy time
            long actualBusyTime = 0;
            long actualIdleTime = 0;
            for (GanttSegment seg : res1.getSegments()) {
                if ("IDLE".equalsIgnoreCase(seg.getName())) {
                    actualIdleTime += seg.getDuration();
                } else {
                    actualBusyTime += seg.getDuration();
                }
            }
            require(actualBusyTime == expectedTotalBurst, alg + " conservation: busy time equals sum of bursts");
            require(res1.getMakespan() == actualBusyTime + actualIdleTime, alg + " makespan == busy + idle");

            // Process metrics equations
            for (ProcessMetric m : res1.getMetrics()) {
                ProcessTask orig = workload.stream().filter(p -> p.getName().equals(m.getProcessName())).findFirst().get();
                require(m.getTurnaround() == m.getCompletion() - orig.getArrival(), alg + " TAT == CT - arrival");
                require(m.getWaiting() == m.getTurnaround() - orig.getBurst(), alg + " WT == TAT - burst");
                require(m.getResponse() == m.getFirstStart() - orig.getArrival(), alg + " RT == firstStart - arrival");
                require(m.getResponse() >= 0, alg + " RT >= 0");
                require(m.getWaiting() >= 0, alg + " WT >= 0");
            }

            // Input immutability
            require(workload.get(0).getBurst() == 7 && workload.get(0).getArrival() == 0, alg + " input task unmutated");
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 6. Safety Budgets & Cancellation
    // ---------------------------------------------------------------------------------------------
    private static void testBudgetsAndCancellation(CpuSchedulingEngine engine) {
        System.out.println("--> Testing safety budgets and thread cancellation in SRTF and MLFQ");

        // Max events budget
        reject(() -> {
            try {
                List<ProcessTask> huge = List.of(
                        new ProcessTask("P1", 0, 1_000_000, 1),
                        new ProcessTask("P2", 0, 1_000_000, 1)
                );
                engine.schedule(new CpuRequest("MLFQ", 1, "Lower number = higher priority", huge, 1, 1, 1, 20));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "MLFQ excessive events budget rejection");

        // 32-bit timeline overflow
        reject(() -> {
            try {
                List<ProcessTask> overflow = List.of(
                        new ProcessTask("P1", 0, Integer.MAX_VALUE, 1),
                        new ProcessTask("P2", 1, 10, 1)
                );
                engine.schedule(new CpuRequest("SRTF", 3, "Lower number = higher priority", overflow));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "SRTF timeline overflow rejection");

        // Thread interruption responsiveness
        reject(() -> {
            Thread.currentThread().interrupt();
            try {
                engine.schedule(new CpuRequest("SRTF", 3, "Lower number = higher priority", createFixtureA()));
            } catch (Exception e) {
                throw new RuntimeException(e);
            } finally {
                Thread.interrupted(); // Clear interrupt flag
            }
        }, "SRTF interrupt responsiveness");

        reject(() -> {
            Thread.currentThread().interrupt();
            try {
                engine.schedule(new CpuRequest("MLFQ", 3, "Lower number = higher priority", createFixtureA()));
            } catch (Exception e) {
                throw new RuntimeException(e);
            } finally {
                Thread.interrupted(); // Clear interrupt flag
            }
        }, "MLFQ interrupt responsiveness");
    }

    // ---------------------------------------------------------------------------------------------
    // 7. Bounded Randomized Tick Reference Oracle (Test Only)
    // ---------------------------------------------------------------------------------------------
    private static void testTickReferenceOracleCrossVerification(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing bounded tick reference oracle cross-verification (SRTF & MLFQ)");

        Random rng = new Random(42);

        for (int iter = 0; iter < 10; iter++) {
            int n = 3 + rng.nextInt(4); // 3 to 6 processes
            List<ProcessTask> tasks = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                int arrival = rng.nextInt(15);
                int burst = 1 + rng.nextInt(12);
                tasks.add(new ProcessTask("P" + (i + 1), arrival, burst, 1 + rng.nextInt(5)));
            }

            // Cross-verify SRTF
            CpuResponse srtfRes = engine.schedule(new CpuRequest("SRTF", 3, "Lower number = higher priority", tasks));
            Map<String, int[]> srtfOracleMetrics = runTickOracleSrtf(tasks);
            for (ProcessMetric m : srtfRes.getMetrics()) {
                int[] oracle = srtfOracleMetrics.get(m.getProcessName());
                require(m.getCompletion() == oracle[0], "SRTF tick oracle CT match for " + m.getProcessName());
                require(m.getFirstStart() == oracle[1], "SRTF tick oracle firstStart match for " + m.getProcessName());
            }

            // Cross-verify MLFQ
            int q0 = 2, q1 = 4, q2 = 8, boost = 10;
            CpuResponse mlfqRes = engine.schedule(new CpuRequest("MLFQ", 3, "Lower number = higher priority", tasks, q0, q1, q2, boost));
            Map<String, int[]> mlfqOracleMetrics = runTickOracleMlfq(tasks, q0, q1, q2, boost);
            for (ProcessMetric m : mlfqRes.getMetrics()) {
                int[] oracle = mlfqOracleMetrics.get(m.getProcessName());
                require(m.getCompletion() == oracle[0], "MLFQ tick oracle CT match for " + m.getProcessName());
                require(m.getFirstStart() == oracle[1], "MLFQ tick oracle firstStart match for " + m.getProcessName());
            }
        }
    }

    /**
     * Bounded tick-by-tick simulation oracle for SRTF.
     * Returns Map: processName -> [completionTime, firstStart].
     */
    private static Map<String, int[]> runTickOracleSrtf(List<ProcessTask> input) {
        int n = input.size();
        int[] remaining = new int[n];
        int[] firstStart = new int[n];
        int[] completion = new int[n];
        Arrays.fill(firstStart, -1);
        for (int i = 0; i < n; i++) remaining[i] = input.get(i).getBurst();

        int completed = 0;
        int t = 0;
        int currentRunning = -1;

        while (completed < n && t < 1000) {
            // Find best available process at time t
            int best = -1;
            for (int i = 0; i < n; i++) {
                if (input.get(i).getArrival() <= t && remaining[i] > 0) {
                    if (best == -1) {
                        best = i;
                    } else {
                        // Compare remaining burst, arrival, inputIndex
                        if (remaining[i] < remaining[best]) {
                            best = i;
                        } else if (remaining[i] == remaining[best]) {
                            if (input.get(i).getArrival() < input.get(best).getArrival()) {
                                best = i;
                            } else if (input.get(i).getArrival() == input.get(best).getArrival() && i < best) {
                                best = i;
                            }
                        }
                    }
                }
            }

            // In SRTF: If currentRunning is still active, only preempt if best has STRICTLY smaller remaining
            if (currentRunning != -1 && remaining[currentRunning] > 0) {
                if (best != -1 && remaining[best] < remaining[currentRunning]) {
                    currentRunning = best;
                }
            } else {
                currentRunning = best;
            }

            if (currentRunning != -1) {
                if (firstStart[currentRunning] == -1) {
                    firstStart[currentRunning] = t;
                }
                remaining[currentRunning]--;
                if (remaining[currentRunning] == 0) {
                    completion[currentRunning] = t + 1;
                    completed++;
                    currentRunning = -1;
                }
            }
            t++;
        }

        Map<String, int[]> res = new HashMap<>();
        for (int i = 0; i < n; i++) {
            res.put(input.get(i).getName(), new int[]{completion[i], firstStart[i]});
        }
        return res;
    }

    /**
     * Bounded tick-by-tick simulation oracle for MLFQ.
     * Returns Map: processName -> [completionTime, firstStart].
     */
    private static Map<String, int[]> runTickOracleMlfq(List<ProcessTask> input, int q0, int q1, int q2, int boost) {
        int n = input.size();
        int[] remaining = new int[n];
        int[] firstStart = new int[n];
        int[] completion = new int[n];
        int[] level = new int[n];
        int[] quantumLeft = new int[n];
        Arrays.fill(firstStart, -1);
        for (int i = 0; i < n; i++) {
            remaining[i] = input.get(i).getBurst();
            level[i] = 0;
            quantumLeft[i] = q0;
        }

        Deque<Integer>[] queues = new Deque[3];
        queues[0] = new ArrayDeque<>();
        queues[1] = new ArrayDeque<>();
        queues[2] = new ArrayDeque<>();

        int completed = 0;
        int t = 0;
        int running = -1;

        while (completed < n && t < 1000) {
            // Check boost at t if t > 0 && t % boost == 0
            if (t > 0 && t % boost == 0) {
                // Collect arrivals at t
                List<Integer> arrAtT = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    if (input.get(i).getArrival() == t) arrAtT.add(i);
                }

                Deque<Integer> newQ0 = new ArrayDeque<>();

                // 1. Unfinished running if level 0
                if (running != -1 && level[running] == 0 && remaining[running] > 0) {
                    level[running] = 0;
                    quantumLeft[running] = q0;
                    newQ0.addLast(running);
                    running = -1;
                }

                // 2. Existing Q0 FIFO
                while (!queues[0].isEmpty()) {
                    int idx = queues[0].pollFirst();
                    level[idx] = 0;
                    quantumLeft[idx] = q0;
                    newQ0.addLast(idx);
                }

                // 3. New arrivals at t FIFO
                for (int idx : arrAtT) {
                    level[idx] = 0;
                    quantumLeft[idx] = q0;
                    newQ0.addLast(idx);
                }

                // 4. Running if level 1, then existing Q1
                if (running != -1 && level[running] == 1 && remaining[running] > 0) {
                    level[running] = 0;
                    quantumLeft[running] = q0;
                    newQ0.addLast(running);
                    running = -1;
                }
                while (!queues[1].isEmpty()) {
                    int idx = queues[1].pollFirst();
                    level[idx] = 0;
                    quantumLeft[idx] = q0;
                    newQ0.addLast(idx);
                }

                // 5. Running if level 2, then existing Q2
                if (running != -1 && level[running] == 2 && remaining[running] > 0) {
                    level[running] = 0;
                    quantumLeft[running] = q0;
                    newQ0.addLast(running);
                    running = -1;
                }
                while (!queues[2].isEmpty()) {
                    int idx = queues[2].pollFirst();
                    level[idx] = 0;
                    quantumLeft[idx] = q0;
                    newQ0.addLast(idx);
                }

                queues[0] = newQ0;
            } else {
                // Admit arrivals at t (if not boost)
                for (int i = 0; i < n; i++) {
                    if (input.get(i).getArrival() == t) {
                        level[i] = 0;
                        quantumLeft[i] = q0;
                        queues[0].addLast(i);
                    }
                }
            }

            // Check higher queue preemption on running
            if (running != -1) {
                if (level[running] > 0 && !queues[0].isEmpty()) {
                    // Preempted by Q0! Returns to FRONT of current level, carries quantum
                    queues[level[running]].addFirst(running);
                    running = -1;
                } else if (level[running] > 1 && !queues[1].isEmpty()) {
                    queues[level[running]].addFirst(running);
                    running = -1;
                }
            }

            // Pick running if idle
            if (running == -1) {
                if (!queues[0].isEmpty()) running = queues[0].pollFirst();
                else if (!queues[1].isEmpty()) running = queues[1].pollFirst();
                else if (!queues[2].isEmpty()) running = queues[2].pollFirst();
            }

            // Execute 1 tick
            if (running != -1) {
                if (firstStart[running] == -1) firstStart[running] = t;
                remaining[running]--;
                quantumLeft[running]--;

                if (remaining[running] == 0) {
                    completion[running] = t + 1;
                    completed++;
                    running = -1;
                } else if (quantumLeft[running] == 0) {
                    // Quantum expired at end of tick (at t + 1)
                    // If t + 1 is a boost milestone, boost will handle it at the start of next iteration!
                    if ((t + 1) % boost != 0) {
                        if (level[running] == 0) {
                            level[running] = 1;
                            quantumLeft[running] = q1;
                            queues[1].addLast(running);
                        } else if (level[running] == 1) {
                            level[running] = 2;
                            quantumLeft[running] = q2;
                            queues[2].addLast(running);
                        } else {
                            quantumLeft[running] = q2;
                            queues[2].addLast(running);
                        }
                        running = -1;
                    }
                }
            }
            t++;
        }

        Map<String, int[]> res = new HashMap<>();
        for (int i = 0; i < n; i++) {
            res.put(input.get(i).getName(), new int[]{completion[i], firstStart[i]});
        }
        return res;
    }

    // ---------------------------------------------------------------------------------------------
    // Helper assertion methods
    // ---------------------------------------------------------------------------------------------
    private static void assertSegment(GanttSegment s, String name, int start, int end) {
        require(s.getName().equals(name), "Segment name expected " + name + " got " + s.getName());
        require(s.getStart() == start, "Segment start expected " + start + " got " + s.getStart());
        require(s.getEnd() == end, "Segment end expected " + end + " got " + s.getEnd());
    }

    private static void assertMetric(ProcessMetric m, String name, int ct, int wt, int tat, int rt) {
        require(m.getProcessName().equals(name), "Metric name expected " + name);
        require(m.getCompletion() == ct, name + " CT expected " + ct + " got " + m.getCompletion());
        require(m.getWaiting() == wt, name + " WT expected " + wt + " got " + m.getWaiting());
        require(m.getTurnaround() == tat, name + " TAT expected " + tat + " got " + m.getTurnaround());
        require(m.getResponse() == rt, name + " RT expected " + rt + " got " + m.getResponse());
    }

    private static void require(boolean ok, String label) {
        checks++;
        if (!ok) {
            throw new AssertionError("ASSERTION FAILED: " + label);
        }
    }

    private static void reject(Runnable action, String label) {
        checks++;
        boolean failed = false;
        try {
            action.run();
        } catch (Throwable t) {
            failed = true;
        }
        if (!failed) {
            throw new AssertionError("EXPECTED REJECTION FAILED: " + label);
        }
    }
}
