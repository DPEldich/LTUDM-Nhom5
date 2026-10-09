package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Metric summary and execution data for a single algorithm in CPU_COMPARE (PROTOCOL_V1 §7.2 A).
 */
public final class CpuAlgorithmMetricEntryDto implements Serializable {

    private final String algorithm;
    private final double avgWait;
    private final double avgTurnaround;
    private final double avgResponse;
    private final int makespan;
    private final double throughput;
    private final int rank;
    private final List<GanttSegmentDto> segments;
    private final List<ProcessMetricDto> metrics;
    private final Double avgCompletion;
    private final Boolean bestWait;
    private final Boolean bestTurnaround;

    public CpuAlgorithmMetricEntryDto(
            String algorithm,
            double avgWait,
            double avgTurnaround,
            double avgResponse,
            int makespan,
            double throughput,
            int rank,
            List<GanttSegmentDto> segments,
            List<ProcessMetricDto> metrics
    ) {
        this(algorithm, avgWait, avgTurnaround, avgResponse, makespan, throughput, rank, segments, metrics, null, null, null);
    }

    public CpuAlgorithmMetricEntryDto(
            String algorithm,
            double avgWait,
            double avgTurnaround,
            double avgResponse,
            int makespan,
            double throughput,
            int rank,
            List<GanttSegmentDto> segments,
            List<ProcessMetricDto> metrics,
            Double avgCompletion,
            Boolean bestWait,
            Boolean bestTurnaround
    ) {
        this.algorithm = Objects.requireNonNull(algorithm, "algorithm không được null.");
        this.avgWait = avgWait;
        this.avgTurnaround = avgTurnaround;
        this.avgResponse = avgResponse;
        this.makespan = makespan;
        this.throughput = throughput;
        this.rank = rank;
        this.segments = segments != null ? Collections.unmodifiableList(new ArrayList<>(segments)) : Collections.emptyList();
        this.metrics = metrics != null ? Collections.unmodifiableList(new ArrayList<>(metrics)) : Collections.emptyList();
        this.avgCompletion = avgCompletion;
        this.bestWait = bestWait;
        this.bestTurnaround = bestTurnaround;
    }

    public String getAlgorithm() {
        return algorithm;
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

    public int getMakespan() {
        return makespan;
    }

    public double getThroughput() {
        return throughput;
    }

    public int getRank() {
        return rank;
    }

    public List<GanttSegmentDto> getSegments() {
        return segments;
    }

    public List<ProcessMetricDto> getMetrics() {
        return metrics;
    }

    public Double getAvgCompletion() {
        return avgCompletion;
    }

    public Boolean getBestWait() {
        return bestWait;
    }

    public Boolean getBestTurnaround() {
        return bestTurnaround;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuAlgorithmMetricEntryDto that = (CpuAlgorithmMetricEntryDto) o;
        return Double.compare(that.avgWait, avgWait) == 0 && Double.compare(that.avgTurnaround, avgTurnaround) == 0
                && Double.compare(that.avgResponse, avgResponse) == 0 && makespan == that.makespan
                && Double.compare(that.throughput, throughput) == 0 && rank == that.rank
                && algorithm.equals(that.algorithm) && segments.equals(that.segments)
                && metrics.equals(that.metrics) && Objects.equals(avgCompletion, that.avgCompletion)
                && Objects.equals(bestWait, that.bestWait) && Objects.equals(bestTurnaround, that.bestTurnaround);
    }

    @Override
    public int hashCode() {
        return Objects.hash(algorithm, avgWait, avgTurnaround, avgResponse, makespan, throughput, rank,
                segments, metrics, avgCompletion, bestWait, bestTurnaround);
    }

    @Override
    public String toString() {
        return "CpuAlgorithmMetricEntryDto{algorithm='" + algorithm + "', rank=" + rank + ", avgWait=" + avgWait + '}';
    }
}
