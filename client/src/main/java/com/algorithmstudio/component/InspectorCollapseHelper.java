package com.algorithmstudio.component;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared helper for collapsible configuration inspector on both CPU and Graph workspaces (UI-FLOAT-COLLAPSE-20261028).
 *
 * Requirements:
 * - Header icon OR title click collapses inspector to a narrow 48-56px strip showing one restore icon.
 * - CPU existing title "Thuật toán" is trigger; Graph "Cấu hình phân tích" is trigger.
 * - Whole header keyboard accessible button, tooltip/accessibility state.
 * - All lower config controls hidden and excluded from focus while collapsed.
 * - Right visualization expands to fill released width (Gantt metrics process table, graph canvas and results).
 * - Expand restores prior width, values, selection, and scroll position.
 * - State independent for each open workspace/tab, no disk persistence required.
 * - Smooth actual layout-width animation about 220-280ms with easing, content fade/clip, right pane resizes simultaneously.
 * - Rapid repeated toggles interrupt/reverse from current width without stale completion handlers or stacked animations.
 * - Respects reduced motion.
 * - Dispose lifecycle support.
 */
public class InspectorCollapseHelper {

    private static final PseudoClass COLLAPSED_PSEUDO = PseudoClass.getPseudoClass("inspector-collapsed");
    private static final double DEFAULT_COLLAPSED_WIDTH = 52.0;
    private static final int ANIMATION_DURATION_MS = 250;

    private static class NodeState {
        final boolean visible;
        final boolean managed;
        final boolean focusTraversable;
        NodeState(boolean v, boolean m, boolean ft) {
            this.visible = v;
            this.managed = m;
            this.focusTraversable = ft;
        }
    }

    private final ScrollPane scrollPane;
    private final Pane inspectorContent;
    private final Pane headerTrigger;
    private final Label titleLabel;
    private final Node headerIcon;
    private final List<Node> collapsibleNodes = new ArrayList<>();
    private final Map<Node, NodeState> initialStates = new HashMap<>();

    private final double expandedWidth;
    private final double collapsedWidth;
    private final DoubleProperty animatedWidth;
    private final DoubleProperty contentOpacity = new SimpleDoubleProperty(1.0);
    private final BooleanProperty collapsedProperty = new SimpleBooleanProperty(false);

    private Timeline activeTransition;
    private double savedVValue = 0.0;
    private final ScrollPane.ScrollBarPolicy originalHbarPolicy;
    private final ScrollPane.ScrollBarPolicy originalVbarPolicy;
    private final double originalContentMaxWidth;
    private final Insets originalContentPadding;
    private final Insets originalHeaderPadding;
    private final Pos originalHeaderAlignment;
    private final double originalHeaderMinWidth;
    private final double originalHeaderPrefWidth;
    private final double originalHeaderMaxWidth;

    private final Tooltip headerTooltip = new Tooltip("Thu gọn cấu hình");
    private StackPane restoreIconBox;
    private Node toggleArrow;
    private final Rectangle clipRect = new Rectangle();

    private boolean disposed = false;

    public InspectorCollapseHelper(ScrollPane scrollPane, Pane inspectorContent, Pane headerTrigger,
                                   Label titleLabel, Node headerIcon, List<Node> lowerNodes,
                                   double expandedWidth, double collapsedWidth) {
        this.scrollPane = scrollPane;
        this.inspectorContent = inspectorContent;
        this.headerTrigger = headerTrigger;
        this.titleLabel = titleLabel;
        this.headerIcon = headerIcon;
        if (lowerNodes != null) {
            this.collapsibleNodes.addAll(lowerNodes);
            for (Node n : lowerNodes) {
                if (n != null) {
                    initialStates.put(n, new NodeState(n.isVisible(), n.isManaged(), n.isFocusTraversable()));
                }
            }
        }
        this.expandedWidth = expandedWidth > 0 ? expandedWidth : 300.0;
        this.collapsedWidth = (collapsedWidth >= 48.0 && collapsedWidth <= 56.0) ? collapsedWidth : DEFAULT_COLLAPSED_WIDTH;
        this.animatedWidth = new SimpleDoubleProperty(this.expandedWidth);

        // Capture original scroll policies and max widths
        this.originalHbarPolicy = scrollPane.getHbarPolicy();
        this.originalVbarPolicy = scrollPane.getVbarPolicy();
        this.originalContentMaxWidth = inspectorContent.getMaxWidth() > 0 ? inspectorContent.getMaxWidth() : 320.0;
        this.originalContentPadding = inspectorContent.getPadding();
        this.originalHeaderPadding = headerTrigger.getPadding();
        this.originalHeaderAlignment = (headerTrigger instanceof HBox hbox) ? hbox.getAlignment() : Pos.CENTER_LEFT;
        this.originalHeaderMinWidth = headerTrigger.getMinWidth();
        this.originalHeaderPrefWidth = headerTrigger.getPrefWidth();
        this.originalHeaderMaxWidth = headerTrigger.getMaxWidth();

        init();
    }

