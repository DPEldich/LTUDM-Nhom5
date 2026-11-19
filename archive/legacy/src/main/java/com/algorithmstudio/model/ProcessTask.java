package com.algorithmstudio.model;

import java.io.Serializable;

/**
 * Model representing a CPU process task input.
 */
public class ProcessTask implements Serializable {
    private String name;
    private int arrival;
    private int burst;
    private int priority;

    public ProcessTask() {
    }

    public ProcessTask(String name, int arrival, int burst, int priority) {
        this.name = name;
        this.arrival = arrival;
        this.burst = burst;
        this.priority = priority;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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
}
