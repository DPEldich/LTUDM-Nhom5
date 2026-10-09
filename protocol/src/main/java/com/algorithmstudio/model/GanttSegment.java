package com.algorithmstudio.model;

import java.io.Serializable;

/**
 * Model representing a slice in the CPU Gantt chart timeline.
 */
public class GanttSegment implements Serializable {
    private String name;
    private int start;
    private int end;

    public GanttSegment() {
    }

    public GanttSegment(String name, int start, int end) {
        this.name = name;
        this.start = start;
        this.end = end;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getStart() {
        return start;
    }

    public void setStart(int start) {
        this.start = start;
    }

    public int getEnd() {
        return end;
    }

    public void setEnd(int end) {
        this.end = end;
    }

    public int getDuration() {
        return Math.max(1, end - start);
    }
}
