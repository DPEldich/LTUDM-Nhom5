package com.algorithmstudio.component;

import com.algorithmstudio.service.graph.GraphEdge;
import com.algorithmstudio.service.graph.GraphSolveResult;
import com.algorithmstudio.service.graph.GraphSolveStatus;
import com.algorithmstudio.service.graph.GraphTraceFrame;
import com.algorithmstudio.service.graph.GraphTraceFrameType;
import com.algorithmstudio.service.graph.GraphVertexState;
import com.algorithmstudio.service.graph.GraphVertexStatus;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.QuadCurve;
import javafx.scene.shape.Shape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused JUnit tests for GraphReplayCanvas layout synchronization (MN-03):
 * - Renders exact same logical positions, proportions, edge geometry, and weight-label anchors as GraphCanvas
 * - Uniform fit/centering transform policy on scaled Group without per-resize recomputation
 * - All content stays within viewport across various aspect ratios
 * - Fixed node diameter 44 bounds
 * - Read-only inspection: primary drag events cause zero movement
 * - Persistent cached node and edge identities across frame transitions and resizes
 * - Intentional deterministic compatible fallback when layout is null
 * - Layout snapshot updates and validation
 */
class GraphReplayCanvasSnapshotTest {

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    private static void runOnFx(Runnable action) throws Exception {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(5, TimeUnit.SECONDS);
    }

    private static List<String> createSampleNodes() {
        return List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L");
    }

    private static List<GraphEdge> createSampleEdges() {
        return List.of(
                new GraphEdge(1, "A", "B", 4),
                new GraphEdge(2, "A", "C", 2),
                new GraphEdge(3, "B", "D", 5),
                new GraphEdge(4, "B", "E", 7),
                new GraphEdge(5, "C", "E", 3),
                new GraphEdge(6, "C", "F", 6),
                new GraphEdge(7, "D", "G", 2),
                new GraphEdge(8, "E", "G", 4),
                new GraphEdge(9, "E", "F", 2),
                new GraphEdge(10, "F", "H", 3),
                new GraphEdge(11, "G", "I", 5),
                new GraphEdge(12, "H", "I", 1),
                new GraphEdge(13, "H", "J", 4),
                new GraphEdge(14, "I", "J", 2),
                new GraphEdge(15, "I", "K", 6),
                new GraphEdge(16, "J", "L", 2),
                new GraphEdge(17, "K", "L", 3),
                new GraphEdge(18, "G", "K", 4)
        );
    }

