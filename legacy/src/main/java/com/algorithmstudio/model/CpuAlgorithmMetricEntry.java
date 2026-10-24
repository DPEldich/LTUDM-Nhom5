package com.algorithmstudio.model;

import java.io.Serializable;
import java.util.Objects;

/**
 * Immutable scalar metrics entry for a single CPU scheduling algorithm in comparison.
 * Contains raw unrounded simulation metrics, competition rank (1, 1, 3...), and best badges.
 *
 * <p>Invariant:
 * <ul>
 *   <li>All scalar metrics must be finite and non-negative.</li>
 *   <li>Rank must be &gt;= 1.</li>
 *   <li>avgTurnaround is the actual Average Turnaround Time (TAT), never Average Completion (CT).</li>
 *   <li>avgResponse is the actual Average Response Time (RT), never Average Waiting Time (WT).</li>
 * </ul>
 */
public final class CpuAlgorithmMetricEntry implements Serializable {

    private final String algorithm;
    private final int stableIndex;
    private final double avgWait;
    private final double avgTurnaround;
    private final double avgResponse;
    private final double avgCompletion;
    private final double throughput;
    private final int makespan;
    private final int rank;
    private final boolean bestWait;
    private final boolean bestTurnaround;

    public CpuAlgorithmMetricEntry(
            String algorithm,
            int stableIndex,
            double avgWait,
            double avgTurnaround,
            double avgResponse,
            double avgCompletion,
            double throughput,
            int makespan,
            int rank,
            boolean bestWait,
            boolean bestTurnaround) {

        if (algorithm == null || algorithm.isBlank()) {
            throw new IllegalArgumentException("algorithm không được để trống.");
        }
        validateMetric("avgWait", avgWait);
        validateMetric("avgTurnaround", avgTurnaround);
        validateMetric("avgResponse", avgResponse);
        validateMetric("avgCompletion", avgCompletion);
        validateMetric("throughput", throughput);
        if (makespan < 0) {
            throw new IllegalArgumentException("makespan không được âm: " + makespan);
        }
        if (rank < 1) {
            throw new IllegalArgumentException("rank phải >= 1: " + rank);
        }

        this.algorithm = algorithm.trim();
        this.stableIndex = stableIndex;
        this.avgWait = avgWait;
        this.avgTurnaround = avgTurnaround;
        this.avgResponse = avgResponse;
        this.avgCompletion = avgCompletion;
        this.throughput = throughput;
        this.makespan = makespan;
        this.rank = rank;
        this.bestWait = bestWait;
        this.bestTurnaround = bestTurnaround;
    }

    private static void validateMetric(String name, double value) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("Chỉ số " + name + " phải là số hữu hạn (finite), nhận được: " + value);
        }
        if (value < 0.0) {
            throw new IllegalArgumentException("Chỉ số " + name + " không được âm, nhận được: " + value);
        }
    }

    /**
     * Creates an unranked template entry with default rank=1, bestWait=false, bestTurnaround=false.
     */
    public static CpuAlgorithmMetricEntry ofRaw(
            String algorithm,
            int stableIndex,
            double avgWait,
            double avgTurnaround,
            double avgResponse,
            double avgCompletion,
            double throughput,
            int makespan) {
        return new CpuAlgorithmMetricEntry(
                algorithm,
                stableIndex,
                avgWait,
                avgTurnaround,
                avgResponse,
                avgCompletion,
                throughput,
                makespan,
                1,
                false,
                false
        );
    }

    /**
     * Returns a new entry with updated rank, bestWait, and bestTurnaround flags.
     */
    public CpuAlgorithmMetricEntry withRanking(int newRank, boolean isBestWait, boolean isBestTurnaround) {
        return new CpuAlgorithmMetricEntry(
                this.algorithm,
                this.stableIndex,
                this.avgWait,
                this.avgTurnaround,
                this.avgResponse,
                this.avgCompletion,
                this.throughput,
                this.makespan,
                newRank,
                isBestWait,
                isBestTurnaround
        );
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public int getStableIndex() {
        return stableIndex;
    }

    public double getAvgWait() {
        return avgWait;
    }

    public double getAvgTurnaround() {
        return avgTurnaround;
    }

    public double getAvgResponse() {
        return avgResponse;
    }

    public double getAvgCompletion() {
        return avgCompletion;
    }

    public double getThroughput() {
        return throughput;
    }

    public int getMakespan() {
        return makespan;
    }

    public int getRank() {
        return rank;
    }

    public boolean isBestWait() {
        return bestWait;
    }

    public boolean isBestTurnaround() {
        return bestTurnaround;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CpuAlgorithmMetricEntry that)) return false;
        return stableIndex == that.stableIndex
                && Double.compare(that.avgWait, avgWait) == 0
                && Double.compare(that.avgTurnaround, avgTurnaround) == 0
                && Double.compare(that.avgResponse, avgResponse) == 0
                && Double.compare(that.avgCompletion, avgCompletion) == 0
                && Double.compare(that.throughput, throughput) == 0
                && makespan == that.makespan
                && rank == that.rank
                && bestWait == that.bestWait
                && bestTurnaround == that.bestTurnaround
                && Objects.equals(algorithm, that.algorithm);
    }

    @Override
    public int hashCode() {
        return Objects.hash(algorithm, stableIndex, avgWait, avgTurnaround, avgResponse,
                avgCompletion, throughput, makespan, rank, bestWait, bestTurnaround);
    }

    @Override
    public String toString() {
        return "CpuAlgorithmMetricEntry{" +
                "algorithm='" + algorithm + '\'' +
                ", rank=" + rank +
                ", avgWait=" + avgWait +
                ", avgTurnaround=" + avgTurnaround +
                ", avgResponse=" + avgResponse +
                ", avgCompletion=" + avgCompletion +
                ", bestWait=" + bestWait +
                ", bestTurnaround=" + bestTurnaround +
                '}';
    }
}
