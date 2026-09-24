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

    public CpuRequest() {
    }

    public CpuRequest(String algorithm, int quantum, String priorityMode, List<ProcessTask> processes) {
        this.algorithm = algorithm;
        this.quantum = quantum;
        this.priorityMode = priorityMode;
        this.processes = processes != null ? processes : new ArrayList<>();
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
}