    @Test
    @DisplayName("MN-03: Replay canvas with snapshot renders exact same logical positions as GraphCanvas")
    void testReplayCanvasMatchesGraphCanvasLogicalPositions() throws Exception {
        runOnFx(() -> {
            List<String> nodes = createSampleNodes();
            List<GraphEdge> edges = createSampleEdges();

            // 1. Create layout snapshot where node B has been dragged to (350.0, 220.0)
            GraphLayoutSnapshot initial = GraphLayoutFactory.createInitialLayout(nodes, 1L);
            GraphLayoutSnapshot movedSnapshot = GraphNodeMovePolicy.applyMove(initial, "B", 350.0, 220.0, 1L);

            // 2. Setup GraphCanvas with moved snapshot
            GraphCanvas mainCanvas = new GraphCanvas();
            GraphSolveResult result = new GraphSolveResult(
                    GraphSolveStatus.FOUND, "Dijkstra", "Undirected", "A", "L",
                    nodes, edges, List.of("A", "B"), List.of(1), 4L, 0L, "Test"
            );
            mainCanvas.renderGraph(result, 1L);
            boolean applied = mainCanvas.setLayoutSnapshot(movedSnapshot);
            assertTrue(applied, "Main canvas accepted moved layout snapshot");

            // 3. Setup GraphReplayCanvas with same moved snapshot
            GraphReplayCanvas replayCanvas = new GraphReplayCanvas();
            replayCanvas.initGraph(nodes, edges, "Undirected", movedSnapshot);

            // 4. Assert all logical node positions match exactly (bounds = 44x44, centered on point)
            for (String node : nodes) {
                StackPane mainNode = mainCanvas.getNodePane(node);
                StackPane replayNode = replayCanvas.getNodePanes().get(node);

                assertNotNull(mainNode, "Main node present: " + node);
                assertNotNull(replayNode, "Replay node present: " + node);

                assertEquals(mainNode.getLayoutX(), replayNode.getLayoutX(), 1e-6,
                        "Node " + node + " layoutX must be identical in logical space");
                assertEquals(mainNode.getLayoutY(), replayNode.getLayoutY(), 1e-6,
                        "Node " + node + " layoutY must be identical in logical space");
                assertEquals(44.0, replayNode.getPrefWidth(), 1e-6, "Replay node width 44");
                assertEquals(44.0, replayNode.getPrefHeight(), 1e-6, "Replay node height 44");
            }

            // Assert moved node B coordinates match movedSnapshot
            GraphLayoutSnapshot.Point2D ptB = movedSnapshot.getPosition("B");
            assertEquals(ptB.x() - GraphGeometryHelper.NODE_RADIUS, replayCanvas.getNodePanes().get("B").getLayoutX(), 1e-6);
            assertEquals(ptB.y() - GraphGeometryHelper.NODE_RADIUS, replayCanvas.getNodePanes().get("B").getLayoutY(), 1e-6);
        });
    }

    @Test
    @DisplayName("MN-03: Edge geometry, weight-label anchors, and arrow geometry match GraphCanvas exactly")
    void testEdgeGeometryAndWeightAnchorsMatchMainGraph() throws Exception {
        runOnFx(() -> {
            List<String> nodes = createSampleNodes();
            List<GraphEdge> edges = createSampleEdges();

            // Create moved snapshot with node E dragged
            GraphLayoutSnapshot initial = GraphLayoutFactory.createInitialLayout(nodes, 1L);
            GraphLayoutSnapshot movedSnapshot = GraphNodeMovePolicy.applyMove(initial, "E", 400.0, 280.0, 1L);

            GraphReplayCanvas replayCanvas = new GraphReplayCanvas();
            replayCanvas.initGraph(nodes, edges, "Directed", movedSnapshot);

            // Compute expected geometries using GraphGeometryHelper
            Map<String, double[]> legacyPositions = movedSnapshot.toLegacyPositions();
            List<GraphGeometryHelper.EdgeGeometry> expectedGeoms =
                    GraphGeometryHelper.computeEdgesGeometry(edges, legacyPositions, "Directed");

            assertEquals(expectedGeoms.size(), replayCanvas.getEdgeVisuals().size());

            for (GraphGeometryHelper.EdgeGeometry eg : expectedGeoms) {
                GraphReplayCanvas.EdgeVisualRecord record = replayCanvas.getEdgeVisuals().get(eg.edgeId());
                assertNotNull(record, "Edge record present for edge " + eg.edgeId());

                // Shape geometry
                if (eg.isCurved()) {
                    assertTrue(record.shape() instanceof QuadCurve);
                    QuadCurve curve = (QuadCurve) record.shape();
                    assertEquals(eg.startX(), curve.getStartX(), 1e-6);
                    assertEquals(eg.startY(), curve.getStartY(), 1e-6);
                    assertEquals(eg.controlX(), curve.getControlX(), 1e-6);
                    assertEquals(eg.controlY(), curve.getControlY(), 1e-6);
                    assertEquals(eg.endX(), curve.getEndX(), 1e-6);
                    assertEquals(eg.endY(), curve.getEndY(), 1e-6);
                } else if (eg.isSelfLoop()) {
                    assertTrue(record.shape() instanceof Circle);
                    Circle loop = (Circle) record.shape();
                    assertEquals(eg.loopCenterX(), loop.getCenterX(), 1e-6);
                    assertEquals(eg.loopCenterY(), loop.getCenterY(), 1e-6);
                    assertEquals(eg.loopRadius(), loop.getRadius(), 1e-6);
                } else {
                    assertTrue(record.shape() instanceof Line);
                    Line line = (Line) record.shape();
                    assertEquals(eg.startX(), line.getStartX(), 1e-6);
                    assertEquals(eg.startY(), line.getStartY(), 1e-6);
                    assertEquals(eg.endX(), line.getEndX(), 1e-6);
                    assertEquals(eg.endY(), line.getEndY(), 1e-6);
                }

                // Weight badge anchors (-15, -11, 30x22)
                assertEquals(eg.badgeCenterX() - 15, record.badge().getLayoutX(), 1e-6);
                assertEquals(eg.badgeCenterY() - 11, record.badge().getLayoutY(), 1e-6);
                assertEquals(30.0, record.badge().getMinWidth(), 1e-6);
                assertEquals(22.0, record.badge().getPrefHeight(), 1e-6);

                // Directed arrow points
                if (eg.arrowPoints() != null && eg.arrowPoints().length >= 6) {
                    assertNotNull(record.arrow());
                    for (int i = 0; i < eg.arrowPoints().length; i++) {
                        assertEquals(eg.arrowPoints()[i], record.arrow().getPoints().get(i), 1e-6);
                    }
                }
            }
        });
    }

