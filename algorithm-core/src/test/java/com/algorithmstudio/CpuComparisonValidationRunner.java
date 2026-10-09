package com.algorithmstudio;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.cpu.*;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Focused verification runner for ADV-02A:
 * Pure Java snapshot, comparison service, metrics model, and competition ranking engine.
 *
 * <p>Verification suite covers:
 * <ol>
 *   <li>Fixture A independent calculations across all 6 algorithms & genuine individual run match</li>
 *   <li>RT preemptive not WT, and TAT not CT verification</li>
 *   <li>Both Priority modes (Lower number = higher priority vs Higher number = higher priority)</li>
 *   <li>Custom RR quantum and custom MLFQ queue quanta & boost parameters</li>
 *   <li>Snapshot immutability: original list/JSON mutated after capture cannot alter snapshot</li>
 *   <li>Returned request mutated cannot affect subsequent requests or snapshot</li>
 *   <li>Snapshot getter defensive copying</li>
 *   <li>Repeat isolation: multiple runs produce identical outputs without state leakage</li>
 *   <li>Fresh per-algorithm spy scheduler inspection (6 calls, fresh instances, stable order)</li>
 *   <li>All raw invalid configs and null configs rejected with exact field (no unused-config fallbacks)</li>
 *   <li>Minimum 4 processes boundary enforcement</li>
 *   <li>Shared MAX_PROCESSES (1,000 accepted, 1,001 rejected at capture without engine run)</li>
 *   <li>Strict JSON process name typing (numeric, boolean, array, null, blank, untrimmed, newline, IDLE, duplicate)</li>
 *   <li>Strict JSON priority parity (explicit null rejected, missing defaults to 1, non-int rejected)</li>
 *   <li>Valid process names with commas and quotes accepted</li>
 *   <li>Normal input constraints (negative arrival, non-positive burst, timeline overflow)</li>
 *   <li>Checked cancellation between algorithms & engine interruption (no partial list)</li>
 *   <li>Algorithm execution failure isolation (algorithm context, no partial list)</li>
 *   <li>Competition ranking (1, 1, 3... and 1, 1, 1, 4...) with 1e-9 tolerance grouping</li>
 *   <li>Deterministic stable algorithm tie-breaking order in ranked table</li>
 *   <li>Tolerance boundary: just inside (1e-9 - eps) ties, just outside (1e-9 + eps) breaks tie</li>
 *   <li>Raw values different but 2-decimal display equal (e.g. 5.001 vs 5.004) ranks strictly by raw value</li>
 *   <li>All-zero synthetic metrics: no NaN, all rank 1, all best badges</li>
 *   <li>Chart entries fixed stable order (FCFS, SJF, Priority, RR, SRTF, MLFQ) & ranked table order</li>
 *   <li>Tie anchor rule verification and documentation</li>
 *   <li>Rejection of non-finite / negative invalid metrics</li>
 * </ol>
 */
public final class CpuComparisonValidationRunner {

    private static int checks = 0;
    private static final double EPS = 1e-9;

    public static void main(String[] args) throws Exception {
        System.out.println("=== STARTING ADV-02A CPU COMPARISON ENGINE & DATA VALIDATION ===");

        CpuSchedulingEngine engine = new CpuSchedulingEngine();
        CpuComparisonService service = new DefaultCpuComparisonService(engine);

        // 1. Fixture A across all 6 algorithms
        testFixtureAComparisonAndIndividualRuns(service, engine);

        // 2. Preemptive RT != WT and TAT != CT
        testPreemptiveRtNotWtAndTatNotCt(service);

        // 3. Both Priority modes
        testBothPriorityModes(engine);

        // 4. Custom RR & MLFQ configs
        testCustomRrAndMlfqConfigs(engine);

        // 5. Snapshot immutability: original mutated after capture
        testSnapshotOriginalMutatedAfterCapture();

        // 6. Snapshot immutability: returned request mutated cannot affect next request/snapshot
        testReturnedRequestMutatedCannotAffectSnapshot();

        // 7. Snapshot getter defensive copying
        testSnapshotGetterDefensiveCopy();

        // 8. Repeat isolation
        testRepeatIsolation(service);

        // 9. Fresh per-algorithm spy scheduler
        testFreshPerAlgorithmSpyScheduler();

        // 10. All raw invalid configs and null configs with exact field assertions
        testAllRawInvalidAndNullConfigsWithExactField();

        // 11. Minimum 4 processes constraint
        testMinimumFourProcessesConstraint();

        // 12. Shared MAX_PROCESSES (1000 accepted, 1001 rejected at capture)
        testMaxProcessesBudgetBoundary();

        // 13. Strict JSON name typing & validation (numeric, bool, array, null, blank, untrimmed, IDLE, dupes)
        testStrictJsonNameTypingAndValidation();

        // 14. Strict JSON priority parity (explicit null fails, missing defaults 1, non-int fails)
        testStrictJsonPriorityParity();

        // 15. Valid names with comma and quote characters
        testValidCommaAndQuoteNames();

        // 16. Normal input constraints (arrival, burst, timeline overflow)
        testNormalInputConstraints();

        // 17. Cancellation between algorithms (no partial list)
        testCancellationNoPartialList();

        // 18. Algorithm failure isolation (no partial list)
        testAlgorithmFailureNoPartialList();

        // 19. Competition ranking 1, 1, 3...
        testCompetitionRanking113Ties();

        // 20. Deterministic stable algorithm order for ties
        testDeterministicStableAlgorithmOrderForTies();

        // 21. Tolerance just inside / just outside 1e-9
        testToleranceJustInsideAndJustOutside();

        // 22. Raw values different but 2-decimal display equal
        testRawValuesDifferentButTwoDecimalEqual();

        // 23. All-zero synthetic metrics without NaN (all rank 1, all best)
        testAllZeroSyntheticMetricsWithoutNaN();

        // 24. Chart fixed order vs ranked table order
        testChartFixedOrderVsRankedTableOrder(service);

        // 25. Rejection of non-finite or negative metrics
        testRejectionOfInvalidMetrics();

        System.out.println("=========================================================");
        System.out.println("  CPU_COMPARISON_PASS checks=" + checks);
        System.out.println("=========================================================");
    }

