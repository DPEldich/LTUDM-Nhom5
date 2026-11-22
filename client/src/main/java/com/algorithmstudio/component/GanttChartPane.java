package com.algorithmstudio.component;

import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GanttSegment;
import com.algorithmstudio.util.IconHelper;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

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
    private static final double NAV_BUTTON_SIZE = 32.0;
    private static final double NAV_RAIL_WIDTH = 34.0;
    private static final double NAV_RAIL_GAP = 6.0;

    private final HBox viewportRow = new HBox();
    private final ScrollPane scrollPane = new ScrollPane();
    private final VBox chartContent = new VBox();
    private final GanttTrack track = new GanttTrack();
    private final GanttTimelineAxis timelineAxis = new GanttTimelineAxis();
    private final VBox rightNavRail = new VBox();
    private final StackPane rightNavTrackSlot = new StackPane();
    private final Button nextButton = new Button();

    private final List<GanttSegment> renderedSegments = new ArrayList<>();
    private DoubleBinding contentWidthBinding;
    private int currentMakespan = 1;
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
        scrollPane.setMinWidth(0);
        scrollPane.setMaxWidth(Double.MAX_VALUE);
        scrollPane.setMinHeight(125);
        scrollPane.setPrefHeight(130);
        scrollPane.setFitToHeight(false);
        scrollPane.setFitToWidth(false);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setPannable(true);
        scrollPane.getStyleClass().add("gantt-scroll-pane");

        configureNavigationControl();

        HBox.setHgrow(scrollPane, Priority.ALWAYS);
        viewportRow.setSpacing(NAV_RAIL_GAP);
        viewportRow.setAlignment(Pos.TOP_LEFT);
        viewportRow.setMinWidth(0);
        viewportRow.setMaxWidth(Double.MAX_VALUE);
        viewportRow.setMinHeight(125);
        viewportRow.setPrefHeight(130);
        viewportRow.getStyleClass().add("gantt-viewport-row");
        viewportRow.getChildren().addAll(scrollPane, rightNavRail);
        VBox.setVgrow(viewportRow, Priority.ALWAYS);

        this.getChildren().add(viewportRow);
        setupNavigationListeners();
        updateNavigationState();
    }

    private void configureNavigationControl() {
        nextButton.setId("btnGanttNext");
        nextButton.getStyleClass().add("gantt-next-btn");
        nextButton.setGraphic(IconHelper.createIcon("chevron-right", 16));
        nextButton.setMinSize(NAV_BUTTON_SIZE, NAV_BUTTON_SIZE);
        nextButton.setPrefSize(NAV_BUTTON_SIZE, NAV_BUTTON_SIZE);
        nextButton.setMaxSize(NAV_BUTTON_SIZE, NAV_BUTTON_SIZE);
        nextButton.setFocusTraversable(true);
        nextButton.setAccessibleText("Cuộn tới khối thực thi tiếp theo trên giản đồ Gantt");
        nextButton.setAccessibleHelp("Nhấn một lần hoặc phím Space/Enter để cuộn tới đầu khối tiếp theo; nhấn đúp chuột để nhảy tới cuối giản đồ");

        Tooltip navTooltip = new Tooltip("Nhấn: tới khối thực thi tiếp theo\nNhấn đúp: nhảy tới cuối giản đồ");
        navTooltip.setShowDelay(Duration.millis(120));
        nextButton.setTooltip(navTooltip);

        nextButton.setOnAction(event -> stepNextSegment());

        nextButton.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() >= 2) {
                jumpToEnd();
                event.consume();
            }
        });

        nextButton.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER) {
                nextButton.fire();
                event.consume();
            }
        });

        DoubleBinding trackSlotHeight = Bindings.createDoubleBinding(
                () -> track.getHeight() > 0.0 ? track.getHeight() : 88.0,
                track.heightProperty()
        );
        rightNavTrackSlot.setAlignment(Pos.CENTER);
        rightNavTrackSlot.setMinWidth(NAV_RAIL_WIDTH);
        rightNavTrackSlot.setPrefWidth(NAV_RAIL_WIDTH);
        rightNavTrackSlot.setMaxWidth(NAV_RAIL_WIDTH);
        rightNavTrackSlot.minHeightProperty().bind(trackSlotHeight);
        rightNavTrackSlot.prefHeightProperty().bind(trackSlotHeight);
        rightNavTrackSlot.maxHeightProperty().bind(trackSlotHeight);
        rightNavTrackSlot.getStyleClass().add("gantt-nav-btn-slot");
        rightNavTrackSlot.getChildren().add(nextButton);

        rightNavRail.setAlignment(Pos.TOP_CENTER);
        rightNavRail.setMinWidth(NAV_RAIL_WIDTH);
        rightNavRail.setPrefWidth(NAV_RAIL_WIDTH);
        rightNavRail.setMaxWidth(NAV_RAIL_WIDTH);
        rightNavRail.getStyleClass().add("gantt-nav-rail");
        rightNavRail.getChildren().add(rightNavTrackSlot);
    }

    private void setupNavigationListeners() {
        scrollPane.hvalueProperty().addListener((obs, oldV, newV) -> updateNavigationState());
        scrollPane.hminProperty().addListener((obs, oldV, newV) -> updateNavigationState());
        scrollPane.hmaxProperty().addListener((obs, oldV, newV) -> updateNavigationState());
        scrollPane.viewportBoundsProperty().addListener((obs, oldB, newB) -> updateNavigationState());
        chartContent.widthProperty().addListener((obs, oldW, newW) -> updateNavigationState());
        track.widthProperty().addListener((obs, oldW, newW) -> updateNavigationState());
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

    public Button getNextButton() {
        return nextButton;
    }

    public double getLastCalculatedRenderWidth() {
        return lastCalculatedRenderWidth;
    }

    public double getLastUnitScale() {
        return lastUnitScale;
    }

    private void unbindContentWidths() {
        if (contentWidthBinding != null) {
            contentWidthBinding.dispose();
            contentWidthBinding = null;
        }
        chartContent.minWidthProperty().unbind();
        chartContent.prefWidthProperty().unbind();
        chartContent.maxWidthProperty().unbind();
        chartContent.setMinWidth(Region.USE_COMPUTED_SIZE);
        chartContent.setPrefWidth(Region.USE_COMPUTED_SIZE);
        chartContent.setMaxWidth(Region.USE_COMPUTED_SIZE);

        track.minWidthProperty().unbind();
        track.prefWidthProperty().unbind();
        track.maxWidthProperty().unbind();
        track.setMinWidth(Region.USE_COMPUTED_SIZE);
        track.setPrefWidth(Region.USE_COMPUTED_SIZE);
        track.setMaxWidth(Double.MAX_VALUE);

        timelineAxis.minWidthProperty().unbind();
        timelineAxis.prefWidthProperty().unbind();
        timelineAxis.maxWidthProperty().unbind();
        timelineAxis.setMinWidth(Region.USE_COMPUTED_SIZE);
        timelineAxis.setPrefWidth(Region.USE_COMPUTED_SIZE);
        timelineAxis.setMaxWidth(Double.MAX_VALUE);
    }

    public void renderGantt(CpuResponse data) {
        track.getChildren().clear();
        timelineAxis.getChildren().clear();
        track.clearData();
        timelineAxis.clearData();
        renderedSegments.clear();
        unbindContentWidths();
        lastCalculatedRenderWidth = 0.0;
        lastUnitScale = 0.0;
        currentMakespan = 1;
        scrollPane.setHvalue(scrollPane.getHmin());

        if (data == null || data.getSegments() == null || data.getSegments().isEmpty()) {
            updateNavigationState();
            return;
        }

        List<GanttSegment> segments = data.getSegments();
        renderedSegments.addAll(segments);
        int makespan = data.getMakespan();
        if (makespan <= 0) {
            makespan = segments.get(segments.size() - 1).getEnd();
        }
        if (makespan <= 0) makespan = 1;
        final int finalMakespan = makespan;
        this.currentMakespan = finalMakespan;

        // Calculate minimum unit width to ensure short segments are legible
        double baseUnitWidth = MIN_SEGMENT_LEGIBLE_WIDTH;
        if (segments.size() > 40) {
            baseUnitWidth = Math.max(14.0, MIN_SEGMENT_LEGIBLE_WIDTH - (segments.size() * 0.02));
        }
        final double minTotalRequired = Math.max(480.0, (finalMakespan * baseUnitWidth) + RULER_RIGHT_PADDING);

        // Bind content width to viewport with explicit safety upper bound MAX_RENDER_WIDTH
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
        updateNavigationState();
    }

    private double resolveContentWidth() {
        return contentWidthBinding != null ? contentWidthBinding.get() : chartContent.getWidth();
    }

    private void stepNextSegment() {
        if (renderedSegments.isEmpty() || track.getChildren().isEmpty()) {
            updateNavigationState();
            return;
        }
        Bounds vpBounds = scrollPane.getViewportBounds();
        double viewportW = vpBounds != null ? vpBounds.getWidth() : 0.0;
        double contentW = resolveContentWidth();
        if (viewportW <= 1.0 || contentW <= 1.0) {
            updateNavigationState();
            return;
        }

        double overflow = Math.max(0.0, contentW - viewportW);
        if (overflow <= 0.5) {
            updateNavigationState();
            return;
        }

        if (track.isNeedsLayout() || chartContent.isNeedsLayout()) {
            chartContent.applyCss();
            chartContent.layout();
        }

        double hmin = scrollPane.getHmin();
        double hmax = scrollPane.getHmax();
        double currentOffset = CpuGanttScrollHelper.hvalueToPixelOffset(scrollPane.getHvalue(), hmin, hmax, overflow);
        if (overflow - currentOffset <= 1.0) {
            updateNavigationState();
            return;
        }

        double trackLayoutX = track.getLayoutX();
        double trackInsetLeft = track.getInsets() != null ? track.getInsets().getLeft() : 0.0;
        double trackOriginX = trackLayoutX + trackInsetLeft;
        double baselineX = Math.max(currentOffset, trackOriginX);

        double insetRight = track.getInsets() != null ? track.getInsets().getRight() : 0.0;
        double fallbackTrackW = track.getWidth() > 10.0 ? track.getWidth() : contentW;
        double fallbackScale = CpuGanttScrollHelper.computeScale(
                fallbackTrackW, trackInsetLeft, insetRight, RULER_RIGHT_PADDING, currentMakespan
        );

        Double targetOffset = null;
        var trackChildren = track.getChildren();
        int count = Math.min(renderedSegments.size(), trackChildren.size());
        for (int i = 0; i < count; i++) {
            Node block = trackChildren.get(i);
            Bounds bounds = block.getBoundsInParent();
            double blockWidth = bounds != null ? bounds.getWidth() : 0.0;
            double blockStartX;
            if (bounds != null && blockWidth > 0.0) {
                blockStartX = trackLayoutX + bounds.getMinX();
            } else {
                GanttSegment seg = renderedSegments.get(i);
                blockStartX = trackOriginX + (seg.getStart() * fallbackScale);
                blockWidth = Math.max(1.0, seg.getDuration() * fallbackScale);
            }

            double tolerance = Math.min(1.5, Math.max(0.25, blockWidth * 0.25));
            if (blockStartX > baselineX + tolerance) {
                targetOffset = Math.min(overflow, Math.max(0.0, blockStartX));
                break;
            }
        }

        if (targetOffset == null) {
            targetOffset = overflow;
        }

        double targetH = CpuGanttScrollHelper.pixelOffsetToHvalue(targetOffset, hmin, hmax, overflow);
        scrollPane.setHvalue(targetH);
        updateNavigationState();
    }

    private void jumpToEnd() {
        if (renderedSegments.isEmpty() || track.getChildren().isEmpty()) {
            updateNavigationState();
            return;
        }
        Bounds vpBounds = scrollPane.getViewportBounds();
        double viewportW = vpBounds != null ? vpBounds.getWidth() : 0.0;
        double contentW = resolveContentWidth();
        if (viewportW <= 1.0 || contentW <= 1.0 || (contentW - viewportW) <= 0.5) {
            updateNavigationState();
            return;
        }
        scrollPane.setHvalue(scrollPane.getHmax());
        updateNavigationState();
    }

    private void updateNavigationState() {
        if (renderedSegments.isEmpty() || track.getChildren().isEmpty()) {
            nextButton.setDisable(true);
            return;
        }
        Bounds vpBounds = scrollPane.getViewportBounds();
        double viewportW = vpBounds != null ? vpBounds.getWidth() : 0.0;
        double contentW = resolveContentWidth();
        if (viewportW <= 1.0 || contentW <= 1.0) {
            nextButton.setDisable(true);
            return;
        }

        double overflow = contentW - viewportW;
        if (overflow <= 0.5) {
            nextButton.setDisable(true);
            return;
        }

        double hmin = scrollPane.getHmin();
        double hmax = scrollPane.getHmax();
        if (hmax <= hmin) {
            nextButton.setDisable(true);
            return;
        }

        double currentOffset = CpuGanttScrollHelper.hvalueToPixelOffset(scrollPane.getHvalue(), hmin, hmax, overflow);
        boolean atEnd = (overflow - currentOffset) <= 1.0;
        nextButton.setDisable(atEnd);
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

        void clearData() {
            this.segments.clear();
            this.makespan = 1;
            this.rightPadding = 0.0;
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

        void clearData() {
            this.boundaryTimes.clear();
            this.referenceTrack = null;
            this.makespan = 1;
            this.rightPadding = 0.0;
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
