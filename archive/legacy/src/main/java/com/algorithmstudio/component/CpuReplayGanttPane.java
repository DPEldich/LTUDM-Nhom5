package com.algorithmstudio.component;

import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GanttSegment;
import com.algorithmstudio.service.cpu.CpuSimulationTrace;
import com.algorithmstudio.service.cpu.replay.CpuReplayView;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Independent visual Gantt Chart component for step-by-step CPU Simulation Replay.
 *
 * <p>Key specifications:
 * <ul>
 *   <li>Independent Node hierarchy from main screen GanttChartPane.</li>
 *   <li>Caches final response and segment list ONCE from trace; does not rebuild 2000 nodes each tick.</li>
 *   <li>Executed prefix: segments completed or in progress are rendered; unstarted segments are hidden.</li>
 *   <li>Smooth fractional growing block: currently executing segment end is drawn using double coordinates.</li>
 *   <li>Partial block tooltip dynamically shows current executed double end and duration with process name.</li>
 *   <li>Playhead line indicates current simulated time cursor.</li>
 *   <li>Strictly capped render width (MAX_RENDER_WIDTH = 24,000px) preventing memory/texture overflow.</li>
 *   <li>Stable process colors: IDLE, P1/P4 (style A), P2/P6 (style B), P3 (style C), others (style D).</li>
 *   <li>Clean unbinding on clear() and setTrace() preventing geometry leak across repeated sessions.</li>
 * </ul>
 */
public class CpuReplayGanttPane extends VBox {

    public static final double MAX_RENDER_WIDTH = 24000.0;
    public static final double MIN_SEGMENT_LEGIBLE_WIDTH = 54.0;
    public static final double RULER_RIGHT_PADDING = 36.0;

    private final ScrollPane scrollPane = new ScrollPane();
    private final VBox chartContent = new VBox();
    private final ReplayTrack track = new ReplayTrack();
    private final ReplayTimelineAxis timelineAxis = new ReplayTimelineAxis();

    private final List<GanttSegment> cachedSegments = new ArrayList<>();
    private final List<VBox> segmentBlocks = new ArrayList<>();
    private final List<Label> nameLabels = new ArrayList<>();
    private final List<Label> intervalLabels = new ArrayList<>();
    private final List<Tooltip> tooltips = new ArrayList<>();

    private int makespan = 1;
    private double lastCalculatedRenderWidth = 0.0;
    private double lastUnitScale = 0.0;
    private double currentSimulatedTime = 0.0;
    private DoubleBinding contentWidthBinding = null;

