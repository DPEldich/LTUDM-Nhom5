package com.algorithmstudio.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Model representing a CPU Scheduling Request to Server.
 */
public class CpuRequest implements Serializable {
    private String algorithm = "RR";
    private int quantum = 3;
    private String priorityMode = "Lower number = higher priority";
    private List<ProcessTask> processes = new ArrayList<>();
    private int mlfqQ0 = 2;
    private int mlfqQ1 = 4;
    private int mlfqQ2 = 8;
    private int mlfqBoost = 20;
    private String runId;

    public CpuRequest() {
    }

    public CpuRequest(String algorithm, int quantum, String priorityMode, List<ProcessTask> processes) {
        this(algorithm, quantum, priorityMode, processes, 2, 4, 8, 20, null);
    }

    public CpuRequest(String algorithm, int quantum, String priorityMode, List<ProcessTask> processes, int mlfqQ0, int mlfqQ1, int mlfqQ2, int mlfqBoost) {
        this(algorithm, quantum, priorityMode, processes, mlfqQ0, mlfqQ1, mlfqQ2, mlfqBoost, null);
    }

    public CpuRequest(String algorithm, int quantum, String priorityMode, List<ProcessTask> processes, int mlfqQ0, int mlfqQ1, int mlfqQ2, int mlfqBoost, String runId) {
        this.algorithm = algorithm;
        this.quantum = quantum;
        this.priorityMode = priorityMode;
        this.processes = processes != null ? processes : new ArrayList<>();
        this.mlfqQ0 = mlfqQ0;
        this.mlfqQ1 = mlfqQ1;
        this.mlfqQ2 = mlfqQ2;
        this.mlfqBoost = mlfqBoost;
        this.runId = runId;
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

    public String getPriorityMode() {
        return priorityMode;
    }

    public void setPriorityMode(String priorityMode) {
        this.priorityMode = priorityMode;
    }

    public List<ProcessTask> getProcesses() {
        return processes;
    }

    public void setProcesses(List<ProcessTask> processes) {
        this.processes = processes;
    }

    public int getMlfqQ0() {
        return mlfqQ0;
    }

    public void setMlfqQ0(int mlfqQ0) {
        this.mlfqQ0 = mlfqQ0;
    }

    public int getMlfqQ1() {
        return mlfqQ1;
    }

    public void setMlfqQ1(int mlfqQ1) {
        this.mlfqQ1 = mlfqQ1;
    }

    public int getMlfqQ2() {
        return mlfqQ2;
    }

    public void setMlfqQ2(int mlfqQ2) {
        this.mlfqQ2 = mlfqQ2;
    }

    public int getMlfqBoost() {
        return mlfqBoost;
    }

    public void setMlfqBoost(int mlfqBoost) {
        this.mlfqBoost = mlfqBoost;
    }

    public String getRunId() {
        return runId;
    }

    public void setRunId(String runId) {
        this.runId = runId;
    }
}