    @Test
    @DisplayName("MN-03: Resize scales uniformly via Group transform without recomputing logical node positions")
    void testResizeScalesUniformlyWithoutRecomputingLogicalPositions() throws Exception {
        runOnFx(() -> {
            List<String> nodes = createSampleNodes();
            List<GraphEdge> edges = createSampleEdges();
            GraphLayoutSnapshot snapshot = GraphLayoutFactory.createInitialLayout(nodes, 1L);

            GraphReplayCanvas canvas = new GraphReplayCanvas();
            canvas.initGraph(nodes, edges, "Undirected", snapshot);

            // Record initial node instances and logical coordinates
            Map<String, StackPane> initialPanes = new HashMap<>(canvas.getNodePanes());
            Map<String, Double> initialX = new HashMap<>();
            Map<String, Double> initialY = new HashMap<>();
            for (String n : nodes) {
                initialX.put(n, initialPanes.get(n).getLayoutX());
                initialY.put(n, initialPanes.get(n).getLayoutY());
            }

            // Resize viewport to 400 x 300 (small compact)
            canvas.resize(400, 300);
            canvas.layout();

            double scaleSmall = canvas.getScaleTransform().getX();
            assertTrue(scaleSmall > 0 && scaleSmall < 1.0, "Scale should shrink for small viewport: " + scaleSmall);
            assertEquals(scaleSmall, canvas.getScaleTransform().getY(), 1e-6, "Scale transform must be uniform (square)");

            // Verify all node instances and logical coordinates are preserved exactly
            for (String n : nodes) {
                assertSame(initialPanes.get(n), canvas.getNodePanes().get(n), "Node instance must be identical (==) across resize");
                assertEquals(initialX.get(n), canvas.getNodePanes().get(n).getLayoutX(), 1e-9, "Logical X must not change on resize");
                assertEquals(initialY.get(n), canvas.getNodePanes().get(n).getLayoutY(), 1e-9, "Logical Y must not change on resize");
            }

            // Resize viewport to 1600 x 1000 (large wide)
            canvas.resize(1600, 1000);
            canvas.layout();

            double scaleLarge = canvas.getScaleTransform().getX();
            assertTrue(scaleLarge <= 1.30, "Scale cap at 1.30 must be respected: " + scaleLarge);
            assertEquals(scaleLarge, canvas.getScaleTransform().getY(), 1e-6);

            for (String n : nodes) {
                assertSame(initialPanes.get(n), canvas.getNodePanes().get(n));
                assertEquals(initialX.get(n), canvas.getNodePanes().get(n).getLayoutX(), 1e-9);
                assertEquals(initialY.get(n), canvas.getNodePanes().get(n).getLayoutY(), 1e-9);
            }
        });
    }