    public CpuReplayGanttPane() {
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

    public ScrollPane getScrollPane() {
        return scrollPane;
    }

    public ReplayTrack getTrack() {
        return track;
    }

    public ReplayTimelineAxis getTimelineAxis() {
        return timelineAxis;
    }

    public double getLastCalculatedRenderWidth() {
        return lastCalculatedRenderWidth;
    }

    public double getLastUnitScale() {
        return lastUnitScale;
    }

    public int getMakespan() {
        return makespan;
    }

    public List<GanttSegment> getCachedSegments() {
        return List.copyOf(cachedSegments);
    }

    public double getCurrentSimulatedTime() {
        return currentSimulatedTime;
    }

    private void unbindWidths() {
        if (contentWidthBinding != null) {
            contentWidthBinding.dispose();
            contentWidthBinding = null;
        }
        chartContent.minWidthProperty().unbind();
        chartContent.prefWidthProperty().unbind();
        chartContent.maxWidthProperty().unbind();

        track.minWidthProperty().unbind();
        track.prefWidthProperty().unbind();
        track.maxWidthProperty().unbind();

        timelineAxis.minWidthProperty().unbind();
        timelineAxis.prefWidthProperty().unbind();
        timelineAxis.maxWidthProperty().unbind();
    }

    /**
     * Initializes the Gantt chart with segments from trace once.
     * Pre-creates segment block nodes to avoid per-tick allocations.
     */
    public void setTrace(CpuSimulationTrace trace) {
        clear();

        if (trace == null) {
            return;
        }

        // Cache single response DTO defensively once
        CpuResponse response = trace.getResponse();
        if (response == null || response.getSegments() == null) {
            return;
        }

        List<GanttSegment> segments = response.getSegments();
        cachedSegments.addAll(segments);

        int span = response.getMakespan();
        if (span <= 0 && !segments.isEmpty()) {
            span = segments.get(segments.size() - 1).getEnd();
        }
        this.makespan = Math.max(1, span);

        // Bind content width to viewport with safety bound MAX_RENDER_WIDTH
        double baseUnitWidth = MIN_SEGMENT_LEGIBLE_WIDTH;
        if (segments.size() > 40) {
            baseUnitWidth = Math.max(14.0, MIN_SEGMENT_LEGIBLE_WIDTH - (segments.size() * 0.02));
        }
        final double minTotalRequired = Math.max(480.0, (this.makespan * baseUnitWidth) + RULER_RIGHT_PADDING);

        contentWidthBinding = Bindings.createDoubleBinding(() -> {
            double vpWidth = scrollPane.getViewportBounds() != null ? scrollPane.getViewportBounds().getWidth() : 0.0;
            double baseWidth = vpWidth > 50.0 ? vpWidth - 4.0 : 600.0;
            double desired = Math.max(baseWidth, minTotalRequired);
            return Math.min(MAX_RENDER_WIDTH, desired);
        }, scrollPane.viewportBoundsProperty());

        chartContent.minWidthProperty().bind(contentWidthBinding);
        chartContent.prefWidthProperty().bind(contentWidthBinding);
        chartContent.maxWidthProperty().bind(contentWidthBinding);

        track.minWidthProperty().bind(contentWidthBinding);
        track.prefWidthProperty().bind(contentWidthBinding);
        track.maxWidthProperty().bind(contentWidthBinding);

        timelineAxis.minWidthProperty().bind(contentWidthBinding);
        timelineAxis.prefWidthProperty().bind(contentWidthBinding);
        timelineAxis.maxWidthProperty().bind(contentWidthBinding);

        // Create pre-allocated segment block nodes
        for (int i = 0; i < cachedSegments.size(); i++) {
            GanttSegment seg = cachedSegments.get(i);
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

            String initialTooltip = String.format(Locale.US,
                    "Tiến trình: %s\nThời gian: %d → %d\nThời lượng: %d",
                    name, seg.getStart(), seg.getEnd(), seg.getDuration()
            );
            Tooltip tt = new Tooltip(initialTooltip);
            tt.setShowDelay(javafx.util.Duration.millis(80));
            Tooltip.install(block, tt);

            block.setVisible(false);
            block.setManaged(false);

            segmentBlocks.add(block);
            nameLabels.add(nameLabel);
            intervalLabels.add(timeLabel);
            tooltips.add(tt);

            track.getChildren().add(block);
        }

        // Add playhead line to track
        track.initPlayhead();

        // Create ruler ticks in timelineAxis
        List<Integer> boundaryTimes = new ArrayList<>();
        boundaryTimes.add(0);
        for (GanttSegment s : cachedSegments) {
            boundaryTimes.add(s.getEnd());
        }
        timelineAxis.setData(this.makespan, boundaryTimes, track, RULER_RIGHT_PADDING);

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

            timelineAxis.getChildren().add(tick);
        }

        this.lastCalculatedRenderWidth = contentWidthBinding.get();
        double netWidth = Math.max(10.0, lastCalculatedRenderWidth - RULER_RIGHT_PADDING);
        this.lastUnitScale = netWidth / this.makespan;

        track.setData(this.makespan, cachedSegments, RULER_RIGHT_PADDING);
        updateSimulatedTime(0.0);
    }

    /**
     * Updates the chart view for a new replay frame or interpolation tick.
     * Adjusts the executed prefix, fractional growing block end, dynamic tooltip, and playhead position.
     */
    public void updateView(CpuReplayView view) {
        if (view == null) return;
        updateSimulatedTime(view.getSimulatedTime());
    }

