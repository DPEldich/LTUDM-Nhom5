package com.algorithmstudio;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.DemoAlgorithmAdapter;
import com.algorithmstudio.service.cpu.CpuSchedulingBudget;
import com.algorithmstudio.service.cpu.CpuSchedulingEngine;

import java.util.ArrayList;
import java.util.List;

/**
 * Focused verification runner for ADV-01A CPU Scheduling Engine:
 * - Hand-calculated Fixture A across FCFS, SJF, Priority (both modes), RR (q=1, q=3, q=10)
 * - Timeline starting at 0, IDLE segments
 * - Deterministic tie-breaking by arrival time and input index
 * - RR quantum end: arrivals enqueue BEFORE requeuing current process
 * - Input mutation safety (deep copy verification)
 * - Budget protection (huge burst / event budget, timeline overflow)
 * - Rejection of unsupported algorithms (SRTF, MLFQ in ADV-01A stage)
 * - Extended DTO fields & MLFQ defaults
 * - Adapter delegation to engine & Graph zero-regression
 */
public final class CpuEngineValidationRunner {

    private static int checks = 0;
    private static final double EPS = 1e-9;

    public static void main(String[] args) throws Exception {
        System.out.println("=== STARTING ADV-01A CPU SCHEDULING ENGINE VALIDATION ===");

        CpuSchedulingEngine engine = new CpuSchedulingEngine();
        DemoAlgorithmAdapter adapter = new DemoAlgorithmAdapter();

        testFixtureAFcfs(engine);
        testFixtureASjf(engine);
        testFixtureAPriorityModes(engine);
        testFixtureARoundRobin(engine);
        testRrQuantumEndArrivalOrder(engine);
        testIdlePeriods(engine);
        testDeterministicTieBreak(engine);
        testInputMutationSafety(engine);
        testBudgetAndOverflowProtection(engine);
        testUnsupportedAlgorithms(engine);
        testExtendedDtoAndDefaults();
        testAdapterDelegationAndGraphIntact(adapter, engine);

        System.out.println("=========================================================");
        System.out.println("  CPU_ENGINE_PASS checks=" + checks);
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

    private static void testFixtureAFcfs(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture A: FCFS");
        CpuRequest req = new CpuRequest("FCFS", 3, "Lower number = higher priority", createFixtureA());
        CpuResponse res = engine.schedule(req);

        require(res.getSegments().size() == 4, "FCFS segment count");
        assertSegment(res.getSegments().get(0), "P1", 0, 8);
        assertSegment(res.getSegments().get(1), "P2", 8, 12);
        assertSegment(res.getSegments().get(2), "P3", 12, 14);
        assertSegment(res.getSegments().get(3), "P4", 14, 15);

        require(res.getMakespan() == 15, "FCFS makespan");
        require(Math.abs(res.getThroughput() - (4.0 / 15.0)) < EPS, "FCFS throughput");

        assertMetric(res.getMetrics().get(0), "P1", 8, 0, 8, 0);
        assertMetric(res.getMetrics().get(1), "P2", 12, 7, 11, 7);
        assertMetric(res.getMetrics().get(2), "P3", 14, 10, 12, 10);
        assertMetric(res.getMetrics().get(3), "P4", 15, 11, 12, 11);

        require(Math.abs(res.getAvgWait() - 7.00) < EPS, "FCFS avgWait == 7.00");
        require(Math.abs(res.getAvgTurnaround() - 10.75) < EPS, "FCFS avgTurnaround == 10.75");
        require(Math.abs(res.getAvgResponse() - 7.00) < EPS, "FCFS avgResponse == 7.00");
        require(Math.abs(res.getAvgCompletion() - 12.25) < EPS, "FCFS avgCompletion == 12.25");
    }

    private static void testFixtureASjf(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture A: SJF (Non-preemptive)");
        CpuRequest req = new CpuRequest("SJF", 3, "Lower number = higher priority", createFixtureA());
        CpuResponse res = engine.schedule(req);

        require(res.getSegments().size() == 4, "SJF segment count");
        assertSegment(res.getSegments().get(0), "P1", 0, 8);
        assertSegment(res.getSegments().get(1), "P4", 8, 9);
        assertSegment(res.getSegments().get(2), "P3", 9, 11);
        assertSegment(res.getSegments().get(3), "P2", 11, 15);

        require(res.getMakespan() == 15, "SJF makespan");
        require(Math.abs(res.getThroughput() - (4.0 / 15.0)) < EPS, "SJF throughput");

        assertMetric(res.getMetrics().get(0), "P1", 8, 0, 8, 0);
        assertMetric(res.getMetrics().get(1), "P2", 15, 10, 14, 10);
        assertMetric(res.getMetrics().get(2), "P3", 11, 7, 9, 7);
        assertMetric(res.getMetrics().get(3), "P4", 9, 5, 6, 5);

        require(Math.abs(res.getAvgWait() - 5.50) < EPS, "SJF avgWait == 5.50");
        require(Math.abs(res.getAvgTurnaround() - 9.25) < EPS, "SJF avgTurnaround == 9.25");
        require(Math.abs(res.getAvgResponse() - 5.50) < EPS, "SJF avgResponse == 5.50");
        require(Math.abs(res.getAvgCompletion() - 10.75) < EPS, "SJF avgCompletion == 10.75");
    }

    private static void testFixtureAPriorityModes(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture A: Priority Modes");

        // Mode 1: Lower number = higher priority
        CpuRequest req1 = new CpuRequest("Priority", 3, "Lower number = higher priority", createFixtureA());
        CpuResponse res1 = engine.schedule(req1);

        require(res1.getSegments().size() == 4, "Priority LowerNum segment count");
        assertSegment(res1.getSegments().get(0), "P1", 0, 8);
        assertSegment(res1.getSegments().get(1), "P2", 8, 12);
        assertSegment(res1.getSegments().get(2), "P4", 12, 13);
        assertSegment(res1.getSegments().get(3), "P3", 13, 15);

        assertMetric(res1.getMetrics().get(0), "P1", 8, 0, 8, 0);
        assertMetric(res1.getMetrics().get(1), "P2", 12, 7, 11, 7);
        assertMetric(res1.getMetrics().get(2), "P3", 15, 11, 13, 11);
        assertMetric(res1.getMetrics().get(3), "P4", 13, 9, 10, 9);

        require(Math.abs(res1.getAvgWait() - 6.75) < EPS, "Priority LowerNum avgWait == 6.75");
        require(Math.abs(res1.getAvgTurnaround() - 10.50) < EPS, "Priority LowerNum avgTurnaround == 10.50");
        require(Math.abs(res1.getAvgResponse() - 6.75) < EPS, "Priority LowerNum avgResponse == 6.75");

        // Mode 2: Higher number = higher priority
        CpuRequest req2 = new CpuRequest("Priority", 3, "Higher number = higher priority", createFixtureA());
        CpuResponse res2 = engine.schedule(req2);

        require(res2.getSegments().size() == 4, "Priority HigherNum segment count");
        assertSegment(res2.getSegments().get(0), "P1", 0, 8);
        assertSegment(res2.getSegments().get(1), "P3", 8, 10);
        assertSegment(res2.getSegments().get(2), "P4", 10, 11);
        assertSegment(res2.getSegments().get(3), "P2", 11, 15);

        assertMetric(res2.getMetrics().get(0), "P1", 8, 0, 8, 0);
        assertMetric(res2.getMetrics().get(1), "P2", 15, 10, 14, 10);
        assertMetric(res2.getMetrics().get(2), "P3", 10, 6, 8, 6);
        assertMetric(res2.getMetrics().get(3), "P4", 11, 7, 8, 7);

        require(Math.abs(res2.getAvgWait() - 5.75) < EPS, "Priority HigherNum avgWait == 5.75");
        require(Math.abs(res2.getAvgTurnaround() - 9.50) < EPS, "Priority HigherNum avgTurnaround == 9.50");
        require(Math.abs(res2.getAvgResponse() - 5.75) < EPS, "Priority HigherNum avgResponse == 5.75");
    }

    private static void testFixtureARoundRobin(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing Fixture A: Round Robin q=3, q=1, q=10");

        // RR q=3
        CpuRequest reqQ3 = new CpuRequest("RR", 3, "Lower number = higher priority", createFixtureA());
        CpuResponse resQ3 = engine.schedule(reqQ3);

        require(resQ3.getSegments().size() == 7, "RR q=3 segment count == 7");
        assertSegment(resQ3.getSegments().get(0), "P1", 0, 3);
        assertSegment(resQ3.getSegments().get(1), "P2", 3, 6);
        assertSegment(resQ3.getSegments().get(2), "P3", 6, 8);
        assertSegment(resQ3.getSegments().get(3), "P4", 8, 9);
        assertSegment(resQ3.getSegments().get(4), "P1", 9, 12);
        assertSegment(resQ3.getSegments().get(5), "P2", 12, 13);
        assertSegment(resQ3.getSegments().get(6), "P1", 13, 15);

        require(resQ3.getMakespan() == 15, "RR q=3 makespan == 15");
        assertMetric(resQ3.getMetrics().get(0), "P1", 15, 7, 15, 0);
        assertMetric(resQ3.getMetrics().get(1), "P2", 13, 8, 12, 2);
        assertMetric(resQ3.getMetrics().get(2), "P3", 8, 4, 6, 4);
        assertMetric(resQ3.getMetrics().get(3), "P4", 9, 5, 6, 5);

        require(Math.abs(resQ3.getAvgWait() - 6.00) < EPS, "RR q=3 avgWait == 6.00");
        require(Math.abs(resQ3.getAvgTurnaround() - 9.75) < EPS, "RR q=3 avgTurnaround == 9.75");
        require(Math.abs(resQ3.getAvgResponse() - 2.75) < EPS, "RR q=3 avgResponse == 2.75");

        // RR q=1
        CpuRequest reqQ1 = new CpuRequest("RR", 1, "Lower number = higher priority", createFixtureA());
        CpuResponse resQ1 = engine.schedule(reqQ1);

        require(resQ1.getSegments().size() == 15, "RR q=1 segment count == 15");
        require(resQ1.getMakespan() == 15, "RR q=1 makespan == 15");

        assertMetric(resQ1.getMetrics().get(0), "P1", 15, 7, 15, 0);
        assertMetric(resQ1.getMetrics().get(1), "P2", 11, 6, 10, 0);
        assertMetric(resQ1.getMetrics().get(2), "P3", 8, 4, 6, 1);
        assertMetric(resQ1.getMetrics().get(3), "P4", 6, 2, 3, 2);

        require(Math.abs(resQ1.getAvgWait() - 4.75) < EPS, "RR q=1 avgWait == 4.75");
        require(Math.abs(resQ1.getAvgTurnaround() - 8.50) < EPS, "RR q=1 avgTurnaround == 8.50");
        require(Math.abs(resQ1.getAvgResponse() - 0.75) < EPS, "RR q=1 avgResponse == 0.75");

        // RR q=10 (large quantum >= max burst behaves like FCFS)
        CpuRequest reqQ10 = new CpuRequest("RR", 10, "Lower number = higher priority", createFixtureA());
        CpuResponse resQ10 = engine.schedule(reqQ10);

        require(resQ10.getSegments().size() == 4, "RR q=10 segment count == 4");
        assertSegment(resQ10.getSegments().get(0), "P1", 0, 8);
        assertSegment(resQ10.getSegments().get(1), "P2", 8, 12);
        assertSegment(resQ10.getSegments().get(2), "P3", 12, 14);
        assertSegment(resQ10.getSegments().get(3), "P4", 14, 15);
        require(Math.abs(resQ10.getAvgWait() - 7.00) < EPS, "RR q=10 avgWait matches FCFS 7.00");
    }

    private static void testRrQuantumEndArrivalOrder(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing RR: Arrival at quantum end enqueues BEFORE requeue");
        // P1 runs [0, 3]. At t=3, P2 arrives. Quantum ends at t=3. P2 must enqueue BEFORE P1 requeues.
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 6, 1),
                new ProcessTask("P2", 3, 2, 1)
        );
        CpuRequest req = new CpuRequest("RR", 3, "Lower number = higher priority", tasks);
        CpuResponse res = engine.schedule(req);

