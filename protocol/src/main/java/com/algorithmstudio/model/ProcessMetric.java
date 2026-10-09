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
    private int firstStart;
    private int turnaround;
    private int response;

    public ProcessMetric() {
    }

    public ProcessMetric(String processName, int arrival, int burst, int priority, int completion, int waiting) {
        this(processName, arrival, burst, priority, completion, waiting, arrival + waiting, completion - arrival, waiting);
    }

    public ProcessMetric(String processName, int arrival, int burst, int priority, int completion, int waiting, int firstStart, int turnaround, int response) {
        this.processName = processName;
        this.arrival = arrival;
        this.burst = burst;
        this.priority = priority;
        this.completion = completion;
        this.waiting = waiting;
        this.firstStart = firstStart;
        this.turnaround = turnaround;
        this.response = response;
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

    public int getFirstStart() {
        return firstStart;
    }

    public void setFirstStart(int firstStart) {
        this.firstStart = firstStart;
    }

    public int getTurnaround() {
        return turnaround;
    }

    public void setTurnaround(int turnaround) {
        this.turnaround = turnaround;
    }

    public int getResponse() {
        return response;
    }

    public void setResponse(int response) {
        this.response = response;
    }
}
