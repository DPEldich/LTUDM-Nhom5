package com.algorithmstudio.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Model representing a CPU Scheduling Response from Server.
 */
public class CpuResponse implements Serializable {
    private String algorithm = "ROUND_ROBIN";
    private int quantum = 3;
    private List<GanttSegment> segments = new ArrayList<>();
    private List<ProcessMetric> metrics = new ArrayList<>();
    private double avgWait = 0.0;
    private double avgCompletion = 0.0;
    private double throughput = 0.0;
    private int makespan = 0;
    private double avgTurnaround = 0.0;
    private double avgResponse = 0.0;

    public CpuResponse() {
    }

    public CpuResponse(String algorithm, int quantum, List<GanttSegment> segments, List<ProcessMetric> metrics, double avgWait, double avgCompletion, double throughput, int makespan) {
        this(algorithm, quantum, segments, metrics, avgWait, avgCompletion, throughput, makespan, 0.0, 0.0);
    }

    public CpuResponse(String algorithm, int quantum, List<GanttSegment> segments, List<ProcessMetric> metrics, double avgWait, double avgCompletion, double throughput, int makespan, double avgTurnaround, double avgResponse) {
        this.algorithm = algorithm;
        this.quantum = quantum;
        this.segments = segments != null ? segments : new ArrayList<>();
        this.metrics = metrics != null ? metrics : new ArrayList<>();
        this.avgWait = avgWait;
        this.avgCompletion = avgCompletion;
        this.throughput = throughput;
        this.makespan = makespan;
        this.avgTurnaround = avgTurnaround;
        this.avgResponse = avgResponse;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public void setAlgorithm(String algorithm) {
        this.algorithm = algorithm;
    }

    public int getQuantum() {
        return quantum;
    }

    public void setQuantum(int quantum) {
        this.quantum = quantum;
    }

    public List<GanttSegment> getSegments() {
        return segments;
    }

    public void setSegments(List<GanttSegment> segments) {
        this.segments = segments;
    }

    public List<ProcessMetric> getMetrics() {
        return metrics;
    }

    public void setMetrics(List<ProcessMetric> metrics) {
        this.metrics = metrics;
    }

    public double getAvgWait() {
        return avgWait;
    }

    public void setAvgWait(double avgWait) {
        this.avgWait = avgWait;
    }

    public double getAvgCompletion() {
        return avgCompletion;
    }

    public void setAvgCompletion(double avgCompletion) {
        this.avgCompletion = avgCompletion;
    }

    public double getThroughput() {
        return throughput;
    }

    public void setThroughput(double throughput) {
        this.throughput = throughput;
    }

    public int getMakespan() {
        return makespan;
    }

    public void setMakespan(int makespan) {
        this.makespan = makespan;
    }

    public double getAvgTurnaround() {
        return avgTurnaround;
    }

    public void setAvgTurnaround(double avgTurnaround) {
        this.avgTurnaround = avgTurnaround;
    }

    public double getAvgResponse() {
        return avgResponse;
    }

    public void setAvgResponse(double avgResponse) {
        this.avgResponse = avgResponse;
    }
}
