package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Data payload returned by CPU_SCHEDULE operation.
 */
public final class CpuScheduleResponseDto implements Serializable {

    private final String algorithm;
    private final int quantum;
    private final List<GanttSegmentDto> segments;
    private final List<ProcessMetricDto> metrics;
    private final double avgWait;
    private final double avgCompletion;
    private final double avgTurnaround;
    private final double avgResponse;
    private final double throughput;
    private final int makespan;

    public CpuScheduleResponseDto(
            String algorithm,
            int quantum,
            List<GanttSegmentDto> segments,
            List<ProcessMetricDto> metrics,
            double avgWait,
            double avgCompletion,
            double avgTurnaround,
            double avgResponse,
            double throughput,
            int makespan
    ) {
        this.algorithm = Objects.requireNonNull(algorithm, "algorithm không được null.");
        this.quantum = quantum;
        this.segments = segments != null ? Collections.unmodifiableList(new ArrayList<>(segments)) : Collections.emptyList();
        this.metrics = metrics != null ? Collections.unmodifiableList(new ArrayList<>(metrics)) : Collections.emptyList();
        this.avgWait = avgWait;
        this.avgCompletion = avgCompletion;
        this.avgTurnaround = avgTurnaround;
        this.avgResponse = avgResponse;
        this.throughput = throughput;
        this.makespan = makespan;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public int getQuantum() {
        return quantum;
    }

    public List<GanttSegmentDto> getSegments() {
        return segments;
    }

    public List<ProcessMetricDto> getMetrics() {
        return metrics;
    }

    public double getAvgWait() {
        return avgWait;
    }

    public double getAvgCompletion() {
        return avgCompletion;
    }

    public double getAvgTurnaround() {
        return avgTurnaround;
    }

    public double getAvgResponse() {
        return avgResponse;
    }

    public double getThroughput() {
        return throughput;
    }

    public int getMakespan() {
        return makespan;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuScheduleResponseDto that = (CpuScheduleResponseDto) o;
        return quantum == that.quantum && Double.compare(that.avgWait, avgWait) == 0
                && Double.compare(that.avgCompletion, avgCompletion) == 0
                && Double.compare(that.avgTurnaround, avgTurnaround) == 0
                && Double.compare(that.avgResponse, avgResponse) == 0
                && Double.compare(that.throughput, throughput) == 0
                && makespan == that.makespan && algorithm.equals(that.algorithm)
                && segments.equals(that.segments) && metrics.equals(that.metrics);
    }

    @Override
    public int hashCode() {
        return Objects.hash(algorithm, quantum, segments, metrics, avgWait, avgCompletion, avgTurnaround, avgResponse, throughput, makespan);
    }

    @Override
    public String toString() {
        return "CpuScheduleResponseDto{algorithm='" + algorithm + "', makespan=" + makespan + ", avgWait=" + avgWait + '}';
    }
}
