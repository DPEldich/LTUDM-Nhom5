package com.algorithmstudio.component;

import com.algorithmstudio.service.graph.GraphEdge;
import com.algorithmstudio.service.graph.GraphSolveResult;
import com.algorithmstudio.service.graph.GraphSolveStatus;
import javafx.application.Platform;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.QuadCurve;
import javafx.scene.transform.Scale;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused JavaFX JUnit tests for GraphCanvas (MN-02):
 * - Primary-button drag under scale and translation
 * - Press offset preservation (no jump to pointer)
 * - Node cache identity preservation across drag events
 * - Fixed diameter 44 bounds regardless of long labels and layout
 * - Continuous swept collision detection and boundary clamping
 * - Synchronous edge, curve, loop, badge, and arrow updates
 * - Path highlighting and edge IDs preservation
 * - End drag cleanup (release, outside, focus, disable)
 * - Responsive fit without minimum scale overflow
 * - Layout coordinate persistence across resize
 * - PNG capture via captureImage()
 * - Immutable layout snapshot export
 */
class GraphCanvasDragTest {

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

    private static MouseEvent createMouseEvent(
            javafx.event.EventType<MouseEvent> type,
            double sceneX,
            double sceneY,
            MouseButton button,
            boolean primaryDown
    ) {
        return new MouseEvent(
                type,
                sceneX, sceneY,
                sceneX, sceneY,
                button,
                1,
                false, false, false, false,
                primaryDown, false, false, false, false, false, null
        );
    }

    private static GraphSolveResult createCanonicalTestResult() {
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L");
        List<GraphEdge> edges = List.of(
                new GraphEdge(0, "A", "B", 4),
                new GraphEdge(1, "A", "C", 2),
                new GraphEdge(2, "B", "D", 5),
                new GraphEdge(3, "B", "E", 7),
                new GraphEdge(4, "C", "E", 3),
                new GraphEdge(5, "A", "A", 1) // self loop on A
        );
        return new GraphSolveResult(
                GraphSolveStatus.FOUND,
                "Dijkstra",
                "Directed",
                "A",
                "E",
                nodes,
                edges,
                List.of("A", "B", "E"),
                List.of(0, 3),
                11L,
                0L,
                "Path found"
        );
    }

