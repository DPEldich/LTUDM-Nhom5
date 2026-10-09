package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.Objects;

/**
 * Metric calculations for an individual process in the CPU result table (PROTOCOL_V1 §7.2 A).
 */
public final class ProcessMetricDto implements Serializable {

    private final String processName;
    private final int completion;
    private final int waiting;
    private final int turnaround;
    private final int response;
    private final Integer arrival;
    private final Integer burst;
    private final Integer priority;
    private final Integer firstStart;

    public ProcessMetricDto(
            String processName,
            int completion,
            int waiting,
            int turnaround,
            int response
    ) {
        this(processName, completion, waiting, turnaround, response, null, null, null, null);
    }

    public ProcessMetricDto(
            String processName,
            int completion,
            int waiting,
            int turnaround,
            int response,
            Integer arrival,
            Integer burst,
            Integer priority,
            Integer firstStart
    ) {
        this.processName = Objects.requireNonNull(processName, "processName không được null.");
        this.completion = completion;
        this.waiting = waiting;
        this.turnaround = turnaround;
        this.response = response;
        this.arrival = arrival;
        this.burst = burst;
        this.priority = priority;
        this.firstStart = firstStart;
    }

    public String getProcessName() {
        return processName;
    }

    public int getCompletion() {
        return completion;
    }

    public int getWaiting() {
        return waiting;
    }

    public int getTurnaround() {
        return turnaround;
    }

    public int getResponse() {
        return response;
    }

    public Integer getArrival() {
        return arrival;
    }

    public Integer getBurst() {
        return burst;
    }

    public Integer getPriority() {
        return priority;
    }

    public Integer getFirstStart() {
        return firstStart;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ProcessMetricDto that = (ProcessMetricDto) o;
        return completion == that.completion && waiting == that.waiting && turnaround == that.turnaround
                && response == that.response && processName.equals(that.processName)
                && Objects.equals(arrival, that.arrival) && Objects.equals(burst, that.burst)
                && Objects.equals(priority, that.priority) && Objects.equals(firstStart, that.firstStart);
    }

    @Override
    public int hashCode() {
        return Objects.hash(processName, completion, waiting, turnaround, response, arrival, burst, priority, firstStart);
    }

    @Override
    public String toString() {
        return "ProcessMetricDto{name='" + processName + "', CT=" + completion + ", WT=" + waiting + ", TAT=" + turnaround + ", RT=" + response + '}';
    }
}
