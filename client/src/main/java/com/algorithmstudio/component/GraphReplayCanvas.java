package com.algorithmstudio.component;

import com.algorithmstudio.service.graph.GraphEdge;
import com.algorithmstudio.service.graph.GraphTraceFrame;
import com.algorithmstudio.service.graph.GraphVertexState;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.*;
import javafx.scene.transform.Scale;

import java.util.*;

/**
 * Step-by-step visual canvas for the Graph Simulation Modal (MN-03).
 *
 * <p>Key architecture specifications:
 * <ul>
 *   <li>Renders exact same logical positions, proportions, edge geometries, and weight-label anchors as GraphCanvas.</li>
 *   <li>Adopts a scaled Group with uniform fit and centering transform policy identical to GraphCanvas.</li>
 *   <li>All content is guaranteed to stay within the viewport bounds; bounds clip prevents overflow.</li>
 *   <li>Fixed node bounds (44x44 diameter) centered on logical coordinates.</li>
 *   <li>Read-only inspection view: no dragging or position editing allowed in replay.</li>
 *   <li>Maintains persistent cached node and edge-ID scene graph objects across frames and resizes.</li>
 *   <li>Deterministic compatible fallback layout when supplied snapshot is null.</li>
 * </ul>
 */
public class GraphReplayCanvas extends Pane {

    private final Group contentGroup = new Group();
    private final Scale scaleTransform = new Scale(1.0, 1.0, 0, 0);

    private final Group edgesGroup = new Group();
    private final Group nodesGroup = new Group();

    private List<String> currentNodes = new ArrayList<>();
    private List<GraphEdge> currentEdges = new ArrayList<>();
    private String currentMode = "Undirected";
    private GraphLayoutSnapshot currentLayout = null;

    private final Map<String, StackPane> nodePanes = new LinkedHashMap<>();
    private final Map<Integer, EdgeVisualRecord> edgeVisuals = new LinkedHashMap<>();

    public record EdgeVisualRecord(
            Shape shape,
            Polygon arrow,
            StackPane badge,
            Label lblWeight,
            GraphEdge edge
    ) {}

    public GraphReplayCanvas() {
        contentGroup.getTransforms().setAll(scaleTransform);
        contentGroup.getChildren().setAll(edgesGroup, nodesGroup);
        this.getChildren().setAll(contentGroup);
        this.setMinSize(280, 200);
        this.setPrefSize(640, 420);
        this.getStyleClass().add("graph-replay-canvas-pane");

        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(this.widthProperty());
        clip.heightProperty().bind(this.heightProperty());
        this.setClip(clip);
    }

    /**
     * Backward-compatible initialization delegating to the layout-aware overload with deterministic fallback.
     */
    public void initGraph(List<String> nodes, List<GraphEdge> edges, String mode) {
        initGraph(nodes, edges, mode, null);
    }

