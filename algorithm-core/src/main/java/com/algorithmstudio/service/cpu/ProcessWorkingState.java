package com.algorithmstudio.service.cpu;

import com.algorithmstudio.model.ProcessMetric;
import com.algorithmstudio.model.ProcessTask;

/**
 * Isolated working state for a process during CPU scheduling simulation.
 * Ensures the original ProcessTask input is never mutated.
 */
public class ProcessWorkingState {
    private final ProcessTask originalTask;
    private final int inputIndex;
    private final String name;
    private final int arrival;
    private final int burst;
    private final int priority;

    private int remainingBurst;
    private int firstStart = -1;
    private int completionTime = -1;
    private int currentQueue = 0;
    private int remainingQuantum = 0;

    public ProcessWorkingState(ProcessTask task, int inputIndex) {
        this.originalTask = task;
        this.inputIndex = inputIndex;
        this.name = task.getName();
        this.arrival = task.getArrival();
        this.burst = task.getBurst();
        this.priority = task.getPriority();
        this.remainingBurst = task.getBurst();
    }

    public ProcessTask getOriginalTask() {
        return originalTask;
    }

    public int getInputIndex() {
        return inputIndex;
    }

    public String getName() {
        return name;
    }

    public int getArrival() {
        return arrival;
    }

    public int getBurst() {
        return burst;
    }

    public int getPriority() {
        return priority;
    }

    public int getRemainingBurst() {
        return remainingBurst;
    }

    public void setRemainingBurst(int remainingBurst) {
        this.remainingBurst = remainingBurst;
    }

    public int getFirstStart() {
        return firstStart;
    }

    public void recordStart(int time) {
        if (this.firstStart == -1) {
            this.firstStart = time;
        }
    }

    public int getCompletionTime() {
        return completionTime;
    }

    public void recordCompletion(int time) {
        this.completionTime = time;
    }

    public boolean isCompleted() {
        return remainingBurst <= 0;
    }

    public int getCurrentQueue() {
        return currentQueue;
    }

    public void setCurrentQueue(int currentQueue) {
        this.currentQueue = currentQueue;
    }

    public int getRemainingQuantum() {
        return remainingQuantum;
    }

    public void setRemainingQuantum(int remainingQuantum) {
        this.remainingQuantum = remainingQuantum;
    }

    public int getTurnaroundTime() {
        return completionTime - arrival;
    }

    public int getWaitingTime() {
        return getTurnaroundTime() - burst;
    }

    public int getResponseTime() {
        return firstStart - arrival;
    }

    public ProcessMetric toProcessMetric() {
        return new ProcessMetric(
                name,
                arrival,
                burst,
                priority,
                completionTime,
                getWaitingTime(),
                firstStart,
                getTurnaroundTime(),
                getResponseTime()
        );
    }
}
