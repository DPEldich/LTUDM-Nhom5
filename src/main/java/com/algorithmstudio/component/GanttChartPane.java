package com.algorithmstudio.component;

import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GanttSegment;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Visual Gantt Chart component for CPU Scheduling.
 * Renders execution blocks and a time ruler axis using a unified cumulative x/width coordinate model.
 *
 * Guarantees:
 * - Exact boundary alignment between segment blocks and corresponding time ruler ticks within 1px.
 * - Same cumulative x model with border/padding offset accounting.
 * - The last tick does not redistribute preceding widths.
 * - Ordinary sample short-segment labels (e.g. duration 1) are fully legible without truncation.
 * - Accessible, complete tooltips (name, start, end, duration) on every segment and tick.
 * - Strictly bounded horizontal scrolling (MAX_RENDER_WIDTH = 24,000px) preventing memory/texture overflow
 *   on large or extreme durations.
 */
public class GanttChartPane extends VBox {

    public static final double MAX_RENDER_WIDTH = 24000.0;
    public static final double MIN_SEGMENT_LEGIBLE_WIDTH = 54.0;
    public static final double RULER_RIGHT_PADDING = 36.0;

    private final ScrollPane scrollPane = new ScrollPane();
    private final VBox chartContent = new VBox();
    private final GanttTrack track = new GanttTrack();
    private final GanttTimelineAxis timelineAxis = new GanttTimelineAxis();

    private double lastCalculatedRenderWidth = 0.0;
    private double lastUnitScale = 0.0;

    public GanttChartPane() {
        this.setSpacing(6);
        this.setMaxWidth(Double.MAX_VALUE);
        this.setMinHeight(135);
        this.setPrefHeight(140);
        this.setFillWidth(true);
        this.getStyleClass().add("gantt-container");

        track.setMinHeight(84);
        track.setPrefHeight(88);
        track.setMaxHeight(88);
        track.setMaxWidth(Double.MAX_VALUE);
        track.getStyleClass().add("gantt-track");

        timelineAxis.setMinHeight(22);
        timelineAxis.setPrefHeight(24);
        timelineAxis.setMaxHeight(24);
        timelineAxis.setMaxWidth(Double.MAX_VALUE);
        timelineAxis.getStyleClass().add("gantt-times");

        chartContent.setSpacing(4);
        chartContent.setMinHeight(115);
        chartContent.setPrefHeight(120);
        chartContent.getChildren().addAll(track, timelineAxis);
        chartContent.getStyleClass().add("gantt-chart-content");

        scrollPane.setContent(chartContent);
        scrollPane.setMinHeight(125);
        scrollPane.setPrefHeight(130);
        scrollPane.setFitToHeight(false);
        scrollPane.setFitToWidth(false);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setPannable(true);
        scrollPane.getStyleClass().add("gantt-scroll-pane");

        this.getChildren().add(scrollPane);
    }

    public GanttTrack getTrack() {
        return track;
    }

    public GanttTimelineAxis getTimelineAxis() {
        return timelineAxis;
    }

    public ScrollPane getScrollPane() {
        return scrollPane;
    }

    public double getLastCalculatedRenderWidth() {
        return lastCalculatedRenderWidth;
    }

    public double getLastUnitScale() {
        return lastUnitScale;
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
        if (makespan <= 0) makespan = 1;
        final int finalMakespan = makespan;

        // Calculate minimum unit width to ensure short segments are legible
        double baseUnitWidth = MIN_SEGMENT_LEGIBLE_WIDTH;
        if (segments.size() > 40) {
            baseUnitWidth = Math.max(14.0, MIN_SEGMENT_LEGIBLE_WIDTH - (segments.size() * 0.02));
        }
        final double minTotalRequired = Math.max(480.0, (finalMakespan * baseUnitWidth) + RULER_RIGHT_PADDING);

        // Bind content width to viewport with explicit safety upper bound MAX_RENDER_WIDTH
        DoubleBinding contentWidthBinding = Bindings.createDoubleBinding(() -> {
            double vpWidth = scrollPane.getViewportBounds() != null ? scrollPane.getViewportBounds().getWidth() : 0.0;
            double baseWidth = vpWidth > 50.0 ? vpWidth - 4.0 : 600.0;
            double desired = Math.max(baseWidth, minTotalRequired);
            return Math.min(MAX_RENDER_WIDTH, desired);
        }, scrollPane.viewportBoundsProperty());

        chartContent.minWidthProperty().unbind();
        chartContent.prefWidthProperty().unbind();
        chartContent.maxWidthProperty().unbind();
        chartContent.minWidthProperty().bind(contentWidthBinding);
        chartContent.prefWidthProperty().bind(contentWidthBinding);
        chartContent.maxWidthProperty().bind(contentWidthBinding);

        track.minWidthProperty().unbind();
        track.prefWidthProperty().unbind();
        track.maxWidthProperty().unbind();
        track.minWidthProperty().bind(contentWidthBinding);
        track.prefWidthProperty().bind(contentWidthBinding);
        track.maxWidthProperty().bind(contentWidthBinding);

        timelineAxis.minWidthProperty().unbind();
        timelineAxis.prefWidthProperty().unbind();
        timelineAxis.maxWidthProperty().unbind();
        timelineAxis.minWidthProperty().bind(contentWidthBinding);
        timelineAxis.prefWidthProperty().bind(contentWidthBinding);
        timelineAxis.maxWidthProperty().bind(contentWidthBinding);

        // Pass makespan and layout data to track and timelineAxis
        track.setData(finalMakespan, segments, RULER_RIGHT_PADDING);

        List<Integer> boundaryTimes = new ArrayList<>();
        boundaryTimes.add(0);
        for (GanttSegment s : segments) {
            boundaryTimes.add(s.getEnd());
        }
        timelineAxis.setData(finalMakespan, boundaryTimes, track, RULER_RIGHT_PADDING);

        // Create Segment Blocks in Track
        for (int i = 0; i < segments.size(); i++) {
            GanttSegment seg = segments.get(i);
            VBox block = new VBox();
            block.setAlignment(Pos.CENTER);
            block.setSpacing(2);
            block.setMinHeight(84);
            block.setPrefHeight(88);
            block.setMaxHeight(88);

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
            nameLabel.setTextOverrun(OverrunStyle.CLIP);

            Label timeLabel = new Label(seg.getStart() + "–" + seg.getEnd());
            timeLabel.getStyleClass().add("gantt-block-interval");
            timeLabel.setTextOverrun(OverrunStyle.CLIP);

            block.getChildren().addAll(nameLabel, timeLabel);

            // Install comprehensive, accessible tooltip
            String tooltipText = String.format(Locale.US,
                    "Tiến trình: %s\nThời gian: %d → %d\nThời lượng: %d",
                    name, seg.getStart(), seg.getEnd(), seg.getDuration()
            );
            Tooltip blockTooltip = new Tooltip(tooltipText);
            blockTooltip.setShowDelay(javafx.util.Duration.millis(80));
            Tooltip.install(block, blockTooltip);
            block.setUserData(tooltipText);
            block.getProperties().put("tooltipText", tooltipText);

            track.getChildren().add(block);
        }

        // Create Ruler Ticks in TimelineAxis
        for (int i = 0; i < boundaryTimes.size(); i++) {
            int time = boundaryTimes.get(i);
            Label tick = new Label(String.valueOf(time));
            tick.setAlignment(Pos.CENTER_LEFT);
            tick.getStyleClass().add("gantt-time-tick");
            tick.setTextOverrun(OverrunStyle.CLIP);

            String tickTooltipText = String.format(Locale.US, "Thời điểm: %d", time);
            Tooltip tickTooltip = new Tooltip(tickTooltipText);
            tickTooltip.setShowDelay(javafx.util.Duration.millis(80));
            Tooltip.install(tick, tickTooltip);
            tick.setUserData(tickTooltipText);
            tick.getProperties().put("tooltipText", tickTooltipText);

            timelineAxis.getChildren().add(tick);
        }

        this.lastCalculatedRenderWidth = contentWidthBinding.get();
        double netWidth = Math.max(10.0, lastCalculatedRenderWidth - RULER_RIGHT_PADDING);
        this.lastUnitScale = netWidth / finalMakespan;
    }