    /**
     * Core update logic adjusting block bounds and playhead location based on simulated time.
     */
    public void updateSimulatedTime(double simTime) {
        this.currentSimulatedTime = simTime;
        track.setSimulatedTime(simTime);

        // Adjust visibility, intervals, and tooltips for executed prefix
        for (int i = 0; i < cachedSegments.size(); i++) {
            GanttSegment seg = cachedSegments.get(i);
            VBox block = segmentBlocks.get(i);
            Label timeLabel = intervalLabels.get(i);
            Tooltip tt = tooltips.get(i);
            String name = seg.getName();

            if (seg.getEnd() <= simTime) {
                // Fully completed segment
                block.setVisible(true);
                block.setManaged(true);
                block.setMouseTransparent(false);
                timeLabel.setText(seg.getStart() + "–" + seg.getEnd());
                String tip = String.format(Locale.US,
                        "Tiến trình: %s\nThời gian: %d → %d\nThời lượng: %d",
                        name, seg.getStart(), seg.getEnd(), seg.getDuration());
                tt.setText(tip);
            } else if (seg.getStart() < simTime) {
                // Currently executing segment: fractional growing end & dynamic tooltip
                block.setVisible(true);
                block.setManaged(true);
                block.setMouseTransparent(false);
                String formattedEnd = String.format(Locale.US,
                        (simTime == (long) simTime) ? "%.0f" : "%.1f", simTime);
                timeLabel.setText(seg.getStart() + "–" + formattedEnd);

                double executedDuration = simTime - seg.getStart();
                String tip = String.format(Locale.US,
                        "Tiến trình: %s (Đang thực thi)\nThời gian: %d → %s\nĐã chạy: %.1f",
                        name, seg.getStart(), formattedEnd, executedDuration);
                tt.setText(tip);
            } else {
                // Unreached future segment: hide and make mouse transparent
                block.setVisible(false);
                block.setManaged(false);
                block.setMouseTransparent(true);
            }
        }

        track.requestLayout();
        timelineAxis.requestLayout();
    }

    /**
     * Clears all rendered nodes, cached data, and unbinds geometry bindings cleanly.
     */
    public void clear() {
        unbindWidths();
        cachedSegments.clear();
        segmentBlocks.clear();
        nameLabels.clear();
        intervalLabels.clear();
        tooltips.clear();
        track.clearData();
        timelineAxis.clearData();
        track.getChildren().clear();
        timelineAxis.getChildren().clear();
        currentSimulatedTime = 0.0;
    }

    // =========================================================================
    // Inner Track & Axis components
    // =========================================================================

    /**
     * Replay execution track with playhead cursor and fractional layout calculation.
     */
    public static class ReplayTrack extends Pane {
        private int makespan = 1;
        private final List<GanttSegment> segments = new ArrayList<>();
        private double rightPadding = 0.0;
        private double simulatedTime = 0.0;
        private final Region playhead = new Region();

        public ReplayTrack() {
            playhead.getStyleClass().add("gantt-playhead");
            playhead.setMouseTransparent(true);
            playhead.setVisible(true);
        }

        void initPlayhead() {
            if (!getChildren().contains(playhead)) {
                getChildren().add(playhead);
            }
        }

        void setData(int makespan, List<GanttSegment> segs, double rightPadding) {
            this.makespan = Math.max(1, makespan);
            this.segments.clear();
            this.segments.addAll(segs);
            this.rightPadding = rightPadding;
            requestLayout();
        }

        void setSimulatedTime(double simTime) {
            this.simulatedTime = simTime;
        }

        void clearData() {
            this.segments.clear();
            this.makespan = 1;
            this.simulatedTime = 0.0;
        }

        public Region getPlayhead() {
            return playhead;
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
                if (child == playhead) {
                    continue;
                }
                if (i < segments.size()) {
                    GanttSegment s = segments.get(i);
                    if (s.getStart() > simulatedTime) {
                        child.resizeRelocate(0, 0, 0, 0);
                        continue;
                    }
                    double xStart = insetLeft + (s.getStart() * scale);
                    double effectiveEnd = Math.min((double) s.getEnd(), simulatedTime);
                    double xEnd = insetLeft + (effectiveEnd * scale);
                    double w = Math.max(1.0, xEnd - xStart);
                    child.resizeRelocate(xStart, insetTop, w, availableH);
                }
            }

            // Position playhead cursor line
            double playheadX = insetLeft + (simulatedTime * scale);
            playhead.resizeRelocate(playheadX, insetTop, 2.0, availableH);
            playhead.toFront();
        }
    }

    /**
     * Timeline ruler axis ensuring exact tick boundary alignment.
     */
    public static class ReplayTimelineAxis extends HBox {
        private int makespan = 1;
        private final List<Integer> boundaryTimes = new ArrayList<>();
        private ReplayTrack referenceTrack;
        private double rightPadding = 0.0;

        void setData(int makespan, List<Integer> times, ReplayTrack refTrack, double rightPadding) {
            this.makespan = Math.max(1, makespan);
            this.boundaryTimes.clear();
            this.boundaryTimes.addAll(times);
            this.referenceTrack = refTrack;
            this.rightPadding = rightPadding;
            requestLayout();
        }

        void clearData() {
            this.boundaryTimes.clear();
            this.referenceTrack = null;
            this.makespan = 1;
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