    @Test
    @DisplayName("MN-03: Viewport bounds guarantee all content stays within viewport")
    void testViewportBoundariesKeepContentWithinViewport() throws Exception {
        runOnFx(() -> {
            List<String> nodes = createSampleNodes();
            List<GraphEdge> edges = createSampleEdges();
            GraphLayoutSnapshot snapshot = GraphLayoutFactory.createInitialLayout(nodes, 1L);

            GraphReplayCanvas canvas = new GraphReplayCanvas();
            canvas.initGraph(nodes, edges, "Undirected", snapshot);

            // Test aspect ratios: 800x400 (wide), 300x500 (tall), 500x500 (square)
            double[][] dimensions = {{800, 400}, {300, 500}, {500, 500}, {1200, 700}};
            for (double[] dim : dimensions) {
                double w = dim[0];
                double h = dim[1];
                canvas.resize(w, h);
                canvas.layout();

                double scale = canvas.getScaleTransform().getX();
                double renderedW = snapshot.getLogicalWidth() * scale;
                double renderedH = snapshot.getLogicalHeight() * scale;

                assertTrue(renderedW <= w + 1e-6, "Rendered width " + renderedW + " must stay within viewport " + w);
                assertTrue(renderedH <= h + 1e-6, "Rendered height " + renderedH + " must stay within viewport " + h);

                double dx = canvas.getContentGroup().getLayoutX();
                double dy = canvas.getContentGroup().getLayoutY();
                assertTrue(dx >= 0.0, "Centered offset dx must be non-negative: " + dx);
                assertTrue(dy >= 0.0, "Centered offset dy must be non-negative: " + dy);
                assertTrue(dx + renderedW <= w + 1e-6, "Rendered right edge must stay within viewport");
                assertTrue(dy + renderedH <= h + 1e-6, "Rendered bottom edge must stay within viewport");
            }
        });
    }