    private static void require(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("CHECK FAILED: " + message);
        }
    }

    private static void assertFieldRejected(Runnable action, String expectedField, String label) {
        checks++;
        try {
            action.run();
            throw new AssertionError("Expected rejection for: " + label);
        } catch (CpuComparisonException ex) {
            if (expectedField == null) {
                if (ex.getField() != null) {
                    throw new AssertionError("Expected null field, got: '" + ex.getField() + "' for: " + label);
                }
            } else {
                if (!expectedField.equalsIgnoreCase(ex.getField())) {
                    throw new AssertionError("Expected field '" + expectedField + "' but got '" + ex.getField() + "' for: " + label);
                }
            }
        } catch (Exception ex) {
            throw new AssertionError("Expected CpuComparisonException, but got " + ex.getClass().getSimpleName() + " for: " + label, ex);
        }
    }

    private static String fixtureAJson() {
        return """
                [
                  {"name":"P1","arrival":0,"burst":8,"priority":2},
                  {"name":"P2","arrival":1,"burst":4,"priority":1},
                  {"name":"P3","arrival":2,"burst":2,"priority":4},
                  {"name":"P4","arrival":3,"burst":1,"priority":3}
                ]
                """;
    }

    // ---------------------------------------------------------------------------------------------
    // 1. Fixture A across all 6 algorithms & genuine individual run match
    // ---------------------------------------------------------------------------------------------
    private static void testFixtureAComparisonAndIndividualRuns(CpuComparisonService service, CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 1. Testing Fixture A: Comparison vs Independent Handtrace & Genuine Individual Runs");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());
        require(snapshot.getProcessCount() == 4, "Snapshot process count is 4");
        require(snapshot.getQuantum() == 3, "Snapshot default quantum is 3");
        require(snapshot.getMlfqQ0() == 2, "Snapshot default Q0 is 2");
        require(snapshot.getMlfqQ1() == 4, "Snapshot default Q1 is 4");
        require(snapshot.getMlfqQ2() == 8, "Snapshot default Q2 is 8");
        require(snapshot.getMlfqBoost() == 20, "Snapshot default Boost is 20");

        CpuComparisonResult result = service.compare(snapshot);
        require(result != null, "Comparison result is non-null");
        require(result.getChartEntries().size() == 6, "Chart entries count == 6");
        require(result.getRankedEntries().size() == 6, "Ranked entries count == 6");

        // Verify independent hand-calculated values for each algorithm:
        // FCFS: WT=7.00, TAT=10.75, RT=7.00
        CpuAlgorithmMetricEntry fcfs = result.getEntry("FCFS");
        require(Math.abs(fcfs.getAvgWait() - 7.00) < EPS, "FCFS WT == 7.00");
        require(Math.abs(fcfs.getAvgTurnaround() - 10.75) < EPS, "FCFS TAT == 10.75");
        require(Math.abs(fcfs.getAvgResponse() - 7.00) < EPS, "FCFS RT == 7.00");

        // SJF: WT=5.50, TAT=9.25, RT=5.50
        CpuAlgorithmMetricEntry sjf = result.getEntry("SJF");
        require(Math.abs(sjf.getAvgWait() - 5.50) < EPS, "SJF WT == 5.50");
        require(Math.abs(sjf.getAvgTurnaround() - 9.25) < EPS, "SJF TAT == 9.25");
        require(Math.abs(sjf.getAvgResponse() - 5.50) < EPS, "SJF RT == 5.50");

        // Priority (Lower number = higher priority): WT=6.75, TAT=10.50, RT=6.75
        CpuAlgorithmMetricEntry priority = result.getEntry("Priority");
        require(Math.abs(priority.getAvgWait() - 6.75) < EPS, "Priority LowerNum WT == 6.75");
        require(Math.abs(priority.getAvgTurnaround() - 10.50) < EPS, "Priority LowerNum TAT == 10.50");
        require(Math.abs(priority.getAvgResponse() - 6.75) < EPS, "Priority LowerNum RT == 6.75");

        // RR (q=3): WT=6.00, TAT=9.75, RT=2.75
        CpuAlgorithmMetricEntry rr = result.getEntry("RR");
        require(Math.abs(rr.getAvgWait() - 6.00) < EPS, "RR q=3 WT == 6.00");
        require(Math.abs(rr.getAvgTurnaround() - 9.75) < EPS, "RR q=3 TAT == 9.75");
        require(Math.abs(rr.getAvgResponse() - 2.75) < EPS, "RR q=3 RT == 2.75");

        // SRTF: WT=2.75, TAT=6.50, RT=0.25
        CpuAlgorithmMetricEntry srtf = result.getEntry("SRTF");
        require(Math.abs(srtf.getAvgWait() - 2.75) < EPS, "SRTF WT == 2.75");
        require(Math.abs(srtf.getAvgTurnaround() - 6.50) < EPS, "SRTF TAT == 6.50");
        require(Math.abs(srtf.getAvgResponse() - 0.25) < EPS, "SRTF RT == 0.25");

        // MLFQ (2/4/8/20): WT=5.00, TAT=8.75, RT=1.50
        CpuAlgorithmMetricEntry mlfq = result.getEntry("MLFQ");
        require(Math.abs(mlfq.getAvgWait() - 5.00) < EPS, "MLFQ WT == 5.00");
        require(Math.abs(mlfq.getAvgTurnaround() - 8.75) < EPS, "MLFQ TAT == 8.75");
        require(Math.abs(mlfq.getAvgResponse() - 1.50) < EPS, "MLFQ RT == 1.50");

        // Verify genuine individual run match for ALL 6
        for (String algId : CpuComparisonSnapshot.STABLE_ALGORITHMS) {
            CpuRequest singleReq = snapshot.createRequestFor(algId);
            CpuResponse singleRes = engine.schedule(singleReq);
            CpuAlgorithmMetricEntry entry = result.getEntry(algId);

            require(Math.abs(entry.getAvgWait() - singleRes.getAvgWait()) < EPS, algId + " WT matches individual run");
            require(Math.abs(entry.getAvgTurnaround() - singleRes.getAvgTurnaround()) < EPS, algId + " TAT matches individual run");
            require(Math.abs(entry.getAvgResponse() - singleRes.getAvgResponse()) < EPS, algId + " RT matches individual run");
            require(Math.abs(entry.getAvgCompletion() - singleRes.getAvgCompletion()) < EPS, algId + " CT matches individual run");
            require(Math.abs(entry.getThroughput() - singleRes.getThroughput()) < EPS, algId + " throughput matches individual run");
            require(entry.getMakespan() == singleRes.getMakespan(), algId + " makespan matches individual run");
        }

        // Verify Fixture A rankings: SRTF(2.75) < MLFQ(5.0) < SJF(5.5) < RR(6.0) < Priority(6.75) < FCFS(7.0)
        require(srtf.getRank() == 1, "SRTF rank == 1");
        require(mlfq.getRank() == 2, "MLFQ rank == 2");
        require(sjf.getRank() == 3, "SJF rank == 3");
        require(rr.getRank() == 4, "RR rank == 4");
        require(priority.getRank() == 5, "Priority rank == 5");
        require(fcfs.getRank() == 6, "FCFS rank == 6");

        // Best badges:
        require(srtf.isBestWait(), "SRTF has bestWait badge");
        require(!fcfs.isBestWait() && !sjf.isBestWait() && !rr.isBestWait() && !priority.isBestWait() && !mlfq.isBestWait(), "Others do not have bestWait badge");
        require(srtf.isBestTurnaround(), "SRTF has bestTurnaround badge");
        require(!fcfs.isBestTurnaround() && !sjf.isBestTurnaround(), "FCFS/SJF do not have bestTurnaround badge");

        // Ranked table order verification:
        List<CpuAlgorithmMetricEntry> ranked = result.getRankedEntries();
        require(ranked.get(0).getAlgorithm().equals("SRTF"), "Ranked[0] is SRTF");
        require(ranked.get(1).getAlgorithm().equals("MLFQ"), "Ranked[1] is MLFQ");
        require(ranked.get(2).getAlgorithm().equals("SJF"), "Ranked[2] is SJF");
        require(ranked.get(3).getAlgorithm().equals("RR"), "Ranked[3] is RR");
        require(ranked.get(4).getAlgorithm().equals("Priority"), "Ranked[4] is Priority");
        require(ranked.get(5).getAlgorithm().equals("FCFS"), "Ranked[5] is FCFS");
    }

    // ---------------------------------------------------------------------------------------------
    // 2. Preemptive RT != WT and TAT != CT
    // ---------------------------------------------------------------------------------------------
    private static void testPreemptiveRtNotWtAndTatNotCt(CpuComparisonService service) throws Exception {
        System.out.println("--> 2. Testing Preemptive RT != WT and TAT != CT");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());
        CpuComparisonResult result = service.compare(snapshot);

        // SRTF: WT=2.75, RT=0.25 (preemption causes RT to be distinct from WT!)
        CpuAlgorithmMetricEntry srtf = result.getEntry("SRTF");
        require(Math.abs(srtf.getAvgResponse() - srtf.getAvgWait()) > 1.0, "SRTF RT (0.25) != WT (2.75)");
        require(Math.abs(srtf.getAvgTurnaround() - srtf.getAvgCompletion()) > 0.1, "SRTF TAT != CT");

        // RR: WT=6.00, RT=2.75
        CpuAlgorithmMetricEntry rr = result.getEntry("RR");
        require(Math.abs(rr.getAvgResponse() - rr.getAvgWait()) > 1.0, "RR RT (2.75) != WT (6.00)");
        require(Math.abs(rr.getAvgTurnaround() - rr.getAvgCompletion()) > 0.1, "RR TAT != CT");

        // MLFQ: WT=5.00, RT=1.50
        CpuAlgorithmMetricEntry mlfq = result.getEntry("MLFQ");
        require(Math.abs(mlfq.getAvgResponse() - mlfq.getAvgWait()) > 1.0, "MLFQ RT (1.50) != WT (5.00)");
        require(Math.abs(mlfq.getAvgTurnaround() - mlfq.getAvgCompletion()) > 0.1, "MLFQ TAT != CT");

        // FCFS: TAT=10.75, CT=12.25
        CpuAlgorithmMetricEntry fcfs = result.getEntry("FCFS");
        require(Math.abs(fcfs.getAvgTurnaround() - 10.75) < EPS, "FCFS TAT == 10.75");
        require(Math.abs(fcfs.getAvgCompletion() - 12.25) < EPS, "FCFS CT == 12.25");
        require(Math.abs(fcfs.getAvgTurnaround() - fcfs.getAvgCompletion()) > 1.0, "FCFS TAT (10.75) != CT (12.25)");
    }

    // ---------------------------------------------------------------------------------------------
    // 3. Both Priority modes
    // ---------------------------------------------------------------------------------------------
    private static void testBothPriorityModes(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 3. Testing Both Priority Modes in Comparison");

        // Mode 1: Lower number = higher priority
        CpuComparisonSnapshot snap1 = CpuComparisonSnapshot.capture(
                fixtureAJson(),
                "3",
                "Lower number = higher priority",
                "2", "4", "8", "20"
        );
        CpuComparisonService service = new DefaultCpuComparisonService(engine);
        CpuComparisonResult res1 = service.compare(snap1);
        CpuAlgorithmMetricEntry p1 = res1.getEntry("Priority");
        require(Math.abs(p1.getAvgWait() - 6.75) < EPS, "Mode 1 Priority WT == 6.75");
        require(Math.abs(p1.getAvgTurnaround() - 10.50) < EPS, "Mode 1 Priority TAT == 10.50");

        // Mode 2: Higher number = higher priority
        CpuComparisonSnapshot snap2 = CpuComparisonSnapshot.capture(
                fixtureAJson(),
                "3",
                "Higher number = higher priority",
                "2", "4", "8", "20"
        );
        CpuComparisonResult res2 = service.compare(snap2);
        CpuAlgorithmMetricEntry p2 = res2.getEntry("Priority");
        require(Math.abs(p2.getAvgWait() - 5.75) < EPS, "Mode 2 Priority WT == 5.75");
        require(Math.abs(p2.getAvgTurnaround() - 9.50) < EPS, "Mode 2 Priority TAT == 9.50");

        // Verify other algorithms identical across both runs
        require(Math.abs(res1.getEntry("FCFS").getAvgWait() - res2.getEntry("FCFS").getAvgWait()) < EPS, "FCFS unaffected by priority mode");
        require(Math.abs(res1.getEntry("SJF").getAvgWait() - res2.getEntry("SJF").getAvgWait()) < EPS, "SJF unaffected by priority mode");
        require(Math.abs(res1.getEntry("SRTF").getAvgWait() - res2.getEntry("SRTF").getAvgWait()) < EPS, "SRTF unaffected by priority mode");
        require(Math.abs(res1.getEntry("RR").getAvgWait() - res2.getEntry("RR").getAvgWait()) < EPS, "RR unaffected by priority mode");
        require(Math.abs(res1.getEntry("MLFQ").getAvgWait() - res2.getEntry("MLFQ").getAvgWait()) < EPS, "MLFQ unaffected by priority mode");
    }

    // ---------------------------------------------------------------------------------------------
    // 4. Custom RR & MLFQ configs
    // ---------------------------------------------------------------------------------------------
    private static void testCustomRrAndMlfqConfigs(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 4. Testing Custom RR & MLFQ Configs");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.capture(
                fixtureAJson(),
                "5",                              // Custom RR quantum = 5
                "Lower number = higher priority",
                "1", "3", "7", "15"               // Custom MLFQ Q0=1, Q1=3, Q2=7, boost=15
        );

        require(snapshot.getQuantum() == 5, "Snapshot quantum == 5");
        require(snapshot.getMlfqQ0() == 1, "Snapshot Q0 == 1");
        require(snapshot.getMlfqQ1() == 3, "Snapshot Q1 == 3");
        require(snapshot.getMlfqQ2() == 7, "Snapshot Q2 == 7");
        require(snapshot.getMlfqBoost() == 15, "Snapshot Boost == 15");

        CpuComparisonService service = new DefaultCpuComparisonService(engine);
        CpuComparisonResult result = service.compare(snapshot);

        // Verify RR request was executed with quantum 5
        CpuRequest rrReq = snapshot.createRequestFor("RR");
        require(rrReq.getQuantum() == 5, "RR request has quantum 5");
        CpuResponse rrRes = engine.schedule(rrReq);
        require(Math.abs(result.getEntry("RR").getAvgWait() - rrRes.getAvgWait()) < EPS, "RR metric matches quantum 5 run");

        // Verify MLFQ request was executed with 1, 3, 7, 15
        CpuRequest mlfqReq = snapshot.createRequestFor("MLFQ");
        require(mlfqReq.getMlfqQ0() == 1 && mlfqReq.getMlfqQ1() == 3 && mlfqReq.getMlfqQ2() == 7 && mlfqReq.getMlfqBoost() == 15, "MLFQ request has custom params");
        CpuResponse mlfqRes = engine.schedule(mlfqReq);
        require(Math.abs(result.getEntry("MLFQ").getAvgWait() - mlfqRes.getAvgWait()) < EPS, "MLFQ metric matches custom params run");
    }

    // ---------------------------------------------------------------------------------------------
    // 5. Snapshot immutability: original mutated after capture
    // ---------------------------------------------------------------------------------------------
    private static void testSnapshotOriginalMutatedAfterCapture() {
        System.out.println("--> 5. Testing Snapshot Immutability: Original Input Mutated After Capture");

        List<ProcessTask> originalTasks = new ArrayList<>();
        originalTasks.add(new ProcessTask("P1", 0, 8, 2));
        originalTasks.add(new ProcessTask("P2", 1, 4, 1));
        originalTasks.add(new ProcessTask("P3", 2, 2, 4));
        originalTasks.add(new ProcessTask("P4", 3, 1, 3));

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.fromProcesses(
                originalTasks, 3, "Lower number = higher priority", 2, 4, 8, 20
        );

        // Mutate original list: clear it, change existing task names/bursts
        originalTasks.get(0).setName("MUTATED_P1");
        originalTasks.get(0).setBurst(9999);
        originalTasks.clear();

        require(snapshot.getProcessCount() == 4, "Snapshot process count unchanged after clearing original list");
        require(snapshot.getProcesses().get(0).getName().equals("P1"), "Snapshot P1 name unchanged");
        require(snapshot.getProcesses().get(0).getBurst() == 8, "Snapshot P1 burst unchanged");
    }

    // ---------------------------------------------------------------------------------------------
    // 6. Snapshot immutability: returned request mutated cannot affect next request/snapshot
    // ---------------------------------------------------------------------------------------------
    private static void testReturnedRequestMutatedCannotAffectSnapshot() {
        System.out.println("--> 6. Testing Snapshot Immutability: Returned Request Mutated Cannot Affect Snapshot");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());

        // Generate request 1 and mutate it heavily
        CpuRequest req1 = snapshot.createRequestFor("FCFS");
        req1.getProcesses().get(0).setName("HACKED_P1");
        req1.getProcesses().get(0).setBurst(999);
        req1.getProcesses().clear();
        req1.setAlgorithm("MUTATED_ALG");
        req1.setQuantum(999);

        // Generate request 2 and verify it is completely intact and fresh
        CpuRequest req2 = snapshot.createRequestFor("FCFS");
        require(req2.getAlgorithm().equals("FCFS"), "New request algorithm is intact FCFS");
        require(req2.getQuantum() == 3, "New request quantum is intact 3");
        require(req2.getProcesses().size() == 4, "New request has 4 processes");
        require(req2.getProcesses().get(0).getName().equals("P1"), "New request P1 name intact");
        require(req2.getProcesses().get(0).getBurst() == 8, "New request P1 burst intact");

        // Verify createAllRequests also returns independent fresh instances
        List<CpuRequest> all = snapshot.createAllRequests();
        require(all.size() == 6, "createAllRequests returns 6 requests");
        all.get(0).getProcesses().clear();
        require(snapshot.getProcessCount() == 4, "Snapshot process count remains 4");
    }

    // ---------------------------------------------------------------------------------------------
    // 7. Snapshot getter defensive copying
    // ---------------------------------------------------------------------------------------------
    private static void testSnapshotGetterDefensiveCopy() {
        System.out.println("--> 7. Testing Snapshot Getter Defensive Copying");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());

        List<ProcessTask> retrieved = snapshot.getProcesses();
        retrieved.get(0).setName("MUTATED_IN_GETTER");
        retrieved.clear();

        List<ProcessTask> retrievedAgain = snapshot.getProcesses();
        require(retrievedAgain.size() == 4, "Getter defensive copy size intact");
        require(retrievedAgain.get(0).getName().equals("P1"), "Getter defensive copy element intact");
    }

    // ---------------------------------------------------------------------------------------------
    // 8. Repeat isolation
    // ---------------------------------------------------------------------------------------------
    private static void testRepeatIsolation(CpuComparisonService service) throws Exception {
        System.out.println("--> 8. Testing Repeat Isolation");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());

        CpuComparisonResult res1 = service.compare(snapshot);
        CpuComparisonResult res2 = service.compare(snapshot);
        CpuComparisonResult res3 = service.compare(snapshot);

        for (String alg : CpuComparisonSnapshot.STABLE_ALGORITHMS) {
            CpuAlgorithmMetricEntry e1 = res1.getEntry(alg);
            CpuAlgorithmMetricEntry e2 = res2.getEntry(alg);
            CpuAlgorithmMetricEntry e3 = res3.getEntry(alg);

            require(e1.equals(e2), alg + " repeated run 1 == run 2");
            require(e2.equals(e3), alg + " repeated run 2 == run 3");
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 9. Fresh per-algorithm spy scheduler
    // ---------------------------------------------------------------------------------------------
    private static void testFreshPerAlgorithmSpyScheduler() throws Exception {
        System.out.println("--> 9. Testing Fresh Per-Algorithm Spy Scheduler");

        List<CpuRequest> observedRequests = new ArrayList<>();
        List<Set<Integer>> identityHashSets = new ArrayList<>();

        CpuComparisonService.AlgorithmScheduler spy = req -> {
            observedRequests.add(req);
            Set<Integer> identities = new HashSet<>();
            for (ProcessTask p : req.getProcesses()) {
                identities.add(System.identityHashCode(p));
            }
            identityHashSets.add(identities);

            // Return mock valid response
            return new CpuResponse(req.getAlgorithm(), req.getQuantum(), List.of(), List.of(), 5.0, 10.0, 0.5, 10, 8.0, 5.0);
        };

        CpuComparisonService service = new DefaultCpuComparisonService(spy);
        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());
        CpuComparisonResult res = service.compare(snapshot);

        require(res != null, "Spy comparison result non-null");
        require(observedRequests.size() == 6, "Spy observed exactly 6 requests");

        // Verify stable sequence
        for (int i = 0; i < 6; i++) {
            require(observedRequests.get(i).getAlgorithm().equals(CpuComparisonSnapshot.STABLE_ALGORITHMS.get(i)),
                    "Spy request " + i + " matches stable algorithm " + CpuComparisonSnapshot.STABLE_ALGORITHMS.get(i));
        }

        // Verify distinct instances per algorithm (no shared process instances)
        for (int i = 0; i < 5; i++) {
            for (int j = i + 1; j < 6; j++) {
                boolean disjoint = Collections.disjoint(identityHashSets.get(i), identityHashSets.get(j));
                require(disjoint, "Requests " + i + " and " + j + " share zero process instance identities");
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 10. All raw invalid configs and null configs with exact field assertions
    // ---------------------------------------------------------------------------------------------
    private static void testAllRawInvalidAndNullConfigsWithExactField() {
        System.out.println("--> 10. Testing All Raw Invalid and Null Configs With Exact Field Assertions");

        String validJson = fixtureAJson();

        // 10.1 Null configuration fields rejected with exact field name
        assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, null, "Lower number = higher priority", "2", "4", "8", "20"),
                "quantum", "Null quantum rejected");
        assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, "3", null, "2", "4", "8", "20"),
                "priorityMode", "Null priorityMode rejected");
        assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, "3", "Lower number = higher priority", null, "4", "8", "20"),
                "mlfqQ0", "Null mlfqQ0 rejected");
        assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, "3", "Lower number = higher priority", "2", null, "8", "20"),
                "mlfqQ1", "Null mlfqQ1 rejected");
        assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, "3", "Lower number = higher priority", "2", "4", null, "20"),
                "mlfqQ2", "Null mlfqQ2 rejected");
        assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, "3", "Lower number = higher priority", "2", "4", "8", null),
                "mlfqBoost", "Null mlfqBoost rejected");

        // 10.2 Invalid quantum strings rejected with exact field "quantum"
        for (String badQ : List.of("abc", "-1", "0", "", "  ", "1.5")) {
            assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, badQ, "Lower number = higher priority", "2", "4", "8", "20"),
                    "quantum", "Invalid quantum: " + badQ);
        }

        // 10.3 Invalid priorityMode strings rejected with exact field "priorityMode"
        for (String badMode : List.of("abc", "random", "", "  ", "Priority")) {
            assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, "3", badMode, "2", "4", "8", "20"),
                    "priorityMode", "Invalid priorityMode: " + badMode);
        }

        // 10.4 Invalid mlfqQ0 strings rejected with exact field "mlfqQ0"
        for (String badQ0 : List.of("abc", "-1", "0", "", "  ")) {
            assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, "3", "Lower number = higher priority", badQ0, "4", "8", "20"),
                    "mlfqQ0", "Invalid mlfqQ0: " + badQ0);
        }

        // 10.5 Invalid mlfqQ1 strings rejected with exact field "mlfqQ1"
        for (String badQ1 : List.of("abc", "-1", "0", "", "  ")) {
            assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, "3", "Lower number = higher priority", "2", badQ1, "8", "20"),
                    "mlfqQ1", "Invalid mlfqQ1: " + badQ1);
        }

        // 10.6 Invalid mlfqQ2 strings rejected with exact field "mlfqQ2"
        for (String badQ2 : List.of("abc", "-1", "0", "", "  ")) {
            assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, "3", "Lower number = higher priority", "2", "4", badQ2, "20"),
                    "mlfqQ2", "Invalid mlfqQ2: " + badQ2);
        }

        // 10.7 Invalid mlfqBoost strings rejected with exact field "mlfqBoost"
        for (String badBoost : List.of("abc", "-1", "0", "", "  ")) {
            assertFieldRejected(() -> CpuComparisonSnapshot.capture(validJson, "3", "Lower number = higher priority", "2", "4", "8", badBoost),
                    "mlfqBoost", "Invalid mlfqBoost: " + badBoost);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 11. Minimum 4 processes constraint
    // ---------------------------------------------------------------------------------------------
    private static void testMinimumFourProcessesConstraint() {
        System.out.println("--> 11. Testing Minimum 4 Processes Constraint");

        // 0 processes
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("[]"), "processes", "Rejects 0 processes");

        // 1 process
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"P1","arrival":0,"burst":5,"priority":1}]
                """), "processes", "Rejects 1 process");

        // 2 processes
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"P1","arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2}]
                """), "processes", "Rejects 2 processes");

        // 3 processes
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"P1","arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3}]
                """), "processes", "Rejects 3 processes");

        // Exactly 4 processes -> passes
        CpuComparisonSnapshot snap4 = CpuComparisonSnapshot.capture("""
                [{"name":"P1","arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """);
        require(snap4.getProcessCount() == 4, "Accepts exactly 4 processes");
    }

    // ---------------------------------------------------------------------------------------------
    // 12. Shared MAX_PROCESSES (1000 accepted, 1001 rejected at capture without engine run)
    // ---------------------------------------------------------------------------------------------
    private static void testMaxProcessesBudgetBoundary() {
        System.out.println("--> 12. Testing Shared MAX_PROCESSES (1000 accepted, 1001 rejected at capture)");

        // Exactly 1,000 processes accepted at capture
        List<ProcessTask> tasks1000 = new ArrayList<>(1000);
        for (int i = 0; i < 1000; i++) {
            tasks1000.add(new ProcessTask("P" + i, i, 1, 1));
        }
        CpuComparisonSnapshot snap1000 = CpuComparisonSnapshot.fromProcesses(
                tasks1000, 3, "Lower number = higher priority", 2, 4, 8, 20
        );
        require(snap1000.getProcessCount() == 1000, "Snapshot accepts exactly 1,000 processes (MAX_PROCESSES bound)");

        // 1,001 processes rejected at capture
        List<ProcessTask> tasks1001 = new ArrayList<>(1001);
        for (int i = 0; i < 1001; i++) {
            tasks1001.add(new ProcessTask("P" + i, i, 1, 1));
        }
        assertFieldRejected(() -> CpuComparisonSnapshot.fromProcesses(
                tasks1001, 3, "Lower number = higher priority", 2, 4, 8, 20
        ), "processes", "Snapshot rejects 1,001 processes (exceeding MAX_PROCESSES)");
    }

    // ---------------------------------------------------------------------------------------------
    // 13. Strict JSON name typing & validation (numeric, bool, array, null, blank, untrimmed, IDLE, dupes)
    // ---------------------------------------------------------------------------------------------
    private static void testStrictJsonNameTypingAndValidation() {
        System.out.println("--> 13. Testing Strict JSON Name Typing and Validation");

        // Numeric name: {"name": 123}
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":123,"arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].name", "Rejects numeric name: 123");

        // Boolean name: {"name": true}
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":true,"arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].name", "Rejects boolean name: true");

        // Array name: {"name": ["P1"]}
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":["P1"],"arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].name", "Rejects array name: [P1]");

        // Null name: {"name": null}
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":null,"arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].name", "Rejects null name");

        // Blank name: {"name": ""}
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"","arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].name", "Rejects blank name");

        // Untrimmed name: {"name": " P1 "}
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":" P1 ","arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].name", "Rejects untrimmed name: ' P1 '");

        // Newline name: {"name": "P1\nP2"}
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"P1\\nP2","arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].name", "Rejects newline in name");

        // Reserved IDLE name: {"name": "IDLE"}
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"IDLE","arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].name", "Rejects reserved IDLE name");

        // Duplicate name: P1 and P1
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"P1","arrival":0,"burst":5,"priority":1},
                 {"name":"P1","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[1].name", "Rejects duplicate name at processes[1]");
    }

    // ---------------------------------------------------------------------------------------------
    // 14. Strict JSON priority parity (explicit null fails, missing defaults 1, non-int fails)
    // ---------------------------------------------------------------------------------------------
    private static void testStrictJsonPriorityParity() {
        System.out.println("--> 14. Testing Strict JSON Priority Parity");

        // 14.1 Explicit null priority must fail!
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"P1","arrival":0,"burst":5,"priority":null},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].priority", "Rejects explicit null priority at processes[0]");

        // 14.2 Non-integer priority string must fail!
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"P1","arrival":0,"burst":5,"priority":"abc"},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].priority", "Rejects non-integer priority 'abc'");

        // 14.3 Missing priority property defaults to 1 cleanly
        CpuComparisonSnapshot snapMissing = CpuComparisonSnapshot.capture("""
                [{"name":"P1","arrival":0,"burst":5},
                 {"name":"P2","arrival":1,"burst":3},
                 {"name":"P3","arrival":2,"burst":4},
                 {"name":"P4","arrival":3,"burst":2}]
                """);
        require(snapMissing.getProcessCount() == 4, "Missing priority JSON parsed successfully");
        for (CpuComparisonSnapshot.SnapshotProcess p : snapMissing.getSnapshotProcesses()) {
            require(p.priority() == 1, "Missing priority defaulted to 1 for " + p.name());
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 15. Valid names with comma and quote characters
    // ---------------------------------------------------------------------------------------------
    private static void testValidCommaAndQuoteNames() {
        System.out.println("--> 15. Testing Valid Names With Comma and Quote Characters");

        String jsonWithQuotesAndCommas = """
                [
                  {"name":"P,1","arrival":0,"burst":5,"priority":1},
                  {"name":"\\"P2\\"","arrival":1,"burst":3,"priority":2},
                  {"name":"P3-Alpha, Beta","arrival":2,"burst":4,"priority":3},
                  {"name":"P4","arrival":3,"burst":2,"priority":4}
                ]
                """;

        CpuComparisonSnapshot snap = CpuComparisonSnapshot.capture(jsonWithQuotesAndCommas);
        require(snap.getProcessCount() == 4, "Snapshot parsed names with comma and quotes");
        require(snap.getSnapshotProcesses().get(0).name().equals("P,1"), "Preserved comma in name 'P,1'");
        require(snap.getSnapshotProcesses().get(1).name().equals("\"P2\""), "Preserved quotes in name '\"P2\"'");
        require(snap.getSnapshotProcesses().get(2).name().equals("P3-Alpha, Beta"), "Preserved complex name 'P3-Alpha, Beta'");
    }

    // ---------------------------------------------------------------------------------------------
    // 16. Normal input constraints (arrival, burst, timeline overflow)
    // ---------------------------------------------------------------------------------------------
    private static void testNormalInputConstraints() {
        System.out.println("--> 16. Testing Normal Input Constraints (Arrival, Burst, Timeline)");

        // Negative arrival
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"P1","arrival":-1,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].arrival", "Rejects negative arrival");

        // Non-positive burst (0)
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"P1","arrival":0,"burst":0,"priority":1},
                 {"name":"P2","arrival":1,"burst":3,"priority":2},
                 {"name":"P3","arrival":2,"burst":4,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """), "processes[0].burst", "Rejects burst == 0");

        // Timeline overflow
        assertFieldRejected(() -> CpuComparisonSnapshot.capture("""
                [{"name":"P1","arrival":0,"burst":2147483647,"priority":1},
                 {"name":"P2","arrival":1,"burst":10,"priority":2},
                 {"name":"P3","arrival":2,"burst":10,"priority":3},
                 {"name":"P4","arrival":3,"burst":10,"priority":4}]
                """), "processes", "Rejects 32-bit timeline overflow");
    }

    // ---------------------------------------------------------------------------------------------
    // 17. Cancellation between algorithms (no partial list)
    // ---------------------------------------------------------------------------------------------
    private static void testCancellationNoPartialList() {
        System.out.println("--> 17. Testing Cancellation Between Algorithms (No Partial List)");

        AtomicInteger callCount = new AtomicInteger(0);
        AtomicBoolean cancelTrigger = new AtomicBoolean(false);

        CpuComparisonService.AlgorithmScheduler scheduler = req -> {
            int current = callCount.incrementAndGet();
            if (current == 3) {
                cancelTrigger.set(true);
            }
            return new CpuResponse(req.getAlgorithm(), req.getQuantum(), List.of(), List.of(), 5.0, 10.0, 0.5, 10, 8.0, 5.0);
        };

        CpuComparisonService service = new DefaultCpuComparisonService(scheduler);
        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());

        boolean cancelled = false;
        try {
            service.compare(snapshot, cancelTrigger::get);
        } catch (InterruptedException ex) {
            cancelled = true;
        } catch (Exception ex) {
            // Unexpected
        }

        require(cancelled, "Service threw InterruptedException on cancellation");
        require(callCount.get() == 3, "Service halted execution and did not run algorithms 4, 5, 6");
    }

    // ---------------------------------------------------------------------------------------------
    // 18. Algorithm failure isolation (no partial list)
    // ---------------------------------------------------------------------------------------------
    private static void testAlgorithmFailureNoPartialList() {
        System.out.println("--> 18. Testing Algorithm Failure Isolation (No Partial List)");

        CpuComparisonService.AlgorithmScheduler scheduler = req -> {
            if ("Priority".equals(req.getAlgorithm())) {
                throw new IllegalStateException("Simulated engine failure in Priority");
            }
            return new CpuResponse(req.getAlgorithm(), req.getQuantum(), List.of(), List.of(), 5.0, 10.0, 0.5, 10, 8.0, 5.0);
        };

        CpuComparisonService service = new DefaultCpuComparisonService(scheduler);
        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());

        boolean failedWithContext = false;
        try {
            service.compare(snapshot);
        } catch (CpuComparisonException ex) {
            failedWithContext = "Priority".equals(ex.getAlgorithm());
        } catch (Exception ex) {
            // Other
        }

        require(failedWithContext, "Service throws CpuComparisonException with algorithm='Priority' and returns no partial list");
    }

    // ---------------------------------------------------------------------------------------------
    // 19. Competition ranking 1, 1, 3...
    // ---------------------------------------------------------------------------------------------
    private static void testCompetitionRanking113Ties() {
        System.out.println("--> 19. Testing Competition Ranking 1, 1, 3...");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());

        // Construct 6 responses:
        // Alg 0 (FCFS): WT = 4.0
        // Alg 1 (SJF):  WT = 4.0  (tied for 1st)
        // Alg 2 (Prio): WT = 6.0  (should be rank 3, NOT rank 2!)
        // Alg 3 (RR):   WT = 6.0  (tied for 3rd)
        // Alg 4 (SRTF): WT = 6.0  (tied for 3rd)
        // Alg 5 (MLFQ): WT = 10.0 (should be rank 6!)
        List<CpuResponse> mockResponses = List.of(
                mockResponse("FCFS", 4.0, 8.0),
                mockResponse("SJF", 4.0, 8.0),
                mockResponse("Priority", 6.0, 10.0),
                mockResponse("RR", 6.0, 10.0),
                mockResponse("SRTF", 6.0, 10.0),
                mockResponse("MLFQ", 10.0, 15.0)
        );

        CpuComparisonResult result = CpuComparisonResult.build(snapshot, mockResponses);

        CpuAlgorithmMetricEntry fcfs = result.getEntry("FCFS");
        CpuAlgorithmMetricEntry sjf = result.getEntry("SJF");
        CpuAlgorithmMetricEntry prio = result.getEntry("Priority");
        CpuAlgorithmMetricEntry rr = result.getEntry("RR");
        CpuAlgorithmMetricEntry srtf = result.getEntry("SRTF");
        CpuAlgorithmMetricEntry mlfq = result.getEntry("MLFQ");

        require(fcfs.getRank() == 1, "FCFS rank == 1");
        require(sjf.getRank() == 1, "SJF rank == 1 (tied with FCFS)");
        require(prio.getRank() == 3, "Priority rank == 3 (competition 1,1,3!)");
        require(rr.getRank() == 3, "RR rank == 3");
        require(srtf.getRank() == 3, "SRTF rank == 3");
        require(mlfq.getRank() == 6, "MLFQ rank == 6 (competition after 3 tied for 3rd!)");

        // Best badges:
        require(fcfs.isBestWait() && sjf.isBestWait(), "Both FCFS and SJF get bestWait badge");
        require(!prio.isBestWait() && !rr.isBestWait() && !srtf.isBestWait() && !mlfq.isBestWait(), "Others do not get bestWait badge");
    }

    // ---------------------------------------------------------------------------------------------
    // 20. Deterministic stable algorithm order for ties
    // ---------------------------------------------------------------------------------------------
    private static void testDeterministicStableAlgorithmOrderForTies() {
        System.out.println("--> 20. Testing Deterministic Stable Algorithm Order For Ties in Ranked Table");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());

        // All 6 have exact same WT = 5.0
        List<CpuResponse> mockResponses = List.of(
                mockResponse("FCFS", 5.0, 8.0),
                mockResponse("SJF", 5.0, 8.0),
                mockResponse("Priority", 5.0, 8.0),
                mockResponse("RR", 5.0, 8.0),
                mockResponse("SRTF", 5.0, 8.0),
                mockResponse("MLFQ", 5.0, 8.0)
        );

        CpuComparisonResult result = CpuComparisonResult.build(snapshot, mockResponses);
        List<CpuAlgorithmMetricEntry> ranked = result.getRankedEntries();

        // All 6 are tied at rank 1, so table order MUST follow stable algorithm order:
        // FCFS, SJF, Priority, RR, SRTF, MLFQ
        require(ranked.get(0).getAlgorithm().equals("FCFS"), "Tied Ranked[0] == FCFS");
        require(ranked.get(1).getAlgorithm().equals("SJF"), "Tied Ranked[1] == SJF");
        require(ranked.get(2).getAlgorithm().equals("Priority"), "Tied Ranked[2] == Priority");
        require(ranked.get(3).getAlgorithm().equals("RR"), "Tied Ranked[3] == RR");
        require(ranked.get(4).getAlgorithm().equals("SRTF"), "Tied Ranked[4] == SRTF");
        require(ranked.get(5).getAlgorithm().equals("MLFQ"), "Tied Ranked[5] == MLFQ");

        for (CpuAlgorithmMetricEntry e : ranked) {
            require(e.getRank() == 1, "All tied at rank 1");
            require(e.isBestWait(), "All receive bestWait badge on complete tie");
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 21. Tolerance just inside / just outside 1e-9
    // ---------------------------------------------------------------------------------------------
    private static void testToleranceJustInsideAndJustOutside() {
        System.out.println("--> 21. Testing Tolerance Just Inside / Just Outside 1e-9");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());

        // Case A: Just inside tolerance: difference is 0.5e-9 (<= 1e-9) -> TIED!
        List<CpuResponse> insideResponses = List.of(
                mockResponse("FCFS", 5.0, 10.0),
                mockResponse("SJF", 5.0 + 0.5e-9, 10.0),
                mockResponse("Priority", 8.0, 12.0),
                mockResponse("RR", 8.0, 12.0),
                mockResponse("SRTF", 8.0, 12.0),
                mockResponse("MLFQ", 8.0, 12.0)
        );
        CpuComparisonResult insideResult = CpuComparisonResult.build(snapshot, insideResponses);
        require(insideResult.getEntry("FCFS").getRank() == 1, "Inside tol: FCFS rank == 1");
        require(insideResult.getEntry("SJF").getRank() == 1, "Inside tol: SJF rank == 1 (tied with FCFS)");
        require(insideResult.getEntry("Priority").getRank() == 3, "Inside tol: Priority rank == 3");

        // Case B: Just outside tolerance: difference is 1.5e-9 (> 1e-9) -> NOT TIED!
        List<CpuResponse> outsideResponses = List.of(
                mockResponse("FCFS", 5.0, 10.0),
                mockResponse("SJF", 5.0 + 1.5e-9, 10.0),
                mockResponse("Priority", 8.0, 12.0),
                mockResponse("RR", 8.0, 12.0),
                mockResponse("SRTF", 8.0, 12.0),
                mockResponse("MLFQ", 8.0, 12.0)
        );
        CpuComparisonResult outsideResult = CpuComparisonResult.build(snapshot, outsideResponses);
        require(outsideResult.getEntry("FCFS").getRank() == 1, "Outside tol: FCFS rank == 1");
        require(outsideResult.getEntry("SJF").getRank() == 2, "Outside tol: SJF rank == 2 (not tied)");
        require(outsideResult.getEntry("Priority").getRank() == 3, "Outside tol: Priority rank == 3");
    }

    // ---------------------------------------------------------------------------------------------
    // 22. Raw values different but 2-decimal display equal
    // ---------------------------------------------------------------------------------------------
    private static void testRawValuesDifferentButTwoDecimalEqual() {
        System.out.println("--> 22. Testing Raw Values Different But 2-Decimal Display Equal");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());

        // WT_A = 5.001, WT_B = 5.004. Both format to "5.00" in 2-decimal UI!
        // But ranking MUST use raw unrounded WT: 5.001 < 5.004!
        List<CpuResponse> responses = List.of(
                mockResponse("FCFS", 5.001, 10.0),
                mockResponse("SJF", 5.004, 10.0),
                mockResponse("Priority", 6.0, 11.0),
                mockResponse("RR", 7.0, 12.0),
                mockResponse("SRTF", 8.0, 13.0),
                mockResponse("MLFQ", 9.0, 14.0)
        );

        CpuComparisonResult result = CpuComparisonResult.build(snapshot, responses);
        CpuAlgorithmMetricEntry fcfs = result.getEntry("FCFS");
        CpuAlgorithmMetricEntry sjf = result.getEntry("SJF");

        require(fcfs.getRank() == 1, "Raw 5.001 ranks #1");
        require(sjf.getRank() == 2, "Raw 5.004 ranks #2 (NOT tied despite both rounding to 5.00)");
        require(fcfs.isBestWait(), "FCFS has best badge");
        require(!sjf.isBestWait(), "SJF does not have best badge");
    }

    // ---------------------------------------------------------------------------------------------
    // 23. All-zero synthetic metrics without NaN (all rank 1, all best)
    // ---------------------------------------------------------------------------------------------
    private static void testAllZeroSyntheticMetricsWithoutNaN() {
        System.out.println("--> 23. Testing All-Zero Synthetic Metrics Without NaN");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());

        List<CpuResponse> allZeroResponses = List.of(
                mockResponse("FCFS", 0.0, 0.0),
                mockResponse("SJF", 0.0, 0.0),
                mockResponse("Priority", 0.0, 0.0),
                mockResponse("RR", 0.0, 0.0),
                mockResponse("SRTF", 0.0, 0.0),
                mockResponse("MLFQ", 0.0, 0.0)
        );

        CpuComparisonResult result = CpuComparisonResult.build(snapshot, allZeroResponses);
        require(result != null, "Result built for all-zero metrics");

        for (CpuAlgorithmMetricEntry e : result.getChartEntries()) {
            require(!Double.isNaN(e.getAvgWait()), "No NaN in avgWait");
            require(!Double.isNaN(e.getAvgTurnaround()), "No NaN in avgTurnaround");
            require(!Double.isNaN(e.getAvgResponse()), "No NaN in avgResponse");
            require(!Double.isNaN(e.getThroughput()), "No NaN in throughput");
            require(e.getRank() == 1, "All-zero metric has rank == 1");
            require(e.isBestWait(), "All-zero metric has bestWait == true");
            require(e.isBestTurnaround(), "All-zero metric has bestTurnaround == true");
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 24. Chart fixed order vs ranked table order
    // ---------------------------------------------------------------------------------------------
    private static void testChartFixedOrderVsRankedTableOrder(CpuComparisonService service) throws Exception {
        System.out.println("--> 24. Testing Chart Fixed Order vs Ranked Table Order");

        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(fixtureAJson());
        CpuComparisonResult result = service.compare(snapshot);

        // Chart entries: EXACTLY FCFS, SJF, Priority, RR, SRTF, MLFQ
        List<CpuAlgorithmMetricEntry> chart = result.getChartEntries();
        require(chart.size() == 6, "Chart entries has 6 elements");
        require(chart.get(0).getAlgorithm().equals("FCFS"), "Chart[0] == FCFS");
        require(chart.get(1).getAlgorithm().equals("SJF"), "Chart[1] == SJF");
        require(chart.get(2).getAlgorithm().equals("Priority"), "Chart[2] == Priority");
        require(chart.get(3).getAlgorithm().equals("RR"), "Chart[3] == RR");
        require(chart.get(4).getAlgorithm().equals("SRTF"), "Chart[4] == SRTF");
        require(chart.get(5).getAlgorithm().equals("MLFQ"), "Chart[5] == MLFQ");

        // Ranked table: sorted by rank ascending, then stable index
        List<CpuAlgorithmMetricEntry> table = result.getRankedEntries();
        require(table.size() == 6, "Table entries has 6 elements");
        for (int i = 0; i < 5; i++) {
            int rankCurr = table.get(i).getRank();
            int rankNext = table.get(i + 1).getRank();
            require(rankCurr <= rankNext, "Ranked table order is monotonically non-decreasing in rank");
            if (rankCurr == rankNext) {
                require(table.get(i).getStableIndex() < table.get(i + 1).getStableIndex(),
                        "Ranked table ties preserve stable algorithm order");
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 25. Rejection of non-finite or negative metrics
    // ---------------------------------------------------------------------------------------------
    private static void testRejectionOfInvalidMetrics() {
        System.out.println("--> 25. Testing Rejection of Non-Finite or Negative Metrics");

        // NaN
        rejectMetric(() -> new CpuAlgorithmMetricEntry("FCFS", 0, Double.NaN, 10.0, 5.0, 10.0, 1.0, 10, 1, false, false),
                "Rejects NaN metric");

        // Infinity
        rejectMetric(() -> new CpuAlgorithmMetricEntry("FCFS", 0, 5.0, Double.POSITIVE_INFINITY, 5.0, 10.0, 1.0, 10, 1, false, false),
                "Rejects Infinite metric");

        // Negative
        rejectMetric(() -> new CpuAlgorithmMetricEntry("FCFS", 0, -1.0, 10.0, 5.0, 10.0, 1.0, 10, 1, false, false),
                "Rejects negative metric");

        // Negative makespan
        rejectMetric(() -> new CpuAlgorithmMetricEntry("FCFS", 0, 5.0, 10.0, 5.0, 10.0, 1.0, -5, 1, false, false),
                "Rejects negative makespan");

        // Invalid rank < 1
        rejectMetric(() -> new CpuAlgorithmMetricEntry("FCFS", 0, 5.0, 10.0, 5.0, 10.0, 1.0, 10, 0, false, false),
                "Rejects rank < 1");
    }

    private static void rejectMetric(Runnable action, String label) {
        checks++;
        boolean failed = false;
        try {
            action.run();
        } catch (IllegalArgumentException ex) {
            failed = true;
        }
        if (!failed) {
            throw new AssertionError("Expected IllegalArgumentException for: " + label);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Helper Mock
    // ---------------------------------------------------------------------------------------------
    private static CpuResponse mockResponse(String alg, double avgWait, double avgTat) {
        return new CpuResponse(
                alg,
                3,
                List.of(),
                List.of(),
                avgWait,
                avgTat + 2.0, // CT distinct from TAT
                0.5,
                20,
                avgTat,       // Actual TAT
                avgWait * 0.8 // Actual RT distinct from WT
        );
    }
}
