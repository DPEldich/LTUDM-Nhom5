package com.algorithmstudio.component;

import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.service.graph.GraphEdge;
import com.algorithmstudio.service.graph.GraphSolveResult;
import com.algorithmstudio.service.graph.GraphSolveStatus;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.QuadCurve;
import javafx.scene.shape.Shape;
import javafx.scene.transform.Scale;
import javafx.stage.Window;

import java.util.*;

/**
 * Visual Graph rendering component for the main workspace view (MN-02).
 * Supports interactive dragging with continuous collision and boundary checking,
 * scene graph caching, synchronous edge updates, responsive auto-scaling,
 * symmetric listener lifecycle management, and immutable layout snapshot export.
 */
public class GraphCanvas extends Pane {

    private final Group contentGroup = new Group();
    private final Scale scaleTransform = new Scale(1.0, 1.0, 0, 0);

    // Layer groups inside contentGroup to guarantee proper z-ordering:
    // edges at bottom, then badges, then arrows, then nodes on top.
    private final Group edgesLayer = new Group();
    private final Group badgesLayer = new Group();
    private final Group arrowsLayer = new Group();
    private final Group nodesLayer = new Group();

    // Scene graph view cache
    private final Map<String, NodeView> nodeViewMap = new LinkedHashMap<>();
    private final Map<Integer, EdgeView> edgeViewMap = new LinkedHashMap<>();

    private GraphLayoutSnapshot currentLayout;
    private GraphSolveResult lastResult;

    private java.util.function.BiConsumer<String, MouseButton> onEndpointSelected;

    public void setOnEndpointSelected(java.util.function.BiConsumer<String, MouseButton> handler) {
        onEndpointSelected = handler;
    }

    public void selectEndpoints(String source, String destination) {
        if (lastResult == null || currentLayout == null) return;
        renderGraph(new GraphSolveResult(GraphSolveStatus.NO_PATH,
                lastResult.algorithm(), lastResult.mode(), source, destination,
                lastResult.nodes(), lastResult.edges(), List.of(), List.of(),
                -1L, 0L, "Chưa phân tích"), currentLayout.getRevision());
    }

    private void styleEndpoint(StackPane pane, String node, GraphSolveResult result) {
        pane.getStyleClass().removeAll("graph-node-source", "graph-node-destination");
        if (node.equals(result.source())) pane.getStyleClass().add("graph-node-source");
        if (node.equals(result.destination())) pane.getStyleClass().add("graph-node-destination");
    }

    // Dragging state
    private boolean isDragging = false;
    private String draggingNodeId = null;
    private double dragOffsetX = 0.0;
    private double dragOffsetY = 0.0;

    private Scene attachedScene = null;
    private Window attachedWindow = null;

    // Stored change listeners for robust symmetric attach/detach without leaks
    final ChangeListener<Scene> sceneListener = (obs, oldScene, newScene) -> onSceneChanged(oldScene, newScene);
    final ChangeListener<Window> windowListener = (obs, oldWin, newWin) -> onWindowChanged(oldWin, newWin);
    final ChangeListener<Boolean> windowFocusListener = (obs, wasFocused, isFocused) -> {
        if (!isFocused && (attachedWindow == null || obs == attachedWindow.focusedProperty())) {
            endDrag();
        }
    };
    final ChangeListener<Boolean> windowShowingListener = (obs, wasShowing, isShowing) -> {
        if (!isShowing && (attachedWindow == null || obs == attachedWindow.showingProperty())) {
            endDrag();
        }
    };