    /**
     * Initializes the graph topology once for a simulation session using the supplied layout snapshot.
     * Retains exact logical coordinates, fixed diameter 44, and identical edge geometry and weight-label anchors.
     */
    public void initGraph(List<String> nodes, List<GraphEdge> edges, String mode, GraphLayoutSnapshot layout) {
        if (layout != null) {
            if (!Double.isFinite(layout.getLogicalWidth()) || layout.getLogicalWidth() <= 0.0 ||
                    !Double.isFinite(layout.getLogicalHeight()) || layout.getLogicalHeight() <= 0.0) {
                throw new IllegalArgumentException("Invalid layout logical dimensions: "
                        + layout.getLogicalWidth() + "x" + layout.getLogicalHeight());
            }
            Set<String> expectedNodes = nodes != null ? new LinkedHashSet<>(nodes) : Collections.emptySet();
            if (!layout.getNodeNames().equals(expectedNodes)) {
                throw new IllegalArgumentException("Incompatible layout node set: expected "
                        + expectedNodes + ", got " + layout.getNodeNames());
            }
            if (!GraphLayoutFactory.isLayoutValid(layout, GraphNodeMovePolicy.MIN_DISTANCE, GraphNodeMovePolicy.DEFAULT_BOUNDARY_MARGIN)) {
                throw new IllegalArgumentException("Supplied layout violates boundary or minimum distance constraints");
            }
        }

        clear();
        if (nodes == null || nodes.isEmpty()) {
            return;
        }

        this.currentNodes = new ArrayList<>(nodes);
        this.currentEdges = edges != null ? new ArrayList<>(edges) : Collections.emptyList();
        this.currentMode = mode != null ? mode : "Undirected";

        if (layout != null) {
            this.currentLayout = layout;
        } else {
            this.currentLayout = GraphLayoutFactory.createInitialLayout(this.currentNodes, 1L);
        }

        Map<String, double[]> positions = this.currentLayout.toLegacyPositions();
        List<GraphGeometryHelper.EdgeGeometry> edgeGeoms = GraphGeometryHelper.computeEdgesGeometry(this.currentEdges, positions, this.currentMode);

        // 1. Create Edges
        for (GraphGeometryHelper.EdgeGeometry eg : edgeGeoms) {
            Shape edgeShape;
            if (eg.isSelfLoop()) {
                Circle loop = new Circle(eg.loopCenterX(), eg.loopCenterY(), eg.loopRadius());
                loop.setFill(Color.TRANSPARENT);
                loop.getStyleClass().setAll("graph-sim-edge", "graph-sim-edge-default");
                edgeShape = loop;
            } else if (eg.isCurved()) {
                QuadCurve curve = new QuadCurve(eg.startX(), eg.startY(), eg.controlX(), eg.controlY(), eg.endX(), eg.endY());
                curve.setFill(Color.TRANSPARENT);
                curve.getStyleClass().setAll("graph-sim-edge", "graph-sim-edge-default");
                edgeShape = curve;
            } else {
                Line line = new Line(eg.startX(), eg.startY(), eg.endX(), eg.endY());
                line.getStyleClass().setAll("graph-sim-edge", "graph-sim-edge-default");
                edgeShape = line;
            }
            edgesGroup.getChildren().add(edgeShape);

            // Weight badge - anchors and dimensions match GraphCanvas (-15, -11, 30x22)
            StackPane badge = new StackPane();
            badge.setLayoutX(eg.badgeCenterX() - 15);
            badge.setLayoutY(eg.badgeCenterY() - 11);
            badge.setMinWidth(30);
            badge.setPrefHeight(22);
            badge.getStyleClass().add("graph-sim-weight-badge");

            Label lblWeight = new Label(String.valueOf(eg.weight()));
            lblWeight.getStyleClass().add("graph-sim-weight-label");
            badge.getChildren().add(lblWeight);
            edgesGroup.getChildren().add(badge);

            Polygon arrow = null;
            if (eg.arrowPoints() != null && eg.arrowPoints().length >= 6) {
                arrow = new Polygon(eg.arrowPoints());
                arrow.getStyleClass().setAll("graph-sim-arrow", "graph-sim-arrow-default");
                edgesGroup.getChildren().add(arrow);
            }

            GraphEdge edgeObj = null;
            for (GraphEdge ge : this.currentEdges) {
                if (ge.id() == eg.edgeId()) {
                    edgeObj = ge;
                    break;
                }
            }
            edgeVisuals.put(eg.edgeId(), new EdgeVisualRecord(edgeShape, arrow, badge, lblWeight, edgeObj));
        }

        // 2. Create Nodes with fixed diameter 44 matching GraphCanvas
        double diameter = GraphGeometryHelper.NODE_RADIUS * 2.0; // 44.0
        for (String node : this.currentNodes) {
            GraphLayoutSnapshot.Point2D pt = this.currentLayout.getPosition(node);
            if (pt == null) {
                throw new IllegalStateException("Missing coordinates for node: " + node);
            }
            double px = pt.x();
            double py = pt.y();

            StackPane nodePane = new StackPane();
            nodePane.setLayoutX(px - GraphGeometryHelper.NODE_RADIUS);
            nodePane.setLayoutY(py - GraphGeometryHelper.NODE_RADIUS);
            nodePane.setMinSize(diameter, diameter);
            nodePane.setPrefSize(diameter, diameter);
            nodePane.setMaxSize(diameter, diameter);
            nodePane.setAlignment(Pos.CENTER);
            nodePane.getStyleClass().setAll("graph-sim-node", "graph-sim-node-unvisited");

            String displayLabel = node.length() > 4 ? node.substring(0, 3) + "…" : node;
            Label lblNode = new Label(displayLabel);
            lblNode.getStyleClass().add("graph-sim-node-label");
            lblNode.setMaxWidth(diameter - 4.0);
            lblNode.setAlignment(Pos.CENTER);
            lblNode.setTextOverrun(OverrunStyle.ELLIPSIS);
            nodePane.getChildren().add(lblNode);

            Tooltip.install(nodePane, new Tooltip("Đỉnh: " + node));
            nodesGroup.getChildren().add(nodePane);
            nodePanes.put(node, nodePane);
        }

        requestLayout();
    }