    private void init() {
        // Ensure minWidth in FXML does not block collapse
        scrollPane.setMinWidth(0);
        inspectorContent.setMinWidth(0);
        headerTrigger.setMinWidth(0);

        bindAnimatedWidth();
        setContentWidth(expandedWidth);

        // Content opacity listener for smooth fading of lower sections, title and icons
        contentOpacity.addListener((obs, o, n) -> {
            double op = n.doubleValue();
            for (Node node : collapsibleNodes) {
                if (node != null) {
                    node.setOpacity(op);
                }
            }
            if (titleLabel != null) {
                titleLabel.setOpacity(op);
            }
            if (toggleArrow != null) {
                toggleArrow.setOpacity(op);
            }
            if (headerIcon != null) {
                headerIcon.setOpacity(op);
            }
            if (restoreIconBox != null) {
                restoreIconBox.setOpacity(Math.max(0.0, Math.min(1.0, 1.0 - op)));
            }
        });

        // Setup clipping on scrollPane to prevent visual bleeding during smooth slide
        clipRect.widthProperty().bind(scrollPane.widthProperty());
        clipRect.heightProperty().bind(scrollPane.heightProperty());
        scrollPane.setClip(clipRect);

        // Configure header as keyboard-accessible trigger button
        headerTrigger.setFocusTraversable(true);
        headerTrigger.setAccessibleRole(AccessibleRole.BUTTON);
        headerTrigger.setAccessibleText("Thu gọn cấu hình");
        headerTrigger.setCursor(Cursor.HAND);
        headerTrigger.getStyleClass().add("inspector-header-trigger");
        Tooltip.install(headerTrigger, headerTooltip);

        // Click on whole header or child trigger icon/title toggles
        headerTrigger.setOnMouseClicked(e -> toggle());
        headerTrigger.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                toggle();
                e.consume();
            }
        });

        if (titleLabel != null) {
            titleLabel.setCursor(Cursor.HAND);
            titleLabel.setOnMouseClicked(e -> {
                toggle();
                e.consume();
            });
        }
        if (headerIcon != null) {
            headerIcon.setCursor(Cursor.HAND);
            headerIcon.setOnMouseClicked(e -> {
                toggle();
                e.consume();
            });
        }

        // Setup restore icon and toggle indicator
        setupHeaderDecorations();
    }

    private void bindAnimatedWidth() {
        scrollPane.minWidthProperty().bind(animatedWidth);
        scrollPane.prefWidthProperty().bind(animatedWidth);
        scrollPane.maxWidthProperty().bind(animatedWidth);
    }

    private void unbindAnimatedWidth() {
        scrollPane.minWidthProperty().unbind();
        scrollPane.prefWidthProperty().unbind();
        scrollPane.maxWidthProperty().unbind();
    }

    private void setContentWidth(double width) {
        inspectorContent.setMinWidth(width);
        inspectorContent.setPrefWidth(width);
        inspectorContent.setMaxWidth(width);
    }

    private void setupHeaderDecorations() {
        // Create subtle toggle arrow indicator on the right of header
        toggleArrow = createCollapseChevron();
        if (headerTrigger instanceof HBox hbox && !hbox.getChildren().contains(toggleArrow)) {
            hbox.getChildren().add(toggleArrow);
        }

        // Create standalone restore icon
        restoreIconBox = new StackPane();
        restoreIconBox.getStyleClass().add("inspector-restore-icon-box");
        restoreIconBox.setAlignment(Pos.CENTER);
        restoreIconBox.setPrefSize(36.0, 36.0);
        restoreIconBox.setMinSize(36.0, 36.0);
        restoreIconBox.setMaxSize(36.0, 36.0);
        restoreIconBox.setPickOnBounds(true);
        restoreIconBox.setMouseTransparent(false);
        restoreIconBox.setCursor(Cursor.HAND);
        restoreIconBox.setFocusTraversable(true);
        restoreIconBox.setAccessibleRole(AccessibleRole.BUTTON);
        restoreIconBox.setAccessibleText("Mở rộng cấu hình");
        restoreIconBox.setOnMouseClicked(e -> {
            toggle();
            e.consume();
        });
        restoreIconBox.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                toggle();
                e.consume();
            }
        });
        restoreIconBox.setVisible(false);
        restoreIconBox.setManaged(false);

        SVGPath restoreSvg = new SVGPath();
        // Chevron right icon for restore
        restoreSvg.setContent("M 10 6 L 16 12 L 10 18");
        restoreSvg.getStyleClass().add("inspector-restore-svg");
        restoreIconBox.getChildren().add(restoreSvg);

        headerTrigger.getChildren().add(restoreIconBox);

        // Keep restoreIconBox positioned centered in the collapsed width during layout
        Runnable repositionRestoreIcon = () -> {
            if (restoreIconBox.isManaged()) return;
            double boxW = 36.0;
            double boxH = 36.0;
            double iconX = Math.max(0.0, (collapsedWidth - boxW) / 2.0);
            double hH = headerTrigger.getHeight() > 0 ? headerTrigger.getHeight() : 36.0;
            double iconY = Math.max(0.0, (hH - boxH) / 2.0);
            restoreIconBox.resizeRelocate(iconX, iconY, boxW, boxH);
        };

        headerTrigger.widthProperty().addListener((obs, o, n) -> repositionRestoreIcon.run());
        headerTrigger.heightProperty().addListener((obs, o, n) -> repositionRestoreIcon.run());
    }

    private Node createCollapseChevron() {
        StackPane box = new StackPane();
        box.getStyleClass().add("inspector-collapse-indicator");
        box.setAlignment(Pos.CENTER_RIGHT);
        box.setMouseTransparent(true);

        SVGPath svg = new SVGPath();
        // Chevron left icon for collapse
        svg.setContent("M 14 6 L 8 12 L 14 18");
        svg.getStyleClass().add("inspector-collapse-svg");
        box.getChildren().add(svg);
        return box;
    }

    public void toggle() {
        if (disposed) return;
        setCollapsed(!isCollapsed());
    }

    public void setCollapsed(boolean collapse) {
        setCollapsed(collapse, true);
    }

    public void setCollapsed(boolean collapse, boolean animate) {
        if (disposed) return;
        if (this.collapsedProperty.get() == collapse && activeTransition == null) return;

        double currentW = activeTransition == null && scrollPane.getWidth() > 0
                ? scrollPane.getWidth() : animatedWidth.get();
        double currentOpacity = contentOpacity.get();

        // stop() rewinds the playhead; preserve the frame before reversing direction.
        if (activeTransition != null) {
            activeTransition.setOnFinished(null);
            activeTransition.stop();
            activeTransition = null;
        }
        animatedWidth.set(currentW);
        contentOpacity.set(currentOpacity);
        bindAnimatedWidth();

        // Keep controls at their expanded size and let the viewport clip the fade.
        setContentWidth(expandedWidth);

        boolean previousState = this.collapsedProperty.get();
        this.collapsedProperty.set(collapse);

        if (collapse && !previousState) {
            // Save scroll position before collapsing and reset to top to prevent empty header
            savedVValue = scrollPane.getVvalue();
            scrollPane.setVvalue(0.0);
        }

        double targetW = collapse ? collapsedWidth : expandedWidth;
        double targetOpacity = collapse ? 0.0 : 1.0;

        // Check reduced motion preference or explicit non-animated request
        boolean isReducedMotion = isReducedMotionEnabled();
        if (!animate || isReducedMotion || scrollPane.getScene() == null || Math.abs(currentW - targetW) < 0.5) {
            animatedWidth.set(targetW);
            contentOpacity.set(targetOpacity);
            applyPresentation(collapse);
            return;
        }

        // When expanding, make nodes visible immediately under clip so they slide and fade in smoothly
        if (!collapse) {
            scrollPane.getStyleClass().remove("inspector-collapsed");
            scrollPane.pseudoClassStateChanged(COLLAPSED_PSEUDO, false);
            inspectorContent.pseudoClassStateChanged(COLLAPSED_PSEUDO, false);
            headerTrigger.pseudoClassStateChanged(COLLAPSED_PSEUDO, false);

            headerTrigger.setMinWidth(originalHeaderMinWidth);
            headerTrigger.setPrefWidth(originalHeaderPrefWidth);
            headerTrigger.setMaxWidth(originalHeaderMaxWidth);
            if (headerTrigger instanceof HBox hbox) {
                hbox.setAlignment(originalHeaderAlignment != null ? originalHeaderAlignment : Pos.CENTER_LEFT);
            }
            headerTrigger.setPadding(originalHeaderPadding != null ? originalHeaderPadding : Insets.EMPTY);

            revealLowerControls(true);
            if (restoreIconBox != null) {
                restoreIconBox.setVisible(true);
            }
            if (titleLabel != null) {
                titleLabel.setVisible(true);
            }
            if (headerIcon != null) {
                headerIcon.setVisible(true);
            }
            if (toggleArrow != null) {
                toggleArrow.setVisible(true);
            }
        } else {
            // When collapsing, enable restore icon under fade
            if (restoreIconBox != null) {
                restoreIconBox.setVisible(true);
                double boxW = 36.0;
                double boxH = 36.0;
                double iconX = Math.max(0.0, (collapsedWidth - boxW) / 2.0);
                double hH = headerTrigger.getHeight() > 0 ? headerTrigger.getHeight() : 36.0;
                double iconY = Math.max(0.0, (hH - boxH) / 2.0);
                restoreIconBox.resizeRelocate(iconX, iconY, boxW, boxH);
            }
        }

        // Calculate smooth duration based on remaining distance (220-280ms range)
        double distanceRatio = Math.abs(currentW - targetW) / Math.abs(expandedWidth - collapsedWidth);
        long durationMs = Math.max(80, (long) (ANIMATION_DURATION_MS * distanceRatio));

        Timeline transition = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(animatedWidth, currentW),
                        new KeyValue(contentOpacity, currentOpacity)),
                new KeyFrame(Duration.millis(durationMs),
                        new KeyValue(animatedWidth, targetW, Interpolator.EASE_BOTH),
                        new KeyValue(contentOpacity, targetOpacity, Interpolator.EASE_BOTH))
        );

        activeTransition = transition;
        transition.setOnFinished(e -> {
            if (activeTransition != transition || disposed) return;
            activeTransition = null;
            applyPresentation(collapse);
        });

        transition.play();
    }

    private void applyPresentation(boolean collapsed) {
        animatedWidth.set(collapsed ? collapsedWidth : expandedWidth);
        contentOpacity.set(collapsed ? 0.0 : 1.0);

        // Update pseudo-classes and CSS styling
        scrollPane.pseudoClassStateChanged(COLLAPSED_PSEUDO, collapsed);
        inspectorContent.pseudoClassStateChanged(COLLAPSED_PSEUDO, collapsed);
        headerTrigger.pseudoClassStateChanged(COLLAPSED_PSEUDO, collapsed);

        if (collapsed) {
            if (!scrollPane.getStyleClass().contains("inspector-collapsed")) scrollPane.getStyleClass().add("inspector-collapsed");
            scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            scrollPane.setVvalue(0.0);

            headerTooltip.setText("Mở rộng cấu hình");
            headerTrigger.setAccessibleText("Mở rộng cấu hình");

            // Exclude header title and regular icon from minWidth calculations so header fits in 52px
            if (titleLabel != null) {
                titleLabel.setVisible(false);
                titleLabel.setManaged(false);
            }
            if (headerIcon != null) {
                headerIcon.setVisible(false);
                headerIcon.setManaged(false);
            }
            if (toggleArrow != null) {
                toggleArrow.setVisible(false);
                toggleArrow.setManaged(false);
            }

            // Collapsed header fits collapsedWidth exactly and centers the single restore icon
            if (headerTrigger instanceof HBox hbox) {
                hbox.setAlignment(Pos.CENTER);
            }
            headerTrigger.setPadding(Insets.EMPTY);
            headerTrigger.setMinWidth(0);
            headerTrigger.setPrefWidth(collapsedWidth);
            headerTrigger.setMaxWidth(collapsedWidth);

            inspectorContent.setPadding(new Insets(8, 0, 8, 0));

            if (restoreIconBox != null) {
                restoreIconBox.setVisible(true);
                restoreIconBox.setManaged(true);
                restoreIconBox.setOpacity(1.0);
            }

            // Exclude lower controls from layout and focus by setting visible=false, managed=false
            revealLowerControls(false);

            setContentWidth(collapsedWidth);
        } else {
            scrollPane.getStyleClass().remove("inspector-collapsed");
            scrollPane.setVbarPolicy(originalVbarPolicy != null ? originalVbarPolicy : ScrollPane.ScrollBarPolicy.AS_NEEDED);
            scrollPane.setHbarPolicy(originalHbarPolicy != null ? originalHbarPolicy : ScrollPane.ScrollBarPolicy.NEVER);

            headerTooltip.setText("Thu gọn cấu hình");
            headerTrigger.setAccessibleText("Thu gọn cấu hình");

            // Restore header title and icon
            if (restoreIconBox != null) {
                restoreIconBox.setVisible(false);
                restoreIconBox.setManaged(false);
            }
            if (titleLabel != null) {
                titleLabel.setManaged(true);
                titleLabel.setVisible(true);
                titleLabel.setOpacity(1.0);
            }
            if (headerIcon != null) {
                headerIcon.setManaged(true);
                headerIcon.setVisible(true);
                headerIcon.setOpacity(1.0);
            }
            if (toggleArrow != null) {
                toggleArrow.setManaged(true);
                toggleArrow.setVisible(true);
                toggleArrow.setOpacity(1.0);
            }

            if (headerTrigger instanceof HBox hbox) {
                hbox.setAlignment(originalHeaderAlignment != null ? originalHeaderAlignment : Pos.CENTER_LEFT);
            }
            headerTrigger.setPadding(originalHeaderPadding != null ? originalHeaderPadding : Insets.EMPTY);
            headerTrigger.setMinWidth(originalHeaderMinWidth);
            headerTrigger.setPrefWidth(originalHeaderPrefWidth);
            headerTrigger.setMaxWidth(originalHeaderMaxWidth);
            inspectorContent.setPadding(originalContentPadding != null ? originalContentPadding : Insets.EMPTY);

            // Restore lower controls and scroll position
            revealLowerControls(true);
            scrollPane.setVvalue(savedVValue);

            // Keep the expanded inspector width: a populated Gantt has a large
            // preferred width and must scroll instead of squeezing this pane.
            inspectorContent.setMinWidth(0);
            inspectorContent.setPrefWidth(expandedWidth);
            inspectorContent.setMaxWidth(originalContentMaxWidth);
        }
    }

    private void revealLowerControls(boolean visible) {
        for (Node node : collapsibleNodes) {
            if (node != null) {
                NodeState state = initialStates.get(node);
                if (visible) {
                    node.setVisible(state != null ? state.visible : true);
                    node.setManaged(state != null ? state.managed : true);
                } else {
                    node.setVisible(false);
                    node.setManaged(false);
                }
            }
        }
    }

    private boolean isReducedMotionEnabled() {
        try {
            String prop = System.getProperty("javafx.animation.reducedmotion");
            if ("true".equalsIgnoreCase(prop)) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public boolean isCollapsed() {
        return collapsedProperty.get();
    }

    public BooleanProperty collapsedProperty() {
        return collapsedProperty;
    }

    public DoubleProperty animatedWidthProperty() {
        return animatedWidth;
    }

    public DoubleProperty contentOpacityProperty() {
        return contentOpacity;
    }

    public double getExpandedWidth() {
        return expandedWidth;
    }

    public double getCollapsedWidth() {
        return collapsedWidth;
    }

    public ScrollPane getScrollPane() {
        return scrollPane;
    }

    public Pane getInspectorContent() {
        return inspectorContent;
    }

    public Pane getHeaderTrigger() {
        return headerTrigger;
    }

    public StackPane getRestoreIconBox() {
        return restoreIconBox;
    }

    public void collapse() {
        setCollapsed(true);
    }

    public void expand() {
        setCollapsed(false);
    }

    public void dispose() {
        if (disposed) return;
        disposed = true;
        if (activeTransition != null) {
            activeTransition.setOnFinished(null);
            activeTransition.stop();
            activeTransition = null;
        }
        unbindAnimatedWidth();
        collapsibleNodes.clear();
        initialStates.clear();
    }
}
