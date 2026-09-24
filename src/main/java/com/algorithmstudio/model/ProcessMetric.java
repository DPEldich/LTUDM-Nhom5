package com.algorithmstudio.model;

import java.io.Serializable;

/**
 * Model representing result metrics for a process in the CPU result table.
 */
public class ProcessMetric implements Serializable {
    private String processName;
    private int arrival;
    private int burst;
    private int priority;
    private int completion;
    private int waiting;

    public ProcessMetric() {
    }

    public ProcessMetric(String processName, int arrival, int burst, int priority, int completion, int waiting) {
        this.processName = processName;
        this.arrival = arrival;
        this.burst = burst;
        this.priority = priority;
        this.completion = completion;
        this.waiting = waiting;
    }

    public String getProcessName() {
        return processName;
    }

    public void setProcessName(String processName) {
        this.processName = processName;
    }

    public int getArrival() {
        return arrival;
    }

    public void setArrival(int arrival) {
        this.arrival = arrival;
    }

    public int getBurst() {
        return burst;
    }

    public void setBurst(int burst) {
        this.burst = burst;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    public int getCompletion() {
        return completion;
    }

    public void setCompletion(int completion) {
        this.completion = completion;
    }

    public int getWaiting() {
        return waiting;
    }

    public void setWaiting(int waiting) {
        this.waiting = waiting;
    }
}
