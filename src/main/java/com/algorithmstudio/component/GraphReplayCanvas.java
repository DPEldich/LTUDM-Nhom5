package com.algorithmstudio.component;

import com.algorithmstudio.service.graph.GraphEdge;
import com.algorithmstudio.service.graph.GraphTraceFrame;
import com.algorithmstudio.service.graph.GraphVertexState;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.*;

import java.util.*;

/**
 * Step-by-step visual canvas for the Graph Simulation Modal (SIM-GRAPH-03).
 *
 * <p>Key architecture specifications:
 * <ul>
 *   <li>Maintains persistent cached node and edge-ID scene graph objects across frames.</li>
 *   <li>Only updates CSS styles and text labels on frame transitions — never rebuilds scene graph on tick.</li>
 *   <li>Uses GraphGeometryHelper for deterministic layouts (exact canonical A-L demo, generic circle/ellipse for arbitrary IDs).</li>
 *   <li>Responsive node positioning with constant readable glyph and font sizes (no scaling down to 5px).</li>
 *   <li>Directed arrows, separated parallel curves, self-loops, and exact edge-ID highlighting.</li>
 * </ul>
 */
public class GraphReplayCanvas extends Pane {

    private final Group edgesGroup = new Group();
    private final Group nodesGroup = new Group();

    private List<String> currentNodes = new ArrayList<>();
    private List<GraphEdge> currentEdges = new ArrayList<>();
    private String currentMode = "Undirected";

    private final Map<String, StackPane> nodePanes = new HashMap<>();
    private final Map<Integer, EdgeVisualRecord> edgeVisuals = new HashMap<>();

    public record EdgeVisualRecord(
            Shape shape,
            Polygon arrow,
            StackPane badge,
            Label lblWeight,
            GraphEdge edge
    ) {}

    public GraphReplayCanvas() {
        this.getChildren().addAll(edgesGroup, nodesGroup);
        this.setMinSize(280, 200);
        this.setPrefSize(640, 420);
        this.getStyleClass().add("graph-replay-canvas-pane");
    }

    /**
     * Initializes the graph topology once for a simulation session.
     */
    public void initGraph(List<String> nodes, List<GraphEdge> edges, String mode) {
        clear();
        if (nodes == null || nodes.isEmpty()) {
            return;
        }

        this.currentNodes = new ArrayList<>(nodes);
        this.currentEdges = edges != null ? new ArrayList<>(edges) : Collections.emptyList();
        this.currentMode = mode != null ? mode : "Undirected";

        double w = getWidth() > 0 ? getWidth() : getPrefWidth();
        double h = getHeight() > 0 ? getHeight() : getPrefHeight();

        Map<String, double[]> positions = GraphGeometryHelper.computeNodePositions(currentNodes, w, h);
        List<GraphGeometryHelper.EdgeGeometry> edgeGeoms = GraphGeometryHelper.computeEdgesGeometry(currentEdges, positions, currentMode);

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

            // Weight badge
            StackPane badge = new StackPane();
            badge.setLayoutX(eg.badgeCenterX() - 14);
            badge.setLayoutY(eg.badgeCenterY() - 10);
            badge.setMinWidth(28);
            badge.setPrefHeight(20);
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
            for (GraphEdge ge : currentEdges) {
                if (ge.id() == eg.edgeId()) {
                    edgeObj = ge;
                    break;
                }
            }
            edgeVisuals.put(eg.edgeId(), new EdgeVisualRecord(edgeShape, arrow, badge, lblWeight, edgeObj));
        }

        // 2. Create Nodes
        for (String node : currentNodes) {
            double[] pos = positions.getOrDefault(node, new double[]{100, 100});

            StackPane nodePane = new StackPane();
            nodePane.setLayoutX(pos[0] - GraphGeometryHelper.NODE_RADIUS);
            nodePane.setLayoutY(pos[1] - GraphGeometryHelper.NODE_RADIUS);
            nodePane.setPrefSize(GraphGeometryHelper.NODE_RADIUS * 2, GraphGeometryHelper.NODE_RADIUS * 2);
            nodePane.setAlignment(Pos.CENTER);
            nodePane.getStyleClass().setAll("graph-sim-node", "graph-sim-node-unvisited");

            String displayLabel = node.length() > 4 ? node.substring(0, 3) + "…" : node;
            Label lblNode = new Label(displayLabel);
            lblNode.getStyleClass().add("graph-sim-node-label");
            nodePane.getChildren().add(lblNode);

            Tooltip.install(nodePane, new Tooltip("Đỉnh: " + node));
            nodesGroup.getChildren().add(nodePane);
            nodePanes.put(node, nodePane);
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
        if (w <= 0 || h <= 0 || currentNodes.isEmpty()) {
            return;
        }

        // Relayout cached elements to fit new dimensions
        Map<String, double[]> positions = GraphGeometryHelper.computeNodePositions(currentNodes, w, h);
        List<GraphGeometryHelper.EdgeGeometry> edgeGeoms = GraphGeometryHelper.computeEdgesGeometry(currentEdges, positions, currentMode);

        for (GraphGeometryHelper.EdgeGeometry eg : edgeGeoms) {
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

            ev.badge().setLayoutX(eg.badgeCenterX() - 14);
            ev.badge().setLayoutY(eg.badgeCenterY() - 10);

            if (ev.arrow() != null && eg.arrowPoints() != null && eg.arrowPoints().length >= 6) {
                ev.arrow().getPoints().setAll(
                        eg.arrowPoints()[0], eg.arrowPoints()[1],
                        eg.arrowPoints()[2], eg.arrowPoints()[3],
                        eg.arrowPoints()[4], eg.arrowPoints()[5]
                );
            }
        }

        for (String node : currentNodes) {
            StackPane nodePane = nodePanes.get(node);
            if (nodePane == null) continue;
            double[] pos = positions.getOrDefault(node, new double[]{100, 100});
            nodePane.setLayoutX(pos[0] - GraphGeometryHelper.NODE_RADIUS);
            nodePane.setLayoutY(pos[1] - GraphGeometryHelper.NODE_RADIUS);
        }
    }

    public void clear() {
        edgesGroup.getChildren().clear();
        nodesGroup.getChildren().clear();
        nodePanes.clear();
        edgeVisuals.clear();
        currentNodes.clear();
        currentEdges.clear();
    }

    public Map<String, StackPane> getNodePanes() {
        return nodePanes;
    }

    public Map<Integer, EdgeVisualRecord> getEdgeVisuals() {
        return edgeVisuals;
    }
}
