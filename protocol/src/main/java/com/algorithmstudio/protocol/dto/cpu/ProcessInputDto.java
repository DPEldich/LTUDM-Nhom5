package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.Objects;

/**
 * Input process definition for CPU scheduling operations (PROTOCOL_V1 §7.2, OPERATION_SCHEMAS).
 * Invariant: arrival >= 0 (0 is strictly valid), burst > 0.
 */
public final class ProcessInputDto implements Serializable {

    private final String name;
    private final int arrival;
    private final int burst;
    private final int priority;

    public ProcessInputDto(String name, int arrival, int burst, int priority) {
        this.name = Objects.requireNonNull(name, "name không được null.");
        this.arrival = arrival;
        this.burst = burst;
        this.priority = priority;
    }

    public ProcessInputDto(String name, int arrival, int burst) {
        this(name, arrival, burst, 1);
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

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ProcessInputDto that = (ProcessInputDto) o;
        return arrival == that.arrival && burst == that.burst && priority == that.priority && name.equals(that.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, arrival, burst, priority);
    }

    @Override
    public String toString() {
        return "ProcessInputDto{name='" + name + "', arrival=" + arrival + ", burst=" + burst + ", priority=" + priority + '}';
    }
}
