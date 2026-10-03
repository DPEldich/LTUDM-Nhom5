package com.algorithmstudio.component;

import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GanttSegment;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.*;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Visual Gantt Chart component for CPU Scheduling.
 * Replicates the timeline track and time ruler axis from UI.html.
 */
public class GanttChartPane extends VBox {

    private final HBox track = new HBox();
    private final HBox timelineAxis = new HBox();

    public GanttChartPane() {
        this.setSpacing(8);
        this.setMaxWidth(Double.MAX_VALUE);
        this.getStyleClass().add("gantt-container");

        track.setMinHeight(84);
        track.setPrefHeight(92);
        track.setMaxWidth(Double.MAX_VALUE);
        track.getStyleClass().add("gantt-track");

        timelineAxis.setMinHeight(20);
        timelineAxis.setMaxWidth(Double.MAX_VALUE);
        timelineAxis.getStyleClass().add("gantt-times");

        this.getChildren().addAll(track, timelineAxis);
    }

    public void renderGantt(CpuResponse data) {
        track.getChildren().clear();
        timelineAxis.getChildren().clear();

        if (data == null || data.getSegments() == null || data.getSegments().isEmpty()) {
            return;
        }

        List<GanttSegment> segments = data.getSegments();
        int makespan = data.getMakespan();
        if (makespan <= 0) {
            makespan = segments.get(segments.size() - 1).getEnd();
        }

        TreeSet<Integer> timePoints = new TreeSet<>();
        timePoints.add(0);

        for (GanttSegment seg : segments) {
            timePoints.add(seg.getStart());
            timePoints.add(seg.getEnd());

            VBox block = new VBox();
            block.setAlignment(Pos.CENTER);
            block.setSpacing(4);
            block.setMinHeight(88);

            // Flexible proportional width
            int duration = seg.getDuration();
            double weight = (double) duration / makespan;
            block.prefWidthProperty().bind(track.widthProperty().multiply(weight));
            block.setMinWidth(48);

            String name = seg.getName();
            String styleType;
            if ("IDLE".equalsIgnoreCase(name)) {
                styleType = "gantt-block-idle";
            } else if ("P1".equalsIgnoreCase(name) || "P4".equalsIgnoreCase(name)) {
                styleType = "gantt-block-a";
            } else if ("P2".equalsIgnoreCase(name) || "P6".equalsIgnoreCase(name)) {
                styleType = "gantt-block-b";
            } else if ("P3".equalsIgnoreCase(name)) {
                styleType = "gantt-block-c";
            } else {
                styleType = "gantt-block-d";
            }

            block.getStyleClass().addAll("gantt-block", styleType);

            Label nameLabel = new Label(name);
            nameLabel.getStyleClass().add("gantt-block-title");

            Label timeLabel = new Label(seg.getStart() + "–" + seg.getEnd());
            timeLabel.getStyleClass().add("gantt-block-interval");

            block.getChildren().addAll(nameLabel, timeLabel);
            track.getChildren().add(block);
        }

        // Render time axis labels
        List<Integer> sortedTimes = new ArrayList<>(timePoints);
        for (int i = 0; i < sortedTimes.size() - 1; i++) {
            int t1 = sortedTimes.get(i);
            int t2 = sortedTimes.get(i + 1);
            int duration = t2 - t1;
            double weight = (double) duration / makespan;

            Label tick = new Label(String.valueOf(t1));
            tick.setAlignment(Pos.CENTER_LEFT);
            tick.getStyleClass().add("gantt-time-tick");
            tick.prefWidthProperty().bind(timelineAxis.widthProperty().multiply(weight));

            timelineAxis.getChildren().add(tick);
        }

        if (!sortedTimes.isEmpty()) {
            Label lastTick = new Label(String.valueOf(sortedTimes.get(sortedTimes.size() - 1)));
            lastTick.getStyleClass().add("gantt-time-tick");
            timelineAxis.getChildren().add(lastTick);
        }
    }
}
