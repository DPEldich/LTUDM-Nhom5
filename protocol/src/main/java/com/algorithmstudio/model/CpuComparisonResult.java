package com.algorithmstudio.model;

import com.algorithmstudio.service.cpu.CpuComparisonException;
import com.algorithmstudio.service.cpu.CpuComparisonSnapshot;

import java.io.Serializable;
import java.util.*;

/**
 * Immutable result of a 6-algorithm CPU scheduling comparison.
 * Contains the evaluated snapshot and metric entries organized for both UI chart rendering
 * (fixed stable algorithm order) and ranked comparison table presentation
 * (competition ranking 1, 1, 3... with stable algorithm tie-breaking).
 *
 * <p>Ranking Specification:
 * <ul>
 *   <li>Primary criterion: Raw unrounded Average Waiting Time (Avg WT).</li>
 *   <li>Competition ranking: Standard competition ranking ("1224" / "113").</li>
 *   <li>Floating-point tolerance: 1e-9. Exact sort is performed first, followed by explicit
 *       tolerance grouping against a group tie anchor.</li>
 *   <li>Tie Anchor Rule: In the sorted list of raw WT values, the first element of each tie group
 *       establishes the anchor WT. Any subsequent element with {@code currentWT - anchorWT <= 1e-9}
 *       shares the group's competition rank. When an element exceeds the anchor by &gt; 1e-9, a new
 *       group starts with that element as the new anchor and its competition rank equals its 1-based index.</li>
 *   <li>Deterministic tie-breaking: Within identical ranks, entries in the ranked table are ordered
 *       deterministically by stable algorithm order (FCFS, SJF, Priority, RR, SRTF, MLFQ).</li>
 *   <li>Best badges: All algorithms tying for minimum Avg WT (within 1e-9) receive the bestWait badge.
 *       All algorithms tying for minimum Avg TAT (within 1e-9) receive the bestTurnaround badge.</li>
 * </ul>
 */
public final class CpuComparisonResult implements Serializable {

    public static final double RANKING_TOLERANCE = 1e-9;

    private final CpuComparisonSnapshot snapshot;
    private final List<CpuAlgorithmMetricEntry> chartEntries;
    private final List<CpuAlgorithmMetricEntry> rankedEntries;
    private final Map<String, CpuAlgorithmMetricEntry> entryByAlgorithm;
    private final double minWait;
    private final double minTurnaround;
    private final double maxWait;
    private final double maxTurnaround;

    private CpuComparisonResult(
            CpuComparisonSnapshot snapshot,
            List<CpuAlgorithmMetricEntry> chartEntries,
            List<CpuAlgorithmMetricEntry> rankedEntries,
            double minWait,
            double minTurnaround,
            double maxWait,
            double maxTurnaround) {

        this.snapshot = Objects.requireNonNull(snapshot, "snapshot không được null.");
        this.chartEntries = Collections.unmodifiableList(new ArrayList<>(chartEntries));
        this.rankedEntries = Collections.unmodifiableList(new ArrayList<>(rankedEntries));

        Map<String, CpuAlgorithmMetricEntry> map = new LinkedHashMap<>();
        for (CpuAlgorithmMetricEntry e : chartEntries) {
            map.put(e.getAlgorithm(), e);
        }
        this.entryByAlgorithm = Collections.unmodifiableMap(map);

        this.minWait = minWait;
        this.minTurnaround = minTurnaround;
        this.maxWait = maxWait;
        this.maxTurnaround = maxTurnaround;
    }

    /**
     * Pure restoration factory for deserialization without re-running engine calculations.
     * Preserves exact transmitted ranks, tie groups, best badges, and snapshot.
     */
    public static CpuComparisonResult restore(
            CpuComparisonSnapshot snapshot,
            List<CpuAlgorithmMetricEntry> chartEntries,
            List<CpuAlgorithmMetricEntry> rankedEntries,
            double minWait,
            double minTurnaround,
            double maxWait,
            double maxTurnaround) {
        return new CpuComparisonResult(snapshot, chartEntries, rankedEntries, minWait, minTurnaround, maxWait, maxTurnaround);
    }