    public GraphCanvas() {
        contentGroup.getTransforms().setAll(scaleTransform);
        contentGroup.getChildren().setAll(edgesLayer, badgesLayer, arrowsLayer, nodesLayer);
        this.getChildren().add(contentGroup);
        this.setMinSize(0, 0);
        this.setPrefSize(1180, 580);
        this.getStyleClass().add("graph-canvas-pane");

        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(this.widthProperty());
        clip.heightProperty().bind(this.heightProperty());
        this.setClip(clip);

        // Canvas cleanup handlers
        this.setOnMouseReleased(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                endDrag();
            }
        });

        this.setOnMouseExited(event -> {
            if (!event.isPrimaryButtonDown()) {
                endDrag();
            }
        });

        this.disabledProperty().addListener((obs, oldV, disabled) -> {
            if (disabled) {
                endDrag();
            }
        });

        this.sceneProperty().addListener(sceneListener);
        if (this.getScene() != null) {
            onSceneChanged(null, this.getScene());
        }
    }

    private void onSceneChanged(Scene oldScene, Scene newScene) {
        endDrag();
        if (oldScene != null) {
            oldScene.windowProperty().removeListener(windowListener);
        }
        attachedScene = newScene;
        if (newScene != null) {
            newScene.windowProperty().addListener(windowListener);
            onWindowChanged(attachedWindow, newScene.getWindow());
        } else {
            onWindowChanged(attachedWindow, null);
        }
    }

    private void onWindowChanged(Window oldWin, Window newWin) {
        endDrag();
        if (oldWin != null) {
            oldWin.focusedProperty().removeListener(windowFocusListener);
            oldWin.showingProperty().removeListener(windowShowingListener);
        }
        attachedWindow = newWin;
        if (newWin != null) {
            newWin.focusedProperty().addListener(windowFocusListener);
            newWin.showingProperty().addListener(windowShowingListener);
        }
    }

    public void dispose() {
        endDrag();
        this.sceneProperty().removeListener(sceneListener);
        if (attachedScene != null) {
            attachedScene.windowProperty().removeListener(windowListener);
            attachedScene = null;
        }
        if (attachedWindow != null) {
            attachedWindow.focusedProperty().removeListener(windowFocusListener);
            attachedWindow.showingProperty().removeListener(windowShowingListener);
            attachedWindow = null;
        }
    }

    Scene getAttachedScene() {
        return attachedScene;
    }

    Window getAttachedWindow() {
        return attachedWindow;
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        double w = getWidth();
        double h = getHeight();
        if (w > 0 && h > 0) {
            double logicalW = currentLayout != null ? currentLayout.getLogicalWidth() : GraphLayoutFactory.DEFAULT_LOGICAL_WIDTH;
            double logicalH = currentLayout != null ? currentLayout.getLogicalHeight() : GraphLayoutFactory.DEFAULT_LOGICAL_HEIGHT;
            double scaleX = w / logicalW;
            double scaleY = h / logicalH;
            double scale = Math.min(scaleX, scaleY);
            // Fit logical space uniformly without minimum scale causing overflow.
            // Cap at 1.30 to avoid over-zooming on ultra-wide screens.
            scale = Math.min(scale, 1.30);
            scaleTransform.setX(scale);
            scaleTransform.setY(scale);

            double renderedW = logicalW * scale;
            double renderedH = logicalH * scale;
            double dx = Math.max(0, (w - renderedW) / 2.0);
            double dy = Math.max(0, (h - renderedH) / 2.0);
            contentGroup.setLayoutX(dx);
            contentGroup.setLayoutY(dy);
        }
    }

    /**
     * Primary metadata-aware rendering using the immutable GraphSolveResult model.
     * Retains layout coordinates if existing layout is compatible with the given result and revision.
     */
    public void renderGraph(GraphSolveResult result) {
        long rev = currentLayout != null ? currentLayout.getRevision() : 1L;
        renderGraph(result, rev);
    }

    /**
     * Primary metadata-aware rendering with explicit data revision tracking.
     */
    public void renderGraph(GraphSolveResult result, long revision) {
        if (result == null || result.nodes() == null || result.edges() == null) {
            clearCanvas();
            return;
        }

        List<String> nodes = result.nodes();
        List<GraphEdge> edges = result.edges();
        String mode = result.mode() != null ? result.mode() : "Undirected";

        // Check if existing scene graph can be preserved (same topology & same revision)
        boolean sameTopology = lastResult != null
                && currentLayout != null
                && currentLayout.getRevision() == revision
                && Objects.equals(lastResult.nodes(), nodes)
                && edgesMatch(lastResult.edges(), edges)
                && Objects.equals(lastResult.mode(), mode);

        if (sameTopology) {
            // Update styles and highlights without recreating scene graph nodes
            updateStylesAndHighlights(result);
            this.lastResult = result;
            return;
        }

        // Check if layout coordinates can be preserved across same vertex set and revision
        boolean canPreserveLayout = currentLayout != null
                && currentLayout.getRevision() == revision
                && nodesMatch(currentLayout.getNodeNames(), nodes);

        if (!canPreserveLayout) {
            this.currentLayout = GraphLayoutFactory.createInitialLayout(nodes, revision);
        }

        // Rebuild scene graph caching nodes and edges
        rebuildSceneGraph(result);
        this.lastResult = result;
        requestLayout();
    }

    /**
     * Backward-compatible render method for GraphResponse.
     */
    public void renderGraph(GraphResponse data) {
        long rev = currentLayout != null ? currentLayout.getRevision() : 1L;
        renderGraph(data, rev);
    }

    /**
     * Backward-compatible render method for GraphResponse with explicit revision.
     */
    public void renderGraph(GraphResponse data, long revision) {
        if (data == null) {
            clearCanvas();
            return;
        }

        if (data.getSolveResult() != null) {
            renderGraph(data.getSolveResult(), revision);
            return;
        }

        if (data.getNodes() == null || data.getEdges() == null) {
            clearCanvas();
            return;
        }

        List<String> nodes = data.getNodes();
        List<GraphEdge> edges = new ArrayList<>();
        List<Object[]> rawEdges = data.getEdges();
        for (int i = 0; i < rawEdges.size(); i++) {
            Object[] re = rawEdges.get(i);
            if (re != null && re.length >= 3) {
                int w = re[2] instanceof Number num ? num.intValue() : 1;
                edges.add(new GraphEdge(i, String.valueOf(re[0]), String.valueOf(re[1]), w));
            }
        }

        String mode = data.getMode() != null ? data.getMode() : "Undirected";
        List<Integer> pathEdgeIds = data.getPathEdgeIds() != null ? data.getPathEdgeIds() : Collections.emptyList();
        List<String> path = data.getPath() != null ? data.getPath() : Collections.emptyList();

        GraphSolveResult res = new GraphSolveResult(
                data.getTotalCost() >= 0 && !path.isEmpty() ? GraphSolveStatus.FOUND : GraphSolveStatus.NO_PATH,
                data.getAlgorithm(),
                mode,
                data.getSource(),
                data.getDestination(),
                nodes,
                edges,
                path,
                pathEdgeIds,
                data.getTotalCost(),
                0L,
                ""
        );
        renderGraph(res, revision);
    }

    public void clear() {
        clearCanvas();
    }

    private void clearCanvas() {
        endDrag();
        edgesLayer.getChildren().clear();
        badgesLayer.getChildren().clear();
        arrowsLayer.getChildren().clear();
        nodesLayer.getChildren().clear();
        nodeViewMap.clear();
        edgeViewMap.clear();
        currentLayout = null;
        lastResult = null;
    }

    private void updateStylesAndHighlights(GraphSolveResult result) {
        Set<String> pathNodes = new HashSet<>(result.path() != null ? result.path() : Collections.emptyList());
        Set<Integer> pathEdgeIds = new HashSet<>(result.pathEdgeIds() != null ? result.pathEdgeIds() : Collections.emptyList());

        for (Map.Entry<String, NodeView> entry : nodeViewMap.entrySet()) {
            styleEndpoint(entry.getValue().pane, entry.getKey(), result);
            boolean isPath = pathNodes.contains(entry.getKey());
            if (isPath && !entry.getValue().pane.getStyleClass().contains("graph-node-path")) {
                entry.getValue().pane.getStyleClass().add("graph-node-path");
            } else if (!isPath) {
                entry.getValue().pane.getStyleClass().remove("graph-node-path");
            }
        }

        for (Map.Entry<Integer, EdgeView> entry : edgeViewMap.entrySet()) {
            boolean isPath = pathEdgeIds.contains(entry.getKey());
            EdgeView ev = entry.getValue();
            if (isPath && !ev.shape.getStyleClass().contains("graph-edge-path")) {
                ev.shape.getStyleClass().add("graph-edge-path");
            } else if (!isPath) {
                ev.shape.getStyleClass().remove("graph-edge-path");
            }
            if (ev.arrow != null) {
                ev.arrow.getStyleClass().setAll(isPath ? "graph-edge-arrow-path" : "graph-edge-arrow");
            }
        }

        updateEdgeGeometries();
    }

    private void rebuildSceneGraph(GraphSolveResult result) {
        endDrag();
        edgesLayer.getChildren().clear();
        badgesLayer.getChildren().clear();
        arrowsLayer.getChildren().clear();
        nodesLayer.getChildren().clear();
        nodeViewMap.clear();
        edgeViewMap.clear();

        List<String> nodes = result.nodes();
        List<GraphEdge> edges = result.edges();
        String mode = result.mode() != null ? result.mode() : "Undirected";
        Set<Integer> pathEdgeIds = new HashSet<>(result.pathEdgeIds() != null ? result.pathEdgeIds() : Collections.emptyList());
        Set<String> pathNodes = new HashSet<>(result.path() != null ? result.path() : Collections.emptyList());

        Map<String, double[]> positions = currentLayout.toLegacyPositions();
        List<GraphGeometryHelper.EdgeGeometry> edgeGeoms = GraphGeometryHelper.computeEdgesGeometry(edges, positions, mode);

        // 1. Build Edge Views
        for (GraphGeometryHelper.EdgeGeometry eg : edgeGeoms) {
            boolean isPath = pathEdgeIds.contains(eg.edgeId());
            Shape shape;
            if (eg.isSelfLoop()) {
                Circle loop = new Circle(eg.loopCenterX(), eg.loopCenterY(), eg.loopRadius());
                loop.setFill(Color.TRANSPARENT);
                loop.getStyleClass().add("graph-edge");
                if (isPath) {
                    loop.getStyleClass().add("graph-edge-path");
                }
                shape = loop;
            } else if (eg.isCurved()) {
                QuadCurve curve = new QuadCurve(eg.startX(), eg.startY(), eg.controlX(), eg.controlY(), eg.endX(), eg.endY());
                curve.setFill(Color.TRANSPARENT);
                curve.getStyleClass().add("graph-edge");
                if (isPath) {
                    curve.getStyleClass().add("graph-edge-path");
                }
                shape = curve;
            } else {
                Line line = new Line(eg.startX(), eg.startY(), eg.endX(), eg.endY());
                line.getStyleClass().add("graph-edge");
                if (isPath) {
                    line.getStyleClass().add("graph-edge-path");
                }
                shape = line;
            }
            edgesLayer.getChildren().add(shape);

            // Weight badge
            StackPane badge = new StackPane();
            badge.setLayoutX(eg.badgeCenterX() - 15);
            badge.setLayoutY(eg.badgeCenterY() - 11);
            badge.setMinWidth(30);
            badge.setPrefHeight(22);
            badge.getStyleClass().add("graph-weight-badge");

            Label lblWeight = new Label(String.valueOf(eg.weight()));
            lblWeight.getStyleClass().add("graph-weight-label");
            badge.getChildren().add(lblWeight);
            badgesLayer.getChildren().add(badge);

            // Directed arrow
            Polygon arrow = null;
            if (eg.arrowPoints() != null && eg.arrowPoints().length >= 6) {
                arrow = new Polygon(eg.arrowPoints());
                arrow.getStyleClass().add(isPath ? "graph-edge-arrow-path" : "graph-edge-arrow");
                arrowsLayer.getChildren().add(arrow);
            }

            EdgeView ev = new EdgeView(eg.edgeId(), shape, badge, lblWeight, arrow);
            edgeViewMap.put(eg.edgeId(), ev);
        }

        // 2. Build Node Views with fixed diameter 44
        double diameter = GraphGeometryHelper.NODE_RADIUS * 2.0; // 44.0
        for (String node : nodes) {
            GraphLayoutSnapshot.Point2D pt = currentLayout.getPosition(node);
            double px = pt != null ? pt.x() : 100.0;
            double py = pt != null ? pt.y() : 100.0;
            boolean isPathNode = pathNodes.contains(node);

            StackPane nodePane = new StackPane();
            nodePane.setLayoutX(px - GraphGeometryHelper.NODE_RADIUS);
            nodePane.setLayoutY(py - GraphGeometryHelper.NODE_RADIUS);
            nodePane.setMinSize(diameter, diameter);
            nodePane.setPrefSize(diameter, diameter);
            nodePane.setMaxSize(diameter, diameter);
            nodePane.setAlignment(Pos.CENTER);
            nodePane.getStyleClass().add("graph-node");
            if (isPathNode) {
                nodePane.getStyleClass().add("graph-node-path");
            }

            styleEndpoint(nodePane, node, result);

            String displayLabel = node.length() > 4 ? node.substring(0, 3) + "…" : node;
            Label lblNode = new Label(displayLabel);
            lblNode.getStyleClass().add("graph-node-label");
            lblNode.setMaxWidth(diameter - 4.0);
            lblNode.setAlignment(Pos.CENTER);
            lblNode.setTextOverrun(OverrunStyle.ELLIPSIS);
            nodePane.getChildren().add(lblNode);

            Tooltip.install(nodePane, new Tooltip("Đỉnh: " + node + "\nBấm đúp trái để chọn nguồn, bấm đúp phải để chọn đích"));
            attachNodeDragHandlers(nodePane, node);

            nodesLayer.getChildren().add(nodePane);
            nodeViewMap.put(node, new NodeView(node, nodePane, lblNode));
        }
    }

    private void attachNodeDragHandlers(StackPane nodePane, String nodeId) {
        nodePane.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2 && event.isStillSincePress()
                    && (event.getButton() == MouseButton.PRIMARY || event.getButton() == MouseButton.SECONDARY)
                    && onEndpointSelected != null) {
                onEndpointSelected.accept(nodeId, event.getButton());
                event.consume();
            }
        });
        nodePane.setOnContextMenuRequested(javafx.event.Event::consume);
        nodePane.setOnMouseEntered(e -> {
            if (!isDragging) {
                nodePane.setCursor(Cursor.HAND);
            }
        });

        nodePane.setOnMouseExited(e -> {
            if (!isDragging) {
                nodePane.setCursor(Cursor.DEFAULT);
            }
        });

        nodePane.setOnMousePressed(event -> {
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }
            if (currentLayout == null || !currentLayout.containsNode(nodeId)) {
                return;
            }
            javafx.geometry.Point2D localPt = contentGroup.sceneToLocal(event.getSceneX(), event.getSceneY());
            if (localPt == null || !Double.isFinite(localPt.getX()) || !Double.isFinite(localPt.getY())) {
                return;
            }
            GraphLayoutSnapshot.Point2D nodeCenter = currentLayout.getPosition(nodeId);
            if (nodeCenter == null) {
                return;
            }
            isDragging = true;
            draggingNodeId = nodeId;
            dragOffsetX = localPt.getX() - nodeCenter.x();
            dragOffsetY = localPt.getY() - nodeCenter.y();
            nodePane.setCursor(Cursor.CLOSED_HAND);
            this.setCursor(Cursor.CLOSED_HAND);
            event.consume();
        });

        nodePane.setOnMouseDragged(event -> {
            if (!isDragging || !nodeId.equals(draggingNodeId)) {
                return;
            }
            if (currentLayout == null) {
                return;
            }
            javafx.geometry.Point2D localPt = contentGroup.sceneToLocal(event.getSceneX(), event.getSceneY());
            if (localPt == null || !Double.isFinite(localPt.getX()) || !Double.isFinite(localPt.getY())) {
                return;
            }
            double targetX = localPt.getX() - dragOffsetX;
            double targetY = localPt.getY() - dragOffsetY;

            GraphNodeMovePolicy.MoveResult moveResult = GraphNodeMovePolicy.calculateMove(
                    currentLayout, draggingNodeId, targetX, targetY);
            GraphLayoutSnapshot.Point2D accepted = moveResult.acceptedPosition();
            if (accepted != null) {
                // Drag retains dataRevision via revision-preserving applyMove
                currentLayout = currentLayout.withMovedNode(draggingNodeId, accepted, currentLayout.getRevision());
                nodePane.setLayoutX(accepted.x() - GraphGeometryHelper.NODE_RADIUS);
                nodePane.setLayoutY(accepted.y() - GraphGeometryHelper.NODE_RADIUS);
                updateEdgeGeometries();
            }
            event.consume();
        });

        nodePane.setOnMouseReleased(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                endDrag();
                event.consume();
            }
        });
    }

    private void updateEdgeGeometries() {
        if (lastResult == null || currentLayout == null) {
            return;
        }
        List<GraphEdge> edges = lastResult.edges();
        if (edges == null || edges.isEmpty()) {
            return;
        }
        Map<String, double[]> positions = currentLayout.toLegacyPositions();
        List<GraphGeometryHelper.EdgeGeometry> geoms = GraphGeometryHelper.computeEdgesGeometry(
                edges, positions, lastResult.mode());
        for (GraphGeometryHelper.EdgeGeometry eg : geoms) {
            EdgeView ev = edgeViewMap.get(eg.edgeId());
            if (ev != null) {
                ev.update(eg);
            }
        }
    }

    /**
     * Ends the current drag gesture, restoring cursors and clearing session state.
     */
    public void endDrag() {
        if (!isDragging) {
            return;
        }
        isDragging = false;
        String finishedNode = draggingNodeId;
        draggingNodeId = null;
        this.setCursor(Cursor.DEFAULT);
        if (finishedNode != null) {
            NodeView nv = nodeViewMap.get(finishedNode);
            if (nv != null) {
                nv.pane.setCursor(Cursor.HAND);
            }
        }
    }

    public void cancelDrag() {
        endDrag();
    }

    /**
     * Captures high-fidelity rendered snapshot of the current canvas.
     */
    public WritableImage captureImage() {
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        return this.snapshot(params, null);
    }

    /**
     * Exposes the immutable client layout snapshot for MN-03 and testing.
     */
    public GraphLayoutSnapshot getLayoutSnapshot() {
        return currentLayout;
    }

    /**
     * Updates canvas to the specified immutable layout snapshot, repositioning views.
     * Validates logical dimensions, vertex compatibility, and geometric validity
     * (margins and pairwise minimum distance D=60) before accepting.
     * If invalid, rejects without replacing the current layout state.
     *
     * @param snapshot the proposed snapshot
     * @return true if valid and applied, false if rejected
     */
    public boolean setLayoutSnapshot(GraphLayoutSnapshot snapshot) {
        if (snapshot == null) {
            return false;
        }
        if (!Double.isFinite(snapshot.getLogicalWidth()) || snapshot.getLogicalWidth() <= 0.0 ||
                !Double.isFinite(snapshot.getLogicalHeight()) || snapshot.getLogicalHeight() <= 0.0) {
            return false;
        }
        if (lastResult != null && lastResult.nodes() != null && !lastResult.nodes().isEmpty()) {
            if (!nodesMatch(snapshot.getNodeNames(), lastResult.nodes())) {
                return false;
            }
        }
        if (!GraphLayoutFactory.isLayoutValid(snapshot, GraphNodeMovePolicy.MIN_DISTANCE, GraphNodeMovePolicy.DEFAULT_BOUNDARY_MARGIN)) {
            return false;
        }

        this.currentLayout = snapshot;
        if (lastResult != null && nodesMatch(snapshot.getNodeNames(), lastResult.nodes())) {
            for (Map.Entry<String, GraphLayoutSnapshot.Point2D> entry : snapshot.getPositions().entrySet()) {
                NodeView nv = nodeViewMap.get(entry.getKey());
                if (nv != null) {
                    nv.pane.setLayoutX(entry.getValue().x() - GraphGeometryHelper.NODE_RADIUS);
                    nv.pane.setLayoutY(entry.getValue().y() - GraphGeometryHelper.NODE_RADIUS);
                }
            }
            updateEdgeGeometries();
        }
        requestLayout();
        return true;
    }

    public boolean isDragging() {
        return isDragging;
    }

    public String getDraggingNodeId() {
        return draggingNodeId;
    }

    public StackPane getNodePane(String node) {
        NodeView nv = nodeViewMap.get(node);
        return nv != null ? nv.pane : null;
    }

    public GraphSolveResult getLastResult() {
        return lastResult;
    }

    public Scale getScaleTransform() {
        return scaleTransform;
    }

    public Group getContentGroup() {
        return contentGroup;
    }

    private static boolean nodesMatch(Set<String> layoutNodes, List<String> resultNodes) {
        if (layoutNodes == null || resultNodes == null) {
            return false;
        }
        return layoutNodes.equals(new LinkedHashSet<>(resultNodes));
    }

    private static boolean edgesMatch(List<GraphEdge> a, List<GraphEdge> b) {
        if (a == b) return true;
        if (a == null || b == null || a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            GraphEdge e1 = a.get(i);
            GraphEdge e2 = b.get(i);
            if (e1.id() != e2.id() || !Objects.equals(e1.u(), e2.u())
                    || !Objects.equals(e1.v(), e2.v()) || e1.weight() != e2.weight()) {
                return false;
            }
        }
        return true;
    }

    private record NodeView(String name, StackPane pane, Label label) {}

    private static class EdgeView {
        final int edgeId;
        final Shape shape;
        final StackPane badge;
        final Label weightLabel;
        final Polygon arrow;

        EdgeView(int edgeId, Shape shape, StackPane badge, Label weightLabel, Polygon arrow) {
            this.edgeId = edgeId;
            this.shape = shape;
            this.badge = badge;
            this.weightLabel = weightLabel;
            this.arrow = arrow;
        }

        void update(GraphGeometryHelper.EdgeGeometry eg) {
            if (shape instanceof Circle c) {
                c.setCenterX(eg.loopCenterX());
                c.setCenterY(eg.loopCenterY());
                c.setRadius(eg.loopRadius());
            } else if (shape instanceof QuadCurve qc) {
                qc.setStartX(eg.startX());
                qc.setStartY(eg.startY());
                qc.setControlX(eg.controlX());
                qc.setControlY(eg.controlY());
                qc.setEndX(eg.endX());
                qc.setEndY(eg.endY());
            } else if (shape instanceof Line l) {
                l.setStartX(eg.startX());
                l.setStartY(eg.startY());
                l.setEndX(eg.endX());
                l.setEndY(eg.endY());
            }

            badge.setLayoutX(eg.badgeCenterX() - 15);
            badge.setLayoutY(eg.badgeCenterY() - 11);

            if (arrow != null) {
                if (eg.arrowPoints() != null && eg.arrowPoints().length >= 6) {
                    var pts = arrow.getPoints();
                    if (pts.size() == eg.arrowPoints().length) {
                        for (int i = 0; i < eg.arrowPoints().length; i++) {
                            pts.set(i, eg.arrowPoints()[i]);
                        }
                    } else {
                        Double[] arr = new Double[eg.arrowPoints().length];
                        for (int i = 0; i < eg.arrowPoints().length; i++) {
                            arr[i] = eg.arrowPoints()[i];
                        }
                        pts.setAll(arr);
                    }
                    arrow.setVisible(true);
                } else {
                    arrow.setVisible(false);
                }
            }
        }
    }
}