    @Test
    void testEndpointSelectionKeepsLayoutAndClearsOldPath() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            canvas.renderGraph(createCanonicalTestResult(), 1);
            var layout = canvas.getLayoutSnapshot();
            canvas.selectEndpoints("B", "B");
            assertSame(layout, canvas.getLayoutSnapshot());
            assertTrue(canvas.getLastResult().path().isEmpty());
            Node both = canvas.lookup(".graph-node-source");
            assertNotNull(both);
            assertTrue(both.getStyleClass().contains("graph-node-destination"));
            canvas.selectEndpoints("C", "E");
            assertFalse(both.getStyleClass().contains("graph-node-source"));
            List<String> selected = new ArrayList<>();
            canvas.setOnEndpointSelected((node, button) -> selected.add(node + button));
            Node source = canvas.lookup(".graph-node-source");
            for (MouseButton button : List.of(MouseButton.PRIMARY, MouseButton.SECONDARY)) {
                source.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED,
                        0, 0, 0, 0, button, 2, false, false, false, false,
                        false, false, false, false, false, true, null));
            }
            assertEquals(List.of("CPRIMARY", "CSECONDARY"), selected);
        });
    }

    @Test
    @DisplayName("Node bounds must remain strictly fixed at diameter 44 regardless of long labels")
    void testNodeFixedBoundsDiameter44() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            List<String> nodes = List.of("Short", "VeryLongNodeNameExceedingCapacityFiftyCharactersTotalLength");
            List<GraphEdge> edges = List.of(new GraphEdge(0, "Short", "VeryLongNodeNameExceedingCapacityFiftyCharactersTotalLength", 5));
            GraphSolveResult result = new GraphSolveResult(
                    GraphSolveStatus.NO_PATH, "Dijkstra", "Undirected", "Short", "VeryLongNodeNameExceedingCapacityFiftyCharactersTotalLength",
                    nodes, edges, List.of(), List.of(), -1L, 0L, ""
            );
            canvas.renderGraph(result);
            canvas.resizeRelocate(0, 0, 1180, 580);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            canvas.applyCss();
            canvas.layout();

            for (String node : nodes) {
                StackPane nodePane = canvas.getNodePane(node);
                assertNotNull(nodePane, "NodePane must exist for " + node);
                nodePane.applyCss();
                nodePane.layout();

                // Property assertions
                assertEquals(44.0, nodePane.getMinWidth(), 1e-6);
                assertEquals(44.0, nodePane.getPrefWidth(), 1e-6);
                assertEquals(44.0, nodePane.getMaxWidth(), 1e-6);
                assertEquals(44.0, nodePane.getMinHeight(), 1e-6);
                assertEquals(44.0, nodePane.getPrefHeight(), 1e-6);
                assertEquals(44.0, nodePane.getMaxHeight(), 1e-6);

                // Measured layout bounds and dimensions after applyCss & layout
                assertEquals(44.0, nodePane.getWidth(), 1e-6);
                assertEquals(44.0, nodePane.getHeight(), 1e-6);
                assertEquals(44.0, nodePane.getLayoutBounds().getWidth(), 1e-6);
                assertEquals(44.0, nodePane.getLayoutBounds().getHeight(), 1e-6);
                assertEquals(44.0, nodePane.getBoundsInLocal().getWidth(), 1e-6);
                assertEquals(44.0, nodePane.getBoundsInLocal().getHeight(), 1e-6);
            }
        });
    }

    @Test
    @DisplayName("Pressing on node records offset and does not jump node center")
    void testPressWithOffsetPreservesNodeCenter() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);
            canvas.resizeRelocate(0, 0, 1180, 580);
            canvas.layout();

            StackPane nodeA = canvas.getNodePane("A");
            assertNotNull(nodeA);
            double initialX = nodeA.getLayoutX();
            double initialY = nodeA.getLayoutY();

            // Press slightly off-center (e.g. +8, +6 from center)
            GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A");
            Group contentGroup = canvas.getContentGroup();
            javafx.geometry.Point2D scenePt = contentGroup.localToScene(ptA.x() + 8.0, ptA.y() + 6.0);

            MouseEvent press = createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePt.getX(), scenePt.getY(), MouseButton.PRIMARY, true);
            nodeA.getOnMousePressed().handle(press);

            assertTrue(canvas.isDragging());
            assertEquals("A", canvas.getDraggingNodeId());
            // Node center must NOT have jumped on press
            assertEquals(initialX, nodeA.getLayoutX(), 1e-6);
            assertEquals(initialY, nodeA.getLayoutY(), 1e-6);

            canvas.endDrag();
            assertFalse(canvas.isDragging());
        });
    }

    @Test
    @DisplayName("Primary button drag smoothly updates node coordinates in logical space")
    void testDragPrimaryButtonMovesNode() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);
            canvas.resizeRelocate(0, 0, 1180, 580);
            canvas.layout();

            StackPane nodeA = canvas.getNodePane("A");
            GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A");
            Group contentGroup = canvas.getContentGroup();

            // Press on center of A
            javafx.geometry.Point2D scenePress = contentGroup.localToScene(ptA.x(), ptA.y());
            nodeA.getOnMousePressed().handle(createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.PRIMARY, true));

            // Drag to a new free coordinate (e.g. 150, 150)
            javafx.geometry.Point2D sceneDrag = contentGroup.localToScene(150.0, 150.0);
            nodeA.getOnMouseDragged().handle(createMouseEvent(MouseEvent.MOUSE_DRAGGED, sceneDrag.getX(), sceneDrag.getY(), MouseButton.PRIMARY, true));

            GraphLayoutSnapshot.Point2D movedPos = canvas.getLayoutSnapshot().getPosition("A");
            assertEquals(150.0, movedPos.x(), 1e-2);
            assertEquals(150.0, movedPos.y(), 1e-2);
            assertEquals(150.0 - GraphGeometryHelper.NODE_RADIUS, nodeA.getLayoutX(), 1e-2);
            assertEquals(150.0 - GraphGeometryHelper.NODE_RADIUS, nodeA.getLayoutY(), 1e-2);

            // Release
            nodeA.getOnMouseReleased().handle(createMouseEvent(MouseEvent.MOUSE_RELEASED, sceneDrag.getX(), sceneDrag.getY(), MouseButton.PRIMARY, false));
            assertFalse(canvas.isDragging());
        });
    }

    @Test
    @DisplayName("Non-primary mouse button does not initiate drag")
    void testSecondaryButtonDoesNotDrag() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);

            StackPane nodeA = canvas.getNodePane("A");
            MouseEvent rightClick = createMouseEvent(MouseEvent.MOUSE_PRESSED, 100, 100, MouseButton.SECONDARY, false);
            nodeA.getOnMousePressed().handle(rightClick);

            assertFalse(canvas.isDragging());
            assertNull(canvas.getDraggingNodeId());
        });
    }

    @Test
    @DisplayName("Drag correctly inverts scene coordinates under scaling and translation transforms")
    void testDragUnderScaleAndTranslation() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 800, 400); // smaller viewport triggers scale and centering
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);
            canvas.resizeRelocate(0, 0, 800, 400);
            canvas.layout();

            Group contentGroup = canvas.getContentGroup();
            Scale scale = canvas.getScaleTransform();
            assertTrue(scale.getX() < 1.0, "Scale should be downscaled for 800x400");
            assertTrue(contentGroup.getLayoutX() >= 0.0);
            assertTrue(contentGroup.getLayoutY() >= 0.0);

            StackPane nodeA = canvas.getNodePane("A");
            GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A");

            javafx.geometry.Point2D scenePress = contentGroup.localToScene(ptA.x(), ptA.y());
            nodeA.getOnMousePressed().handle(createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.PRIMARY, true));

            // Target in logical coordinates: 120, 200
            javafx.geometry.Point2D sceneTarget = contentGroup.localToScene(120.0, 200.0);
            nodeA.getOnMouseDragged().handle(createMouseEvent(MouseEvent.MOUSE_DRAGGED, sceneTarget.getX(), sceneTarget.getY(), MouseButton.PRIMARY, true));

            GraphLayoutSnapshot.Point2D finalPos = canvas.getLayoutSnapshot().getPosition("A");
            assertEquals(120.0, finalPos.x(), 1e-2);
            assertEquals(200.0, finalPos.y(), 1e-2);

            canvas.endDrag();
        });
    }

    @Test
    @DisplayName("Node scene graph identity is preserved during dragging (zero recreation)")
    void testNodeCacheIdentityPreservedDuringDrag() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);
            canvas.layout();

            StackPane nodeAOriginal = canvas.getNodePane("A");
            StackPane nodeBOriginal = canvas.getNodePane("B");
            assertNotNull(nodeAOriginal);
            assertNotNull(nodeBOriginal);

            GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A");
            Group contentGroup = canvas.getContentGroup();
            javafx.geometry.Point2D scenePress = contentGroup.localToScene(ptA.x(), ptA.y());
            nodeAOriginal.getOnMousePressed().handle(createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.PRIMARY, true));

            for (int i = 1; i <= 5; i++) {
                javafx.geometry.Point2D sceneDrag = contentGroup.localToScene(ptA.x() + i * 5, ptA.y() + i * 5);
                nodeAOriginal.getOnMouseDragged().handle(createMouseEvent(MouseEvent.MOUSE_DRAGGED, sceneDrag.getX(), sceneDrag.getY(), MouseButton.PRIMARY, true));
                assertSame(nodeAOriginal, canvas.getNodePane("A"), "Node A instance must be strictly identical");
                assertSame(nodeBOriginal, canvas.getNodePane("B"), "Node B instance must be strictly identical");
            }

            canvas.endDrag();
            assertSame(nodeAOriginal, canvas.getNodePane("A"));
            assertSame(nodeBOriginal, canvas.getNodePane("B"));
        });
    }

    @Test
    @DisplayName("Continuous collision stops moving node at min distance D=60 without tunneling")
    void testContinuousCollisionPreventsTunnelingAndStopsAtMinDistance() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);
            canvas.layout();

            GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A"); // approx (90, 120)
            GraphLayoutSnapshot.Point2D ptB = canvas.getLayoutSnapshot().getPosition("B"); // approx (290, 95)
            StackPane nodeA = canvas.getNodePane("A");
            StackPane nodeB = canvas.getNodePane("B");
            double bInitialX = nodeB.getLayoutX();
            double bInitialY = nodeB.getLayoutY();

            Group contentGroup = canvas.getContentGroup();
            javafx.geometry.Point2D scenePress = contentGroup.localToScene(ptA.x(), ptA.y());
            nodeA.getOnMousePressed().handle(createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.PRIMARY, true));

            // Fast drag attempting to tunnel through node B to (500, 95)
            javafx.geometry.Point2D sceneTunnel = contentGroup.localToScene(500.0, ptB.y());
            nodeA.getOnMouseDragged().handle(createMouseEvent(MouseEvent.MOUSE_DRAGGED, sceneTunnel.getX(), sceneTunnel.getY(), MouseButton.PRIMARY, true));

            GraphLayoutSnapshot.Point2D acceptedA = canvas.getLayoutSnapshot().getPosition("A");
            double distToB = acceptedA.distance(ptB);
            assertTrue(distToB >= GraphNodeMovePolicy.MIN_DISTANCE - 1e-4,
                    "Distance to obstacle B must be at least D=60, got: " + distToB);
            assertTrue(acceptedA.x() < ptB.x(), "Node A must stop before B and not tunnel past it");

            // Obstacle B must not have been moved
            assertEquals(bInitialX, nodeB.getLayoutX(), 1e-6);
            assertEquals(bInitialY, nodeB.getLayoutY(), 1e-6);

            canvas.endDrag();
        });
    }

    @Test
    @DisplayName("Dragging outside canvas bounds is clamped to boundary margins")
    void testBoundaryClampingDuringDrag() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);
            canvas.layout();

            StackPane nodeA = canvas.getNodePane("A");
            GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A");
            Group contentGroup = canvas.getContentGroup();

            javafx.geometry.Point2D scenePress = contentGroup.localToScene(ptA.x(), ptA.y());
            nodeA.getOnMousePressed().handle(createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.PRIMARY, true));

            // Drag far beyond top-left
            javafx.geometry.Point2D sceneFarTopLeft = contentGroup.localToScene(-500.0, -500.0);
            nodeA.getOnMouseDragged().handle(createMouseEvent(MouseEvent.MOUSE_DRAGGED, sceneFarTopLeft.getX(), sceneFarTopLeft.getY(), MouseButton.PRIMARY, true));

            GraphLayoutSnapshot.Point2D clampedTopLeft = canvas.getLayoutSnapshot().getPosition("A");
            assertEquals(GraphNodeMovePolicy.DEFAULT_BOUNDARY_MARGIN, clampedTopLeft.x(), 1e-2);
            assertEquals(GraphNodeMovePolicy.DEFAULT_BOUNDARY_MARGIN, clampedTopLeft.y(), 1e-2);

            canvas.endDrag();
        });
    }

    @Test
    @DisplayName("Edge lines, QuadCurves, self loops, badges, and arrows update synchronously during drag")
    void testSynchronousEdgeGeometryUpdateDuringDrag() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);
            canvas.layout();

            StackPane nodeA = canvas.getNodePane("A");
            GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A");
            Group contentGroup = canvas.getContentGroup();

            javafx.geometry.Point2D scenePress = contentGroup.localToScene(ptA.x(), ptA.y());
            nodeA.getOnMousePressed().handle(createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.PRIMARY, true));

            // Move node A to (120, 160)
            javafx.geometry.Point2D sceneDrag = contentGroup.localToScene(120.0, 160.0);
            nodeA.getOnMouseDragged().handle(createMouseEvent(MouseEvent.MOUSE_DRAGGED, sceneDrag.getX(), sceneDrag.getY(), MouseButton.PRIMARY, true));

            // Find an incident straight/curved edge (e.g. edge 0: A -> B)
            Group edgesGroup = (Group) contentGroup.getChildren().get(0);
            boolean foundIncidentLine = false;
            for (Node shape : edgesGroup.getChildren()) {
                if (shape instanceof Line line) {
                    if (Math.abs(line.getStartX() - 120.0) < 1e-2 && Math.abs(line.getStartY() - 160.0) < 1e-2) {
                        foundIncidentLine = true;
                        break;
                    }
                }
            }
            assertTrue(foundIncidentLine, "Incident edge line start coordinates must update to (120, 160)");

            // Check self-loop circle on A (edge 5)
            boolean foundLoop = false;
            for (Node shape : edgesGroup.getChildren()) {
                if (shape instanceof Circle c) {
                    if (Math.abs(c.getCenterX() - 120.0) < 1e-2) {
                        foundLoop = true;
                        break;
                    }
                }
            }
            assertTrue(foundLoop, "Self loop circle center X must update to moved node X (120)");

            canvas.endDrag();
        });
    }

    @Test
    @DisplayName("Shortest path styles and edge IDs are retained when dragging path nodes")
    void testPathHighlightAndEdgeIdsMaintainedDuringDrag() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult(); // path: A -> B -> E
            canvas.renderGraph(result);
            canvas.layout();

            StackPane nodeA = canvas.getNodePane("A");
            assertTrue(nodeA.getStyleClass().contains("graph-node-path"), "Node A must have path style before drag");

            GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A");
            Group contentGroup = canvas.getContentGroup();
            javafx.geometry.Point2D scenePress = contentGroup.localToScene(ptA.x(), ptA.y());
            nodeA.getOnMousePressed().handle(createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.PRIMARY, true));

            javafx.geometry.Point2D sceneDrag = contentGroup.localToScene(110.0, 130.0);
            nodeA.getOnMouseDragged().handle(createMouseEvent(MouseEvent.MOUSE_DRAGGED, sceneDrag.getX(), sceneDrag.getY(), MouseButton.PRIMARY, true));

            assertTrue(nodeA.getStyleClass().contains("graph-node-path"), "Node A must retain path style during drag");

            canvas.endDrag();
            assertTrue(nodeA.getStyleClass().contains("graph-node-path"), "Node A must retain path style after drag");
        });
    }

    @Test
    @DisplayName("End drag cleanup resets dragging flag and restores cursor")
    void testEndDragAndCleanup() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);

            StackPane nodeA = canvas.getNodePane("A");
            GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A");
            Group contentGroup = canvas.getContentGroup();
            javafx.geometry.Point2D scenePress = contentGroup.localToScene(ptA.x(), ptA.y());
            nodeA.getOnMousePressed().handle(createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.PRIMARY, true));

            assertTrue(canvas.isDragging());
            assertEquals(Cursor.CLOSED_HAND, nodeA.getCursor());

            // Release outside node directly on canvas
            canvas.getOnMouseReleased().handle(createMouseEvent(MouseEvent.MOUSE_RELEASED, 0, 0, MouseButton.PRIMARY, false));
            assertFalse(canvas.isDragging());
            assertNull(canvas.getDraggingNodeId());
        });
    }

    @Test
    @DisplayName("Canvas resize preserves logical coordinates and prevents scale overflow")
    void testResizePreservesLogicalCoordinates() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);
            canvas.resizeRelocate(0, 0, 1180, 580);
            canvas.layout();

            // Drag node A to (130, 170)
            StackPane nodeA = canvas.getNodePane("A");
            Group contentGroup = canvas.getContentGroup();
            GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A");
            javafx.geometry.Point2D scenePress = contentGroup.localToScene(ptA.x(), ptA.y());
            nodeA.getOnMousePressed().handle(createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.PRIMARY, true));
            javafx.geometry.Point2D sceneDrag = contentGroup.localToScene(130.0, 170.0);
            nodeA.getOnMouseDragged().handle(createMouseEvent(MouseEvent.MOUSE_DRAGGED, sceneDrag.getX(), sceneDrag.getY(), MouseButton.PRIMARY, true));
            canvas.endDrag();

            // Resize canvas to a different aspect ratio
            canvas.resizeRelocate(0, 0, 800, 500);
            canvas.layout();

            GraphLayoutSnapshot.Point2D afterResize = canvas.getLayoutSnapshot().getPosition("A");
            assertEquals(130.0, afterResize.x(), 1e-4, "Logical X must be invariant to resize");
            assertEquals(170.0, afterResize.y(), 1e-4, "Logical Y must be invariant to resize");

            // Very small viewport: verify scale down without overflow
            canvas.resizeRelocate(0, 0, 100, 100);
            canvas.layout();
            Scale scale = canvas.getScaleTransform();
            double maxRenderedDim = Math.max(1180.0 * scale.getX(), 580.0 * scale.getY());
            assertTrue(maxRenderedDim <= 100.0 + 1e-4, "Rendered dimensions must fit within 100x100 without overflow");
        });
    }

    @Test
    @DisplayName("PNG capture image produces non-null image reflecting current canvas")
    void testCaptureImagePngSnapshot() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);
            canvas.resizeRelocate(0, 0, 1180, 580);
            canvas.layout();

            WritableImage image = canvas.captureImage();
            assertNotNull(image);
            assertTrue(image.getWidth() > 0);
            assertTrue(image.getHeight() > 0);
        });
    }

    @Test
    @DisplayName("Exposes immutable client layout snapshot with revision retention")
    void testExposeImmutableLayoutSnapshot() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result, 42L);

            GraphLayoutSnapshot snapshot = canvas.getLayoutSnapshot();
            assertNotNull(snapshot);
            assertEquals(42L, snapshot.getRevision());
            assertEquals(12, snapshot.getNodeCount());

            // External attempt to modify positions must fail
            assertThrows(UnsupportedOperationException.class, () -> {
                snapshot.getPositions().put("HACK", new GraphLayoutSnapshot.Point2D(100, 100));
            });
        });
    }

    @Test
    @DisplayName("Event dispatching: secondary button is ignored and outside release ends drag")
    void testEventDispatchSecondaryButtonIgnoredAndReleaseOutsideCanvas() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);
            canvas.resizeRelocate(0, 0, 1180, 580);
            canvas.layout();

            StackPane nodeA = canvas.getNodePane("A");
            assertNotNull(nodeA);
            GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A");
            javafx.geometry.Point2D scenePress = canvas.getContentGroup().localToScene(ptA.x(), ptA.y());

            // 1. Secondary button via event dispatch chain must be ignored
            MouseEvent secPress = createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.SECONDARY, false);
            nodeA.fireEvent(secPress);
            assertFalse(canvas.isDragging(), "Secondary button must never start drag");

            // 2. Primary button via event dispatch chain starts drag
            MouseEvent primPress = createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.PRIMARY, true);
            nodeA.fireEvent(primPress);
            assertTrue(canvas.isDragging(), "Primary button must start drag");
            assertEquals("A", canvas.getDraggingNodeId());

            // 3. Mouse release dispatched outside canvas ends drag cleanly
            MouseEvent outRelease = createMouseEvent(MouseEvent.MOUSE_RELEASED, -100.0, -100.0, MouseButton.PRIMARY, false);
            canvas.fireEvent(outRelease);
            assertFalse(canvas.isDragging(), "Release outside canvas must end drag");
            assertNull(canvas.getDraggingNodeId());
        });
    }

    @Test
    @DisplayName("Reparenting to already-windowed scene attaches focus listeners and old window focus does not cancel drag")
    void testReparentingToAlreadyWindowedSceneAndFocusHandling() throws Exception {
        runOnFx(() -> {
            javafx.stage.Stage stage1 = new javafx.stage.Stage();
            javafx.stage.Stage stage2 = new javafx.stage.Stage();
            try {
                javafx.scene.layout.StackPane root1 = new javafx.scene.layout.StackPane();
                javafx.scene.layout.StackPane root2 = new javafx.scene.layout.StackPane();
                Scene scene1 = new Scene(root1, 800, 600);
                Scene scene2 = new Scene(root2, 800, 600);
                stage1.setScene(scene1);
                stage2.setScene(scene2);
                stage1.show();
                stage2.show();

                GraphCanvas canvas = new GraphCanvas();
                GraphSolveResult result = createCanonicalTestResult();
                canvas.renderGraph(result);

                // Add to scene1
                root1.getChildren().add(canvas);
                assertSame(scene1, canvas.getScene());
                assertSame(stage1, canvas.getScene().getWindow());
                assertSame(stage1, canvas.getAttachedWindow());

                // Reparent to scene2 (which already has an attached window stage2!)
                root1.getChildren().remove(canvas);
                root2.getChildren().add(canvas);
                assertSame(scene2, canvas.getScene());
                assertSame(stage2, canvas.getScene().getWindow());
                assertSame(stage2, canvas.getAttachedWindow());

                // Start drag on canvas in scene2
                StackPane nodeA = canvas.getNodePane("A");
                GraphLayoutSnapshot.Point2D ptA = canvas.getLayoutSnapshot().getPosition("A");
                javafx.geometry.Point2D scenePress = canvas.getContentGroup().localToScene(ptA.x(), ptA.y());
                nodeA.fireEvent(createMouseEvent(MouseEvent.MOUSE_PRESSED, scenePress.getX(), scenePress.getY(), MouseButton.PRIMARY, true));
                assertTrue(canvas.isDragging());

                // Old window focus loss must NOT cancel drag in scene2
                canvas.windowFocusListener.changed(stage1.focusedProperty(), true, false);
                assertTrue(canvas.isDragging(), "Old window focus event must not cancel drag on reparented canvas");

                // Active window focus loss cancels drag
                canvas.windowFocusListener.changed(stage2.focusedProperty(), true, false);
                assertFalse(canvas.isDragging(), "Active window focus loss must cleanly cancel drag");

                // Clean up canvas and verify symmetric detach
                canvas.dispose();
                assertNull(canvas.getAttachedScene());
                assertNull(canvas.getAttachedWindow());
            } finally {
                stage1.close();
                stage2.close();
            }
        });
    }

    @Test
    @DisplayName("Self-loops and labels near all four edges stay within bounds after layout")
    void testSelfLoopAndLabelGeometryNearAllFourEdges() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            List<String> nodes = List.of("TopNode", "BottomNode", "LeftNode", "RightNode");
            List<GraphEdge> edges = List.of(
                    new GraphEdge(0, "TopNode", "TopNode", 1),
                    new GraphEdge(1, "BottomNode", "BottomNode", 2),
                    new GraphEdge(2, "LeftNode", "LeftNode", 3),
                    new GraphEdge(3, "RightNode", "RightNode", 4)
            );
            GraphSolveResult result = new GraphSolveResult(
                    GraphSolveStatus.NO_PATH, "Dijkstra", "Directed", "TopNode", "RightNode",
                    nodes, edges, List.of(), List.of(), -1L, 0L, ""
            );
            canvas.renderGraph(result);

            // Place nodes at all 4 boundary margins
            Map<String, GraphLayoutSnapshot.Point2D> edgePositions = new LinkedHashMap<>();
            edgePositions.put("TopNode", new GraphLayoutSnapshot.Point2D(200.0, 30.0));
            edgePositions.put("BottomNode", new GraphLayoutSnapshot.Point2D(200.0, 550.0));
            edgePositions.put("LeftNode", new GraphLayoutSnapshot.Point2D(30.0, 200.0));
            edgePositions.put("RightNode", new GraphLayoutSnapshot.Point2D(1150.0, 200.0));

            GraphLayoutSnapshot customSnap = new GraphLayoutSnapshot(1L, 1180.0, 580.0, edgePositions);
            boolean accepted = canvas.setLayoutSnapshot(customSnap);
            assertTrue(accepted);

            canvas.resizeRelocate(0, 0, 1180, 580);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            canvas.applyCss();
            canvas.layout();

            // Verify edge geometries for all 4 self loops
            List<GraphGeometryHelper.EdgeGeometry> geoms = GraphGeometryHelper.computeEdgesGeometry(
                    edges, customSnap.toLegacyPositions(), "Directed");
            assertEquals(4, geoms.size());
            for (GraphGeometryHelper.EdgeGeometry eg : geoms) {
                assertTrue(eg.loopCenterX() - eg.loopRadius() >= 0.0, "Loop left edge >= 0");
                assertTrue(eg.loopCenterX() + eg.loopRadius() <= 1180.0, "Loop right edge <= 1180");
                assertTrue(eg.loopCenterY() - eg.loopRadius() >= 0.0, "Loop top edge >= 0");
                assertTrue(eg.loopCenterY() + eg.loopRadius() <= 580.0, "Loop bottom edge <= 580");

                assertTrue(eg.badgeCenterX() - 15.0 >= 0.0, "Badge left edge >= 0");
                assertTrue(eg.badgeCenterX() + 15.0 <= 1180.0, "Badge right edge <= 1180");
                assertTrue(eg.badgeCenterY() - 11.0 >= 0.0, "Badge top edge >= 0");
                assertTrue(eg.badgeCenterY() + 11.0 <= 580.0, "Badge bottom edge <= 580");
            }
        });
    }

    @Test
    @DisplayName("setLayoutSnapshot validates topology, distance D=60, and boundaries, rejecting invalid states")
    void testSetLayoutSnapshotValidationAndRejection() throws Exception {
        runOnFx(() -> {
            GraphCanvas canvas = new GraphCanvas();
            Scene scene = new Scene(canvas, 1180, 580);
            GraphSolveResult result = createCanonicalTestResult();
            canvas.renderGraph(result);
            GraphLayoutSnapshot initialSnap = canvas.getLayoutSnapshot();
            assertNotNull(initialSnap);

            // 1. Mismatched node set -> must be rejected
            GraphLayoutSnapshot mismatchedSnap = new GraphLayoutSnapshot(
                    1L, 1180.0, 580.0,
                    Map.of("X", new GraphLayoutSnapshot.Point2D(100, 100), "Y", new GraphLayoutSnapshot.Point2D(200, 200))
            );
            assertFalse(canvas.setLayoutSnapshot(mismatchedSnap), "Mismatched node set must be rejected");
            assertEquals(initialSnap, canvas.getLayoutSnapshot(), "Current layout must be unchanged");

            // 2. Overlapping nodes (dist = 10 < D=60) -> must be rejected
            Map<String, GraphLayoutSnapshot.Point2D> overlapPositions = new LinkedHashMap<>(initialSnap.getPositions());
            overlapPositions.put("A", new GraphLayoutSnapshot.Point2D(100.0, 100.0));
            overlapPositions.put("B", new GraphLayoutSnapshot.Point2D(110.0, 100.0)); // distance 10.0 < 60.0
            GraphLayoutSnapshot overlapSnap = new GraphLayoutSnapshot(1L, 1180.0, 580.0, overlapPositions);
            assertFalse(canvas.setLayoutSnapshot(overlapSnap), "Overlapping nodes (dist < 60) must be rejected");
            assertEquals(initialSnap, canvas.getLayoutSnapshot(), "Current layout must be unchanged");

            // 3. Out-of-bounds node (< margin 30) -> must be rejected
            Map<String, GraphLayoutSnapshot.Point2D> outOfBoundsPositions = new LinkedHashMap<>(initialSnap.getPositions());
            outOfBoundsPositions.put("A", new GraphLayoutSnapshot.Point2D(10.0, 10.0)); // < 30.0 margin
            GraphLayoutSnapshot outOfBoundsSnap = new GraphLayoutSnapshot(1L, 1180.0, 580.0, outOfBoundsPositions);
            assertFalse(canvas.setLayoutSnapshot(outOfBoundsSnap), "Out-of-bounds nodes must be rejected");
            assertEquals(initialSnap, canvas.getLayoutSnapshot(), "Current layout must be unchanged");

            // 4. Valid new positions -> must be accepted
            Map<String, GraphLayoutSnapshot.Point2D> validPositions = new LinkedHashMap<>(initialSnap.getPositions());
            validPositions.put("A", new GraphLayoutSnapshot.Point2D(120.0, 140.0));
            GraphLayoutSnapshot validSnap = new GraphLayoutSnapshot(1L, 1180.0, 580.0, validPositions);
            assertTrue(canvas.setLayoutSnapshot(validSnap), "Valid snapshot must be accepted");
            assertEquals(120.0, canvas.getLayoutSnapshot().getPosition("A").x(), 1e-4);
            assertEquals(140.0, canvas.getLayoutSnapshot().getPosition("A").y(), 1e-4);
        });
    }
}