    /**
     * Builds a comparison result from an evaluated snapshot and exactly 6 CpuResponse objects
     * corresponding to the stable algorithm sequence: FCFS, SJF, Priority, RR, SRTF, MLFQ.
     */
    public static CpuComparisonResult build(CpuComparisonSnapshot snapshot, List<CpuResponse> responses) {
        if (snapshot == null) {
            throw new CpuComparisonException("CpuComparisonSnapshot không được null.", "snapshot");
        }
        if (responses == null || responses.size() != CpuComparisonSnapshot.STABLE_ALGORITHMS.size()) {
            int sz = responses == null ? 0 : responses.size();
            throw new CpuComparisonException("Danh sách kết quả so sánh phải có đúng "
                    + CpuComparisonSnapshot.STABLE_ALGORITHMS.size() + " phần tử (nhận được: " + sz + ").");
        }

        List<CpuAlgorithmMetricEntry> rawEntries = new ArrayList<>(responses.size());
        double minWT = Double.POSITIVE_INFINITY;
        double minTAT = Double.POSITIVE_INFINITY;
        double maxWT = 0.0;
        double maxTAT = 0.0;

        for (int i = 0; i < responses.size(); i++) {
            String expectedAlg = CpuComparisonSnapshot.STABLE_ALGORITHMS.get(i);
            CpuResponse res = responses.get(i);
            if (res == null) {
                throw new CpuComparisonException("Kết quả lập lịch của thuật toán " + expectedAlg + " bị null.", null, expectedAlg, null);
            }

            // CRITICAL: avgTurnaround is TAT, avgCompletion is CT. Never confuse them!
            // avgResponse is RT, avgWait is WT. Never replace RT with WT!
            double wt = res.getAvgWait();
            double tat = res.getAvgTurnaround();
            double rt = res.getAvgResponse();
            double ct = res.getAvgCompletion();
            double tp = res.getThroughput();
            int ms = res.getMakespan();

            CpuAlgorithmMetricEntry raw = CpuAlgorithmMetricEntry.ofRaw(
                    expectedAlg,
                    i,
                    wt,
                    tat,
                    rt,
                    ct,
                    tp,
                    ms
            );
            rawEntries.add(raw);

            if (wt < minWT) minWT = wt;
            if (tat < minTAT) minTAT = tat;
            if (wt > maxWT) maxWT = wt;
            if (tat > maxTAT) maxTAT = tat;
        }

        // If all metrics are zero, minWT and minTAT are 0.0 without NaN
        if (Double.isInfinite(minWT)) minWT = 0.0;
        if (Double.isInfinite(minTAT)) minTAT = 0.0;

        // Step 1: Sort by exact raw avgWait ascending, breaking ties by stable index
        List<CpuAlgorithmMetricEntry> sortedByWait = new ArrayList<>(rawEntries);
        sortedByWait.sort(Comparator
                .comparingDouble(CpuAlgorithmMetricEntry::getAvgWait)
                .thenComparingInt(CpuAlgorithmMetricEntry::getStableIndex)
        );

        // Step 2: Assign competition ranks (1, 1, 3...) using explicit tolerance grouping with tie anchor
        int[] ranks = new int[sortedByWait.size()];
        double anchorWT = sortedByWait.get(0).getAvgWait();
        int groupRank = 1;
        ranks[0] = 1;

        for (int i = 1; i < sortedByWait.size(); i++) {
            double currentWT = sortedByWait.get(i).getAvgWait();
            if (currentWT - anchorWT <= RANKING_TOLERANCE) {
                // Within tolerance of group anchor -> identical competition rank
                ranks[i] = groupRank;
            } else {
                // Exceeds anchor tolerance -> start new group anchored at currentWT
                anchorWT = currentWT;
                groupRank = i + 1; // 1-based competition rank
                ranks[i] = groupRank;
            }
        }

        // Step 3: Apply rankings and best badges to entries
        Map<String, CpuAlgorithmMetricEntry> rankedMap = new HashMap<>();
        for (int i = 0; i < sortedByWait.size(); i++) {
            CpuAlgorithmMetricEntry orig = sortedByWait.get(i);
            int rank = ranks[i];
            boolean bestWait = (orig.getAvgWait() - minWT <= RANKING_TOLERANCE);
            boolean bestTAT = (orig.getAvgTurnaround() - minTAT <= RANKING_TOLERANCE);

            CpuAlgorithmMetricEntry finalized = orig.withRanking(rank, bestWait, bestTAT);
            rankedMap.put(finalized.getAlgorithm(), finalized);
        }

        // Step 4: Build chartEntries in FIXED stable algorithm order
        List<CpuAlgorithmMetricEntry> chartList = new ArrayList<>(CpuComparisonSnapshot.STABLE_ALGORITHMS.size());
        for (String alg : CpuComparisonSnapshot.STABLE_ALGORITHMS) {
            chartList.add(rankedMap.get(alg));
        }

        // Step 5: Build rankedEntries sorted by rank ascending, then stable index ascending
        List<CpuAlgorithmMetricEntry> tableList = new ArrayList<>(chartList);
        tableList.sort(Comparator
                .comparingInt(CpuAlgorithmMetricEntry::getRank)
                .thenComparingInt(CpuAlgorithmMetricEntry::getStableIndex)
        );

        return new CpuComparisonResult(snapshot, chartList, tableList, minWT, minTAT, maxWT, maxTAT);
    }

    public CpuComparisonSnapshot getSnapshot() {
        return snapshot;
    }

    /**
     * Exactly 6 entries in FIXED stable order: FCFS, SJF, Priority, RR, SRTF, MLFQ.
     * Suitable for horizontal chart cards.
     */
    public List<CpuAlgorithmMetricEntry> getChartEntries() {
        return chartEntries;
    }

    /**
     * Exactly 6 entries sorted by competition rank ascending, breaking ties by stable algorithm index.
     * Suitable for the 6-row comparison table.
     */
    public List<CpuAlgorithmMetricEntry> getRankedEntries() {
        return rankedEntries;
    }

    public CpuAlgorithmMetricEntry getEntry(String algorithm) {
        if (algorithm == null) return null;
        String norm = CpuComparisonSnapshot.normalizeAlgorithmId(algorithm);
        return entryByAlgorithm.get(norm);
    }

    public List<CpuAlgorithmMetricEntry> getBestWaitEntries() {
        return chartEntries.stream().filter(CpuAlgorithmMetricEntry::isBestWait).toList();
    }

    public List<CpuAlgorithmMetricEntry> getBestTurnaroundEntries() {
        return chartEntries.stream().filter(CpuAlgorithmMetricEntry::isBestTurnaround).toList();
    }

    public double getMinWait() {
        return minWait;
    }

    public double getMinTurnaround() {
        return minTurnaround;
    }

    public double getMaxWait() {
        return maxWait;
    }

    public double getMaxTurnaround() {
        return maxTurnaround;
    }
}