    @Test
    @DisplayName("MN-03: Primary drag events in replay cause zero movement and bubble to ancestor container")
    void testPrimaryDragEventsReplayNoMovement() throws Exception {
        runOnFx(() -> {
            List<String> nodes = createSampleNodes();
            List<GraphEdge> edges = createSampleEdges();
            GraphLayoutSnapshot snapshot = GraphLayoutFactory.createInitialLayout(nodes, 1L);

            GraphReplayCanvas canvas = new GraphReplayCanvas();
            canvas.initGraph(nodes, edges, "Undirected", snapshot);

            StackPane parent = new StackPane(canvas);
            Scene scene = new Scene(parent, 800, 600);

            AtomicBoolean parentReceivedDrag = new AtomicBoolean(false);
            parent.addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> parentReceivedDrag.set(true));

            StackPane nodeA = canvas.getNodePanes().get("A");
            assertNotNull(nodeA);
            double origX = nodeA.getLayoutX();
            double origY = nodeA.getLayoutY();

            // Simulate primary mouse press and drag attempt on node
            MouseEvent press = new MouseEvent(
                    MouseEvent.MOUSE_PRESSED, origX, origY, origX, origY,
                    MouseButton.PRIMARY, 1, false, false, false, false,
                    true, false, false, false, false, false, null
            );
            nodeA.fireEvent(press);

            MouseEvent drag = new MouseEvent(
                    MouseEvent.MOUSE_DRAGGED, origX + 200, origY + 150, origX + 200, origY + 150,
                    MouseButton.PRIMARY, 1, false, false, false, false,
                    true, false, false, false, false, false, null
            );
            nodeA.fireEvent(drag);

            assertTrue(parentReceivedDrag.get(), "Drag event on node must bubble to ancestor container without being consumed");

            // Reset and fire drag on canvas itself
            parentReceivedDrag.set(false);
            canvas.fireEvent(drag);
            assertTrue(parentReceivedDrag.get(), "Drag event on canvas must bubble to ancestor container without being consumed");

            MouseEvent release = new MouseEvent(
                    MouseEvent.MOUSE_RELEASED, origX + 200, origY + 150, origX + 200, origY + 150,
                    MouseButton.PRIMARY, 1, false, false, false, false,
                    false, false, false, false, false, false, null
            );
            nodeA.fireEvent(release);

            // Assert coordinates did NOT change by even 1 nanometer
            assertEquals(origX, nodeA.getLayoutX(), 1e-9, "Node X must not move on drag event in replay");
            assertEquals(origY, nodeA.getLayoutY(), 1e-9, "Node Y must not move on drag event in replay");
            assertEquals(snapshot, canvas.getLayoutSnapshot(), "Layout snapshot must remain intact");
        });
    }

    @Test
    @DisplayName("MN-03: Node and edge scene graph object identities preserved across frames and resize")
    void testNodeAndEdgeObjectIdentitiesPreservedAcrossFramesAndResize() throws Exception {
        runOnFx(() -> {
            List<String> nodes = createSampleNodes();
            List<GraphEdge> edges = createSampleEdges();
            GraphLayoutSnapshot snapshot = GraphLayoutFactory.createInitialLayout(nodes, 1L);

            GraphReplayCanvas canvas = new GraphReplayCanvas();
            canvas.initGraph(nodes, edges, "Undirected", snapshot);

            StackPane nodeA = canvas.getNodePanes().get("A");
            GraphReplayCanvas.EdgeVisualRecord edge1 = canvas.getEdgeVisuals().get(1);

            // Generate real trace using GraphShortestPathEngine
            com.algorithmstudio.model.GraphRequest req = new com.algorithmstudio.model.GraphRequest(
                    "Dijkstra", "Undirected", "A", "L", nodes,
                    List.of(new Object[]{"A", "B", 4}, new Object[]{"A", "C", 2}, new Object[]{"B", "D", 5})
            );
            com.algorithmstudio.service.graph.GraphTrace trace =
                    new com.algorithmstudio.service.graph.GraphShortestPathEngine().solveWithTrace(
                            req, com.algorithmstudio.service.graph.GraphTraceOptions.defaults()
                    );

            // Render Frame 0
            canvas.renderFrame(trace.frames().get(0));
            assertSame(nodeA, canvas.getNodePanes().get("A"), "Node A identity preserved in Frame 0");
            assertSame(edge1, canvas.getEdgeVisuals().get(1), "Edge 1 identity preserved in Frame 0");

            // Render Frame 1
            if (trace.frames().size() > 1) {
                canvas.renderFrame(trace.frames().get(1));
                assertSame(nodeA, canvas.getNodePanes().get("A"), "Node A identity preserved in Frame 1");
                assertSame(edge1, canvas.getEdgeVisuals().get(1), "Edge 1 identity preserved in Frame 1");
            }

            // Resize canvas multiple times
            canvas.resize(500, 350);
            canvas.layout();
            canvas.resize(800, 600);
            canvas.layout();

            assertSame(nodeA, canvas.getNodePanes().get("A"), "Node A identity preserved after resize");
            assertSame(edge1, canvas.getEdgeVisuals().get(1), "Edge 1 identity preserved after resize");
        });
    }

    @Test
    @DisplayName("MN-03: Null layout fallback creates deterministic compatible layout")
    void testNullLayoutFallbackCreatesDeterministicCompatibleLayout() throws Exception {
        runOnFx(() -> {
            List<String> nodes = createSampleNodes();
            List<GraphEdge> edges = createSampleEdges();

            GraphReplayCanvas canvas = new GraphReplayCanvas();
            // Call both overloads with null
            canvas.initGraph(nodes, edges, "Undirected");

            assertNotNull(canvas.getLayoutSnapshot(), "Layout snapshot must be generated on null fallback");
            assertEquals(12, canvas.getLayoutSnapshot().getNodeCount());
            assertTrue(canvas.getLayoutSnapshot().containsNode("A"));
            assertTrue(canvas.getLayoutSnapshot().containsNode("L"));
            assertEquals(1180.0, canvas.getLayoutSnapshot().getLogicalWidth(), 1e-6);
            assertEquals(580.0, canvas.getLayoutSnapshot().getLogicalHeight(), 1e-6);

            // Test explicit overload with null
            canvas.initGraph(nodes, edges, "Directed", null);
            assertNotNull(canvas.getLayoutSnapshot());
            assertEquals(12, canvas.getLayoutSnapshot().getNodeCount());
        });
    }

    @Test
    @DisplayName("MN-03: setLayoutSnapshot validates and repositions without recreating node panes")
    void testSetLayoutSnapshotValidatesAndRepositions() throws Exception {
        runOnFx(() -> {
            List<String> nodes = createSampleNodes();
            List<GraphEdge> edges = createSampleEdges();
            GraphLayoutSnapshot initial = GraphLayoutFactory.createInitialLayout(nodes, 1L);

            GraphReplayCanvas canvas = new GraphReplayCanvas();
            canvas.initGraph(nodes, edges, "Undirected", initial);

            StackPane nodeA = canvas.getNodePanes().get("A");

            // Apply valid moved snapshot
            GraphLayoutSnapshot moved = GraphNodeMovePolicy.applyMove(initial, "A", 150.0, 150.0, 1L);
            boolean applied = canvas.setLayoutSnapshot(moved);
            assertTrue(applied);
            assertSame(nodeA, canvas.getNodePanes().get("A"), "Node pane instance must not be recreated");
            assertEquals(150.0 - GraphGeometryHelper.NODE_RADIUS, nodeA.getLayoutX(), 1e-6);
            assertEquals(150.0 - GraphGeometryHelper.NODE_RADIUS, nodeA.getLayoutY(), 1e-6);

            // Reject invalid null snapshot
            assertFalse(canvas.setLayoutSnapshot(null));

            // Reject mismatched vertex set
            GraphLayoutSnapshot mismatched = new GraphLayoutSnapshot(1L, 1180, 580, Map.of("X", new GraphLayoutSnapshot.Point2D(100, 100)));
            assertFalse(canvas.setLayoutSnapshot(mismatched));

            // Reject overlapping nodes violating D=60
            Map<String, GraphLayoutSnapshot.Point2D> overlappingPositions = new LinkedHashMap<>(moved.getPositions());
            overlappingPositions.put("B", new GraphLayoutSnapshot.Point2D(150.0, 160.0)); // distance only 10 < 60
            GraphLayoutSnapshot overlapping = new GraphLayoutSnapshot(1L, 1180, 580, overlappingPositions);
            assertFalse(canvas.setLayoutSnapshot(overlapping));
        });
    }

    @Test
    @DisplayName("MN-03: initGraph rejects incompatible node-set layout and preserves existing canvas state")
    void testInitGraphRejectsIncompatibleNodeSet() throws Exception {
        runOnFx(() -> {
            List<String> nodes = createSampleNodes();
            List<GraphEdge> edges = createSampleEdges();
            GraphLayoutSnapshot validInitial = GraphLayoutFactory.createInitialLayout(nodes, 1L);

            GraphReplayCanvas canvas = new GraphReplayCanvas();
            canvas.initGraph(nodes, edges, "Undirected", validInitial);
            assertEquals(12, canvas.getNodePanes().size());

            // 1. Mismatched extra node
            Map<String, GraphLayoutSnapshot.Point2D> extraPositions = new LinkedHashMap<>(validInitial.getPositions());
            extraPositions.put("EXTRA", new GraphLayoutSnapshot.Point2D(500, 300));
            GraphLayoutSnapshot extraLayout = new GraphLayoutSnapshot(1L, 1180, 580, extraPositions);

            IllegalArgumentException ex1 = assertThrows(IllegalArgumentException.class,
                    () -> canvas.initGraph(nodes, edges, "Undirected", extraLayout),
                    "Must reject layout with unexpected extra nodes");
            assertTrue(ex1.getMessage().contains("Incompatible layout node set"));
            assertEquals(12, canvas.getNodePanes().size(), "Canvas state must NOT be cleared on rejected layout");
            assertSame(validInitial, canvas.getLayoutSnapshot(), "Existing layout must be preserved");

            // 2. Mismatched missing node
            Map<String, GraphLayoutSnapshot.Point2D> missingPositions = new LinkedHashMap<>(validInitial.getPositions());
            missingPositions.remove("L");
            GraphLayoutSnapshot missingLayout = new GraphLayoutSnapshot(1L, 1180, 580, missingPositions);

            IllegalArgumentException ex2 = assertThrows(IllegalArgumentException.class,
                    () -> canvas.initGraph(nodes, edges, "Undirected", missingLayout),
                    "Must reject layout with missing nodes");
            assertTrue(ex2.getMessage().contains("Incompatible layout node set"));
            assertEquals(12, canvas.getNodePanes().size());
            assertSame(validInitial, canvas.getLayoutSnapshot());
        });
    }

    @Test
    @DisplayName("MN-03: initGraph rejects out-of-bounds or overlapping layout before mutating state")
    void testInitGraphRejectsOutOfBoundsOrOverlappingLayout() throws Exception {
        runOnFx(() -> {
            List<String> nodes = createSampleNodes();
            List<GraphEdge> edges = createSampleEdges();
            GraphLayoutSnapshot validInitial = GraphLayoutFactory.createInitialLayout(nodes, 1L);

            GraphReplayCanvas canvas = new GraphReplayCanvas();
            canvas.initGraph(nodes, edges, "Undirected", validInitial);

            // 1. Overlapping nodes (distance < MIN_DISTANCE 60)
            Map<String, GraphLayoutSnapshot.Point2D> overlappingPositions = new LinkedHashMap<>(validInitial.getPositions());
            overlappingPositions.put("B", new GraphLayoutSnapshot.Point2D(
                    validInitial.getPosition("A").x() + 10.0,
                    validInitial.getPosition("A").y()
            ));
            GraphLayoutSnapshot overlappingLayout = new GraphLayoutSnapshot(1L, 1180, 580, overlappingPositions);

            IllegalArgumentException exOverlap = assertThrows(IllegalArgumentException.class,
                    () -> canvas.initGraph(nodes, edges, "Undirected", overlappingLayout),
                    "Must reject overlapping nodes violating D=60");
            assertTrue(exOverlap.getMessage().contains("boundary or minimum distance"));
            assertEquals(12, canvas.getNodePanes().size(), "Canvas state must NOT be cleared on rejected layout");
            assertSame(validInitial, canvas.getLayoutSnapshot(), "Existing layout must be preserved");

            // 2. Out-of-bounds node position (violating boundary margin)
            Map<String, GraphLayoutSnapshot.Point2D> outOfBoundsPositions = new LinkedHashMap<>(validInitial.getPositions());
            outOfBoundsPositions.put("A", new GraphLayoutSnapshot.Point2D(5.0, 5.0)); // margin is 22
            GraphLayoutSnapshot oobLayout = new GraphLayoutSnapshot(1L, 1180, 580, outOfBoundsPositions);

            IllegalArgumentException exOob = assertThrows(IllegalArgumentException.class,
                    () -> canvas.initGraph(nodes, edges, "Undirected", oobLayout),
                    "Must reject out-of-bounds positions violating boundary margin");
            assertTrue(exOob.getMessage().contains("boundary or minimum distance"));
            assertEquals(12, canvas.getNodePanes().size());
            assertSame(validInitial, canvas.getLayoutSnapshot());
        });
    }
}
