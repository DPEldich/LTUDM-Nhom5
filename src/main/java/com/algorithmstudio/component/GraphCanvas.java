package com.algorithmstudio.component;

import com.algorithmstudio.model.GraphResponse;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

import javafx.scene.transform.Scale;

import java.util.*;

/**
 * Visual Graph rendering component.
 * Reproduces the exact node positions, edge weights, and path highlighting from UI.html.
 */
public class GraphCanvas extends Pane {

    private static final Map<String, double[]> NODE_POSITIONS = new HashMap<>();

    static {
        NODE_POSITIONS.put("A", new double[]{90, 120});
        NODE_POSITIONS.put("B", new double[]{290, 95});
        NODE_POSITIONS.put("C", new double[]{290, 255});
        NODE_POSITIONS.put("D", new double[]{510, 85});
        NODE_POSITIONS.put("E", new double[]{510, 275});
        NODE_POSITIONS.put("F", new double[]{735, 300});
        NODE_POSITIONS.put("G", new double[]{720, 100});
        NODE_POSITIONS.put("H", new double[]{915, 360});
        NODE_POSITIONS.put("I", new double[]{940, 135});
        NODE_POSITIONS.put("J", new double[]{1090, 270});
        NODE_POSITIONS.put("K", new double[]{930, 70});
        NODE_POSITIONS.put("L", new double[]{1085, 500});
    }

    private final Group contentGroup = new Group();
    private final Scale scaleTransform = new Scale(1.0, 1.0, 0, 0);

    public GraphCanvas() {
        contentGroup.getTransforms().setAll(scaleTransform);
        this.getChildren().add(contentGroup);
        this.setMinSize(300, 200);
        this.setPrefSize(1180, 580);
        this.getStyleClass().add("graph-canvas-pane");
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
            // Allow responsive scaling from compact laptop up to high-DPI desktop
            scale = Math.max(0.40, Math.min(scale, 1.30));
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

    public void renderGraph(GraphResponse data) {
        contentGroup.getChildren().clear();

        if (data == null || data.getNodes() == null || data.getEdges() == null) {
            return;
        }

        Set<String> pathEdges = new HashSet<>();
        List<String> path = data.getPath() != null ? data.getPath() : Collections.emptyList();
        for (int i = 0; i < path.size() - 1; i++) {
            String u = path.get(i);
            String v = path.get(i + 1);
            pathEdges.add(u + "->" + v);
            pathEdges.add(v + "->" + u);
        }

        Set<String> pathNodes = new HashSet<>(path);

        // 1. Draw Edges
        for (Object[] edge : data.getEdges()) {
            if (edge.length < 3) continue;
            String u = String.valueOf(edge[0]);
            String v = String.valueOf(edge[1]);
            String w = String.valueOf(edge[2]);

            double[] posU = NODE_POSITIONS.getOrDefault(u, new double[]{100, 100});
            double[] posV = NODE_POSITIONS.getOrDefault(v, new double[]{200, 200});

            boolean isPath = pathEdges.contains(u + "->" + v);

            Line line = new Line(posU[0], posU[1], posV[0], posV[1]);
            line.getStyleClass().add("graph-edge");
            if (isPath) {
                line.getStyleClass().add("graph-edge-path");
            }
            contentGroup.getChildren().add(line);

            // Weight label pill at edge midpoint
            double mx = (posU[0] + posV[0]) / 2.0;
            double my = (posU[1] + posV[1]) / 2.0;

            StackPane badge = new StackPane();
            badge.setLayoutX(mx - 12);
            badge.setLayoutY(my - 10);
            badge.setPrefSize(24, 20);
            badge.getStyleClass().add("graph-weight-badge");

            Label lblWeight = new Label(w);
            lblWeight.getStyleClass().add("graph-weight-label");
            badge.getChildren().add(lblWeight);

            contentGroup.getChildren().add(badge);
        }

        // 2. Draw Nodes
        for (String node : data.getNodes()) {
            double[] pos = NODE_POSITIONS.getOrDefault(node, new double[]{100, 100});
            boolean isPathNode = pathNodes.contains(node);

            StackPane nodePane = new StackPane();
            nodePane.setLayoutX(pos[0] - 22);
            nodePane.setLayoutY(pos[1] - 22);
            nodePane.setPrefSize(44, 44);
            nodePane.setAlignment(Pos.CENTER);
            nodePane.getStyleClass().add("graph-node");
            if (isPathNode) {
                nodePane.getStyleClass().add("graph-node-path");
            }

            Label lblNode = new Label(node);
            lblNode.getStyleClass().add("graph-node-label");
            nodePane.getChildren().add(lblNode);

            contentGroup.getChildren().add(nodePane);
        }
    }

    public WritableImage captureImage() {
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        return this.snapshot(params, null);
    }
}
