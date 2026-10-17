package com.algorithmstudio.component;

import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.service.graph.GraphEdge;
import com.algorithmstudio.service.graph.GraphSolveResult;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.QuadCurve;
import javafx.scene.transform.Scale;

import java.util.*;

/**
 * Visual Graph rendering component for the main workspace view.
 * Supports metadata-aware rendering for Directed/Undirected modes, exact edge IDs,
 * self-loops, parallel edges, and deterministic node positions via GraphGeometryHelper.
 */
public class GraphCanvas extends Pane {

    private final Group contentGroup = new Group();
    private final Scale scaleTransform = new Scale(1.0, 1.0, 0, 0);

    public GraphCanvas() {
        contentGroup.getTransforms().setAll(scaleTransform);
        this.getChildren().add(contentGroup);
        this.setMinSize(0, 0);
        this.setPrefSize(1180, 580);
        this.getStyleClass().add("graph-canvas-pane");

        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(this.widthProperty());
        clip.heightProperty().bind(this.heightProperty());
        this.setClip(clip);
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        double w = getWidth();
        double h = getHeight();
        if (w > 0 && h > 0) {
            // Reference layout width ~1180, height ~580
            double scaleX = w / 1180.0;
            double scaleY = h / 580.0;
            double scale = Math.min(scaleX, scaleY);
            // Allow responsive scaling from compact laptop up to high-DPI desktop without forcing overflow
            scale = Math.max(0.15, Math.min(scale, 1.30));
            scaleTransform.setX(scale);
            scaleTransform.setY(scale);

            double renderedW = 1180.0 * scale;
            double renderedH = 580.0 * scale;
            double dx = Math.max(0, (w - renderedW) / 2.0);
            double dy = Math.max(0, (h - renderedH) / 2.0);
            contentGroup.setLayoutX(dx);
            contentGroup.setLayoutY(dy);
        }
    }

    /**
     * Primary metadata-aware rendering using the immutable GraphSolveResult model.
     */
    public void renderGraph(GraphSolveResult result) {
        contentGroup.getChildren().clear();

        if (result == null || result.nodes() == null || result.edges() == null) {
            return;
        }

        List<String> nodes = result.nodes();
        List<GraphEdge> edges = result.edges();
        String mode = result.mode();
        Set<Integer> pathEdgeIds = new HashSet<>(result.pathEdgeIds());
        Set<String> pathNodes = new HashSet<>(result.path());

        Map<String, double[]> positions = GraphGeometryHelper.computeNodePositions(nodes, 1180.0, 580.0);
        List<GraphGeometryHelper.EdgeGeometry> edgeGeoms = GraphGeometryHelper.computeEdgesGeometry(edges, positions, mode);

        // 1. Draw Edges
        for (GraphGeometryHelper.EdgeGeometry eg : edgeGeoms) {
            boolean isPath = pathEdgeIds.contains(eg.edgeId());

            if (eg.isSelfLoop()) {
                Circle loop = new Circle(eg.loopCenterX(), eg.loopCenterY(), eg.loopRadius());
                loop.setFill(Color.TRANSPARENT);
                loop.getStyleClass().add("graph-edge");
                if (isPath) {
                    loop.getStyleClass().add("graph-edge-path");
                }
                contentGroup.getChildren().add(loop);
            } else if (eg.isCurved()) {
                QuadCurve curve = new QuadCurve(eg.startX(), eg.startY(), eg.controlX(), eg.controlY(), eg.endX(), eg.endY());
                curve.setFill(Color.TRANSPARENT);
                curve.getStyleClass().add("graph-edge");
                if (isPath) {
                    curve.getStyleClass().add("graph-edge-path");
                }
                contentGroup.getChildren().add(curve);
            } else {
                Line line = new Line(eg.startX(), eg.startY(), eg.endX(), eg.endY());
                line.getStyleClass().add("graph-edge");
                if (isPath) {
                    line.getStyleClass().add("graph-edge-path");
                }
                contentGroup.getChildren().add(line);
            }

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
            contentGroup.getChildren().add(badge);

            // Directed arrow
            if (eg.arrowPoints() != null && eg.arrowPoints().length >= 6) {
                Polygon arrow = new Polygon(eg.arrowPoints());
                arrow.getStyleClass().add(isPath ? "graph-edge-arrow-path" : "graph-edge-arrow");
                contentGroup.getChildren().add(arrow);
            }
        }

        // 2. Draw Nodes
        for (String node : nodes) {
            double[] pos = positions.getOrDefault(node, new double[]{100, 100});
            boolean isPathNode = pathNodes.contains(node);

            StackPane nodePane = new StackPane();
            nodePane.setLayoutX(pos[0] - GraphGeometryHelper.NODE_RADIUS);
            nodePane.setLayoutY(pos[1] - GraphGeometryHelper.NODE_RADIUS);
            nodePane.setPrefSize(GraphGeometryHelper.NODE_RADIUS * 2, GraphGeometryHelper.NODE_RADIUS * 2);
            nodePane.setAlignment(Pos.CENTER);
            nodePane.getStyleClass().add("graph-node");
            if (isPathNode) {
                nodePane.getStyleClass().add("graph-node-path");
            }

            String displayLabel = node.length() > 4 ? node.substring(0, 3) + "…" : node;
            Label lblNode = new Label(displayLabel);
            lblNode.getStyleClass().add("graph-node-label");
            nodePane.getChildren().add(lblNode);

            Tooltip.install(nodePane, new Tooltip("Đỉnh: " + node));
            contentGroup.getChildren().add(nodePane);
        }
    }

    /**
     * Backward-compatible render method for GraphResponse.
     * Delegates to GraphSolveResult if available; otherwise parses metadata.
     */
    public void renderGraph(GraphResponse data) {
        if (data == null) {
            contentGroup.getChildren().clear();
            return;
        }

        if (data.getSolveResult() != null) {
            renderGraph(data.getSolveResult());
            return;
        }

        contentGroup.getChildren().clear();
        if (data.getNodes() == null || data.getEdges() == null) {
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
                data.getTotalCost() >= 0 && !path.isEmpty() ? com.algorithmstudio.service.graph.GraphSolveStatus.FOUND : com.algorithmstudio.service.graph.GraphSolveStatus.NO_PATH,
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
        renderGraph(res);
    }

    public WritableImage captureImage() {
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        return this.snapshot(params, null);
    }
}