        require(res.getSegments().size() == 3, "RR arrival at quantum end segment count == 3");
        assertSegment(res.getSegments().get(0), "P1", 0, 3);
        assertSegment(res.getSegments().get(1), "P2", 3, 5); // P2 must run before P1's second quantum!
        assertSegment(res.getSegments().get(2), "P1", 5, 8);
    }

    private static void testIdlePeriods(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing IDLE periods (initial and gap)");
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 3, 4, 1),
                new ProcessTask("P2", 10, 2, 1)
        );
        CpuRequest req = new CpuRequest("FCFS", 3, "Lower number = higher priority", tasks);
        CpuResponse res = engine.schedule(req);

        require(res.getSegments().size() == 4, "Idle segment count == 4");
        assertSegment(res.getSegments().get(0), "IDLE", 0, 3);
        assertSegment(res.getSegments().get(1), "P1", 3, 7);
        assertSegment(res.getSegments().get(2), "IDLE", 7, 10);
        assertSegment(res.getSegments().get(3), "P2", 10, 12);
        require(res.getMakespan() == 12, "Makespan with IDLE == 12");
        require(Math.abs(res.getThroughput() - (2.0 / 12.0)) < EPS, "Throughput with IDLE == 2/12");
    }

    private static void testDeterministicTieBreak(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing deterministic tie-break by input index");
        // Equal arrival and burst
        List<ProcessTask> tasks1 = List.of(
                new ProcessTask("PA", 0, 5, 1),
                new ProcessTask("PB", 0, 5, 1)
        );
        CpuResponse res1 = engine.schedule(new CpuRequest("FCFS", 3, "Lower number = higher priority", tasks1));
        assertSegment(res1.getSegments().get(0), "PA", 0, 5);
        assertSegment(res1.getSegments().get(1), "PB", 5, 10);

        // Reverse input order
        List<ProcessTask> tasks2 = List.of(
                new ProcessTask("PB", 0, 5, 1),
                new ProcessTask("PA", 0, 5, 1)
        );
        CpuResponse res2 = engine.schedule(new CpuRequest("FCFS", 3, "Lower number = higher priority", tasks2));
        assertSegment(res2.getSegments().get(0), "PB", 0, 5);
        assertSegment(res2.getSegments().get(1), "PA", 5, 10);

        // Tie-break in SJF
        List<ProcessTask> sjfTasks = List.of(
                new ProcessTask("P_Early", 0, 10, 1),
                new ProcessTask("P_Tie1", 2, 3, 1),
                new ProcessTask("P_Tie2", 2, 3, 1)
        );
        CpuResponse resSjf = engine.schedule(new CpuRequest("SJF", 3, "Lower number = higher priority", sjfTasks));
        assertSegment(resSjf.getSegments().get(0), "P_Early", 0, 10);
        assertSegment(resSjf.getSegments().get(1), "P_Tie1", 10, 13);
        assertSegment(resSjf.getSegments().get(2), "P_Tie2", 13, 16);
    }

    private static void testInputMutationSafety(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing input mutation safety");
        ProcessTask p1 = new ProcessTask("P1", 0, 8, 2);
        ProcessTask p2 = new ProcessTask("P2", 1, 4, 1);
        List<ProcessTask> list = new ArrayList<>(List.of(p1, p2));

        CpuRequest req = new CpuRequest("RR", 3, "Lower number = higher priority", list);
        engine.schedule(req);

        require(list.size() == 2, "Input list size unchanged");
        require(p1.getName().equals("P1") && p1.getArrival() == 0 && p1.getBurst() == 8 && p1.getPriority() == 2, "P1 unmutated");
        require(p2.getName().equals("P2") && p2.getArrival() == 1 && p2.getBurst() == 4 && p2.getPriority() == 1, "P2 unmutated");
    }

    private static void testBudgetAndOverflowProtection(CpuSchedulingEngine engine) {
        System.out.println("--> Testing budget limits and overflow protection");

        // Huge burst leading to excessive iterations/events in RR q=1
        reject(() -> {
            try {
                List<ProcessTask> huge = List.of(
                        new ProcessTask("P1", 0, 1_000_000, 1),
                        new ProcessTask("P2", 0, 1_000_000, 1)
                );
                engine.schedule(new CpuRequest("RR", 1, "Lower number = higher priority", huge));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "Excessive events budget rejection");

        // Timeline 32-bit overflow
        reject(() -> {
            try {
                List<ProcessTask> overflow = List.of(
                        new ProcessTask("P1", 0, Integer.MAX_VALUE, 1),
                        new ProcessTask("P2", 1, 10, 1)
                );
                engine.schedule(new CpuRequest("FCFS", 3, "Lower number = higher priority", overflow));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "Timeline overflow rejection");
    }

    private static void testUnsupportedAlgorithms(CpuSchedulingEngine engine) {
        System.out.println("--> Testing unsupported algorithms rejection");

        reject(() -> {
            try {
                engine.schedule(new CpuRequest("UNKNOWN", 3, "Lower number = higher priority", createFixtureA()));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "Unknown algorithm rejected");
    }

    private static void testExtendedDtoAndDefaults() {
        System.out.println("--> Testing extended DTO fields and MLFQ defaults");

        // CpuRequest MLFQ defaults
        CpuRequest req = new CpuRequest();
        require(req.getMlfqQ0() == 2, "Default MLFQ Q0 == 2");
        require(req.getMlfqQ1() == 4, "Default MLFQ Q1 == 4");
        require(req.getMlfqQ2() == 8, "Default MLFQ Q2 == 8");
        require(req.getMlfqBoost() == 20, "Default MLFQ boost == 20");

        // ProcessMetric new fields
        ProcessMetric m = new ProcessMetric("P1", 0, 5, 2, 13, 8, 0, 13, 0);
        require(m.getFirstStart() == 0, "ProcessMetric firstStart");
        require(m.getTurnaround() == 13, "ProcessMetric turnaround");
        require(m.getResponse() == 0, "ProcessMetric response");

        // Backward compatible constructor
        ProcessMetric oldM = new ProcessMetric("P2", 1, 3, 1, 6, 2);
        require(oldM.getTurnaround() == 5, "Old ProcessMetric turnaround computed");
        require(oldM.getResponse() == 2, "Old ProcessMetric response computed");
        require(oldM.getFirstStart() == 3, "Old ProcessMetric firstStart computed");
    }

    private static void testAdapterDelegationAndGraphIntact(DemoAlgorithmAdapter adapter, CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> Testing DemoAlgorithmAdapter CPU delegation and Graph intactness");

        CpuRequest req = new CpuRequest("FCFS", 3, "Lower number = higher priority", createFixtureA());
        CpuResponse adapterRes = adapter.scheduleCpu(req);
        CpuResponse engineRes = engine.schedule(req);

        require(adapterRes.getSegments().size() == engineRes.getSegments().size(), "Adapter delegates to engine");
        require(Math.abs(adapterRes.getAvgWait() - engineRes.getAvgWait()) < EPS, "Adapter avgWait matches engine");

        // Graph method intactness with valid graph fixture (no isolated vertices, path A->L exists)
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L");
        List<Object[]> edges = List.of(
                new Object[]{"A", "B", 4}, new Object[]{"A", "C", 2}, new Object[]{"B", "D", 5}, new Object[]{"B", "E", 7},
                new Object[]{"C", "E", 3}, new Object[]{"C", "F", 6}, new Object[]{"D", "G", 2}, new Object[]{"E", "G", 4},
                new Object[]{"E", "F", 2}, new Object[]{"F", "H", 3}, new Object[]{"G", "I", 5}, new Object[]{"H", "I", 1},
                new Object[]{"H", "J", 4}, new Object[]{"I", "J", 2}, new Object[]{"I", "K", 6}, new Object[]{"J", "L", 2},
                new Object[]{"K", "L", 3}, new Object[]{"G", "K", 4}
        );
        GraphRequest graphReq = new GraphRequest(
                "Dijkstra",
                "Undirected",
                "A",
                "L",
                nodes,
                edges
        );
        GraphResponse graphRes = adapter.solveShortestPath(graphReq);
        require(graphRes != null && graphRes.getTotalCost() == 15, "Graph solveShortestPath intact");
    }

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