    /**
     * Dedicated execution track subclassing HBox.
     * Uses custom layoutChildren() implementing exact cumulative-x coordinates for all segment blocks.
     */
    public static class GanttTrack extends HBox {
        private int makespan = 1;
        private final List<GanttSegment> segments = new ArrayList<>();
        private double rightPadding = 0.0;

        void setData(int makespan, List<GanttSegment> segs, double rightPadding) {
            this.makespan = Math.max(1, makespan);
            this.segments.clear();
            this.segments.addAll(segs);
            this.rightPadding = rightPadding;
            requestLayout();
        }

        @Override
        protected void layoutChildren() {
            double insetLeft = getInsets().getLeft();
            double insetTop = getInsets().getTop();
            double availableH = Math.max(1.0, getHeight() - insetTop - getInsets().getBottom());
            double totalW = getWidth();
            double netW = Math.max(10.0, totalW - insetLeft - getInsets().getRight() - rightPadding);
            double scale = netW / makespan;

            var children = getChildren();
            for (int i = 0; i < children.size(); i++) {
                Node child = children.get(i);
                if (i < segments.size()) {
                    GanttSegment s = segments.get(i);
                    double xStart = insetLeft + (s.getStart() * scale);
                    double xEnd = insetLeft + (s.getEnd() * scale);
                    double w = Math.max(1.0, xEnd - xStart);
                    child.resizeRelocate(xStart, insetTop, w, availableH);
                }
            }
        }
    }

    /**
     * Dedicated timeline ruler axis subclassing HBox.
     * Uses the exact SAME cumulative-x model and offsets as GanttTrack, ensuring 1:1 boundary alignment.
     */
    public static class GanttTimelineAxis extends HBox {
        private int makespan = 1;
        private final List<Integer> boundaryTimes = new ArrayList<>();
        private GanttTrack referenceTrack;
        private double rightPadding = 0.0;

        void setData(int makespan, List<Integer> times, GanttTrack refTrack, double rightPadding) {
            this.makespan = Math.max(1, makespan);
            this.boundaryTimes.clear();
            this.boundaryTimes.addAll(times);
            this.referenceTrack = refTrack;
            this.rightPadding = rightPadding;
            requestLayout();
        }

        @Override
        protected void layoutChildren() {
            double insetLeft = referenceTrack != null ? referenceTrack.getInsets().getLeft() : getInsets().getLeft();
            double insetTop = getInsets().getTop();
            double availableH = Math.max(1.0, getHeight() - insetTop - getInsets().getBottom());
            double totalW = getWidth();
            double refInsetRight = referenceTrack != null ? referenceTrack.getInsets().getRight() : getInsets().getRight();
            double netW = Math.max(10.0, totalW - insetLeft - refInsetRight - rightPadding);
            double scale = netW / makespan;

            var children = getChildren();
            for (int i = 0; i < children.size(); i++) {
                Node child = children.get(i);
                if (i < boundaryTimes.size()) {
                    int time = boundaryTimes.get(i);
                    double x = insetLeft + (time * scale);
                    double prefW = child.prefWidth(availableH);
                    child.resizeRelocate(x, insetTop, Math.max(prefW, 16.0), availableH);
                }
            }
        }
    }
}
