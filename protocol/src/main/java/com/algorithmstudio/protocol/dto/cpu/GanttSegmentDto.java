package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.Objects;

/**
 * Slice in the CPU execution Gantt chart timeline (PROTOCOL_V1 §7.2 A).
 */
public final class GanttSegmentDto implements Serializable {

    private final String name;
    private final int start;
    private final int end;

    public GanttSegmentDto(String name, int start, int end) {
        this.name = Objects.requireNonNull(name, "name không được null.");
        this.start = start;
        this.end = end;
    }

    public String getName() {
        return name;
    }

    public int getStart() {
        return start;
    }

    public int getEnd() {
        return end;
    }

    public int getDuration() {
        return Math.max(1, end - start);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GanttSegmentDto that = (GanttSegmentDto) o;
        return start == that.start && end == that.end && name.equals(that.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, start, end);
    }

    @Override
    public String toString() {
        return "GanttSegmentDto{name='" + name + "', [" + start + " -> " + end + "]}";
    }
}