    /**
     * Updates canvas to the specified immutable layout snapshot, repositioning views.
     * Validates logical dimensions, vertex compatibility, and geometric validity before accepting.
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
        if (!currentNodes.isEmpty() && !snapshot.getNodeNames().equals(new LinkedHashSet<>(currentNodes))) {
            return false;
        }
        if (!GraphLayoutFactory.isLayoutValid(snapshot, GraphNodeMovePolicy.MIN_DISTANCE, GraphNodeMovePolicy.DEFAULT_BOUNDARY_MARGIN)) {
            return false;
        }

        this.currentLayout = snapshot;
        for (Map.Entry<String, GraphLayoutSnapshot.Point2D> entry : snapshot.getPositions().entrySet()) {
            StackPane pane = nodePanes.get(entry.getKey());
            if (pane != null) {
                pane.setLayoutX(entry.getValue().x() - GraphGeometryHelper.NODE_RADIUS);
                pane.setLayoutY(entry.getValue().y() - GraphGeometryHelper.NODE_RADIUS);
            }
        }
        updateEdgeGeometries();
        requestLayout();
        return true;
    }

    private void updateEdgeGeometries() {
        if (currentLayout == null || currentEdges.isEmpty()) return;
        Map<String, double[]> positions = currentLayout.toLegacyPositions();
        List<GraphGeometryHelper.EdgeGeometry> geoms = GraphGeometryHelper.computeEdgesGeometry(currentEdges, positions, currentMode);
        for (GraphGeometryHelper.EdgeGeometry eg : geoms) {
            EdgeVisualRecord ev = edgeVisuals.get(eg.edgeId());
            if (ev == null) continue;
            if (eg.isSelfLoop() && ev.shape() instanceof Circle loop) {
                loop.setCenterX(eg.loopCenterX());
                loop.setCenterY(eg.loopCenterY());
                loop.setRadius(eg.loopRadius());
            } else if (eg.isCurved() && ev.shape() instanceof QuadCurve curve) {
                curve.setStartX(eg.startX());
                curve.setStartY(eg.startY());
                curve.setControlX(eg.controlX());
                curve.setControlY(eg.controlY());
                curve.setEndX(eg.endX());
                curve.setEndY(eg.endY());
            } else if (ev.shape() instanceof Line line) {
                line.setStartX(eg.startX());
                line.setStartY(eg.startY());
                line.setEndX(eg.endX());
                line.setEndY(eg.endY());
            }
            ev.badge().setLayoutX(eg.badgeCenterX() - 15);
            ev.badge().setLayoutY(eg.badgeCenterY() - 11);
            if (ev.arrow() != null && eg.arrowPoints() != null && eg.arrowPoints().length >= 6) {
                ev.arrow().getPoints().setAll(
                        eg.arrowPoints()[0], eg.arrowPoints()[1],
                        eg.arrowPoints()[2], eg.arrowPoints()[3],
                        eg.arrowPoints()[4], eg.arrowPoints()[5]
                );
            }
        }
    }

    /**
     * Renders a trace frame by modifying the styling of cached nodes and edges.
     * Guaranteed zero recreation of scene graph objects.
     */
    public void renderFrame(GraphTraceFrame frame) {
        if (frame == null) {
            return;
        }

        Set<String> pathNodes = new HashSet<>(frame.reconstructedPath());
        Set<Integer> pathEdgeIds = new HashSet<>(frame.reconstructedEdgeIds());
        String currentVertex = frame.currentVertex();
        GraphEdge currentEdge = frame.currentEdge();

        // 1. Update Node Styles
        for (String node : currentNodes) {
            StackPane nodePane = nodePanes.get(node);
            if (nodePane == null) continue;

            nodePane.getStyleClass().setAll("graph-sim-node");

            if (pathNodes.contains(node)) {
                nodePane.getStyleClass().add("graph-sim-node-path");
            } else if (node.equals(currentVertex)) {
                nodePane.getStyleClass().add("graph-sim-node-current");
            } else {
                GraphVertexState vs = frame.getVertexState(node);
                if (vs != null) {
                    switch (vs.status()) {
                        case FRONTIER -> nodePane.getStyleClass().add("graph-sim-node-frontier");
                        case CURRENT -> nodePane.getStyleClass().add("graph-sim-node-current");
                        case SETTLED -> nodePane.getStyleClass().add("graph-sim-node-settled");
                        case UNREACHABLE_TO_GOAL -> nodePane.getStyleClass().add("graph-sim-node-unreachable");
                        default -> nodePane.getStyleClass().add("graph-sim-node-unvisited");
                    }
                } else {
                    nodePane.getStyleClass().add("graph-sim-node-unvisited");
                }
            }
        }

        // 2. Update Edge Styles
        for (Map.Entry<Integer, EdgeVisualRecord> entry : edgeVisuals.entrySet()) {
            int edgeId = entry.getKey();
            EdgeVisualRecord ev = entry.getValue();

            ev.shape().getStyleClass().setAll("graph-sim-edge");
            if (ev.arrow() != null) {
                ev.arrow().getStyleClass().setAll("graph-sim-arrow");
            }

            if (pathEdgeIds.contains(edgeId)) {
                ev.shape().getStyleClass().add("graph-sim-edge-path");
                if (ev.arrow() != null) ev.arrow().getStyleClass().add("graph-sim-arrow-path");
            } else if (currentEdge != null && currentEdge.id() == edgeId) {
                ev.shape().getStyleClass().add("graph-sim-edge-current");
                if (ev.arrow() != null) ev.arrow().getStyleClass().add("graph-sim-arrow-current");
            } else {
                ev.shape().getStyleClass().add("graph-sim-edge-default");
                if (ev.arrow() != null) ev.arrow().getStyleClass().add("graph-sim-arrow-default");
            }
        }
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

    public void clear() {
        edgesGroup.getChildren().clear();
        nodesGroup.getChildren().clear();
        nodePanes.clear();
        edgeVisuals.clear();
        currentNodes.clear();
        currentEdges.clear();
        currentLayout = null;
    }

    public void dispose() {
        clear();
    }

    public Map<String, StackPane> getNodePanes() {
        return nodePanes;
    }

    public Map<Integer, EdgeVisualRecord> getEdgeVisuals() {
        return edgeVisuals;
    }

    public GraphLayoutSnapshot getLayoutSnapshot() {
        return currentLayout;
    }

    public Scale getScaleTransform() {
        return scaleTransform;
    }

    public Group getContentGroup() {
        return contentGroup;
    }
}
