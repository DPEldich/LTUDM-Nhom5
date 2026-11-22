package com.algorithmstudio.controller;

import com.algorithmstudio.component.GraphCanvas;
import com.algorithmstudio.component.GraphGeometryHelper;
import com.algorithmstudio.component.GraphLayoutSnapshot;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.graph.GraphEdge;
import com.algorithmstudio.service.graph.GraphSolveResult;
import com.algorithmstudio.service.graph.GraphSolveStatus;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused JavaFX JUnit tests for GraphController lifecycle and data revision (MN-02):
 * - Default reset increments data revision and resets layout to canonical
 * - Reanalysis with same data preserves custom coordinates
 * - Algorithm or mode change preserves custom coordinates
 * - Load dataset increments revision and renders new topology
 * - Stale async callbacks cannot overwrite new revision or layout
 * - Commit advanced input updates canvas even before solve (run=false)
 * - Node drag retains data revision via applyMove
 */
class GraphControllerLifecycleTest {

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

    private static GraphController createLoadedController(AlgorithmClient client) throws Exception {
        CompletableFuture<GraphController> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                GraphController controller = new GraphController();
                controller.setValidationServiceForTesting(request -> List.of());
                controller.setAlgorithmClientForTesting(client != null ? client : new AlgorithmClient() {
                    public GraphResponse solveShortestPath(GraphRequest request) {
                        return new GraphResponse(
                                request.getAlgorithm(),
                                request.getNodes(),
                                request.getEdges(),
                                request.getSource(),
                                request.getDestination(),
                                List.of("A", "B", "L"),
                                10
                        );
                    }
                    public CpuResponse scheduleCpu(CpuRequest request) {
                        throw new UnsupportedOperationException();
                    }
                });
                FXMLLoader loader = new FXMLLoader(GraphControllerLifecycleTest.class.getResource("/com/algorithmstudio/view/graph.fxml"));
                loader.setControllerFactory(type -> controller);
                javafx.scene.Parent root = loader.load();
                new Scene(root, 1180, 580);
                future.complete(controller);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        return future.get(5, TimeUnit.SECONDS);
    }

    @Test
    void testCanvasEndpointsSynchronizeWithFields() throws Exception {
        GraphController controller = createLoadedController(null);
        try {
            runOnFx(() -> {
                controller.cancelPendingTasks();
                GraphCanvas canvas = controller.getGraphCanvas();
                var layout = canvas.getLayoutSnapshot();
                javafx.scene.Node node = canvas.lookup(".graph-node-source");
                node.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED,
                        0, 0, 0, 0, MouseButton.SECONDARY, 2,
                        false, false, false, false, false, false, false,
                        false, false, true, null));
                assertEquals("A", controller.getDestinationNode().getText());
                assertTrue(node.getStyleClass().contains("graph-node-destination"));
                controller.getSourceNode().setText("C");
                assertEquals("C", canvas.getLastResult().source());
                assertEquals("A", canvas.getLastResult().destination());
                assertSame(layout, canvas.getLayoutSnapshot());
                assertTrue(canvas.getLastResult().path().isEmpty());
                assertEquals("Chưa phân tích", controller.getResultPath().getText());
            });
        } finally {
            runOnFx(controller::dispose);
        }
    }

    @Test
    @DisplayName("Default reset increments dataRevision and restores canonical layout")
    void testDefaultResetIncrementsRevisionAndResetsLayout() throws Exception {
        GraphController controller = createLoadedController(null);
        try {
            runOnFx(() -> {
                GraphCanvas canvas = controller.getGraphCanvas();
                assertNotNull(canvas);
                long initialRev = controller.getDataRevision();
                GraphLayoutSnapshot.Point2D initialA = canvas.getLayoutSnapshot().getPosition("A");
                assertNotNull(initialA);

                // Move node A to (150, 150)
                canvas.setLayoutSnapshot(canvas.getLayoutSnapshot().withMovedNode("A", 150.0, 150.0, initialRev));
                assertEquals(150.0, canvas.getLayoutSnapshot().getPosition("A").x(), 1e-4);

                // Trigger reset
                controller.triggerReset();

                long afterResetRev = controller.getDataRevision();
                assertTrue(afterResetRev > initialRev, "dataRevision must increment on default reset");

                GraphLayoutSnapshot.Point2D resetA = canvas.getLayoutSnapshot().getPosition("A");
                assertNotNull(resetA);
                assertEquals(initialA.x(), resetA.x(), 1e-4, "Node A must reset to canonical position");
                assertEquals(initialA.y(), resetA.y(), 1e-4, "Node A must reset to canonical position");
            });
        } finally {
            runOnFx(controller::dispose);
        }
    }

    @Test
    @DisplayName("Reanalysis with same data retains custom dragged coordinates")
    void testReanalysisWithSameDataPreservesCoordinates() throws Exception {
        CountDownLatch solveLatch = new CountDownLatch(1);
        AlgorithmClient client = new AlgorithmClient() {
            public GraphResponse solveShortestPath(GraphRequest request) {
                solveLatch.countDown();
                return new GraphResponse(
                        request.getAlgorithm(),
                        request.getNodes(),
                        request.getEdges(),
                        request.getSource(),
                        request.getDestination(),
                        List.of("A", "C", "L"),
                        5
                );
            }
            public CpuResponse scheduleCpu(CpuRequest request) { throw new UnsupportedOperationException(); }
        };

        GraphController controller = createLoadedController(client);
        try {
            runOnFx(() -> {
                GraphCanvas canvas = controller.getGraphCanvas();
                long rev = controller.getDataRevision();
                // Move node A to custom position
                canvas.setLayoutSnapshot(canvas.getLayoutSnapshot().withMovedNode("A", 160.0, 180.0, rev));
                assertEquals(160.0, canvas.getLayoutSnapshot().getPosition("A").x(), 1e-4);

                // Trigger run (reanalysis)
                controller.triggerRun();
            });

            assertTrue(solveLatch.await(3, TimeUnit.SECONDS));
            Thread.sleep(150); // allow Platform.runLater to finish

            runOnFx(() -> {
                GraphCanvas canvas = controller.getGraphCanvas();
                GraphLayoutSnapshot.Point2D posA = canvas.getLayoutSnapshot().getPosition("A");
                assertEquals(160.0, posA.x(), 1e-4, "Custom coordinates must be retained after reanalysis");
                assertEquals(180.0, posA.y(), 1e-4, "Custom coordinates must be retained after reanalysis");
            });
        } finally {
            runOnFx(controller::dispose);
        }
    }

    @Test
    @DisplayName("Mode change or algorithm change retains custom coordinates")
    void testModeOrAlgorithmChangePreservesCoordinates() throws Exception {
        CountDownLatch solveLatch = new CountDownLatch(1);
        AlgorithmClient client = new AlgorithmClient() {
            public GraphResponse solveShortestPath(GraphRequest request) {
                solveLatch.countDown();
                return new GraphResponse(
                        request.getAlgorithm(),
                        request.getNodes(),
                        request.getEdges(),
                        request.getSource(),
                        request.getDestination(),
                        List.of("A", "L"),
                        3
                );
            }
            public CpuResponse scheduleCpu(CpuRequest request) { throw new UnsupportedOperationException(); }
        };

        GraphController controller = createLoadedController(client);
        try {
            runOnFx(() -> {
                GraphCanvas canvas = controller.getGraphCanvas();
                long rev = controller.getDataRevision();
                // Move node A to custom position
                canvas.setLayoutSnapshot(canvas.getLayoutSnapshot().withMovedNode("A", 175.0, 195.0, rev));
                controller.setSelectedAlgorithm("A*");

                controller.triggerRun();
            });

            assertTrue(solveLatch.await(3, TimeUnit.SECONDS));
            Thread.sleep(150);

            runOnFx(() -> {
                GraphCanvas canvas = controller.getGraphCanvas();
                GraphLayoutSnapshot.Point2D posA = canvas.getLayoutSnapshot().getPosition("A");
                assertEquals(175.0, posA.x(), 1e-4, "Algorithm change must retain node coordinates");
                assertEquals(195.0, posA.y(), 1e-4, "Algorithm change must retain node coordinates");
            });
        } finally {
            runOnFx(controller::dispose);
        }
    }

    @Test
    @DisplayName("Loading a new dataset increments revision and renders new topology")
    void testLoadDatasetIncrementsRevisionAndRendersTopology() throws Exception {
        GraphController controller = createLoadedController(null);
        try {
            runOnFx(() -> {
                long initialRev = controller.getDataRevision();
                String data = """
                        {
                          "nodes": ["X1", "X2", "X3"],
                          "edges": [["X1","X2",10], ["X2","X3",20]],
                          "source": "X1",
                          "destination": "X3",
                          "algorithm": "Dijkstra",
                          "mode": "Undirected"
                        }
                        """;
                com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto summary =
                        new com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto("id1", null, "demouser", false, "GRAPH", "Test", "Desc", "PUBLIC", 1, 0, "now", "now");
                DatasetDetailDto dto = new DatasetDetailDto(summary, data, Map.of("algorithm", "Dijkstra", "mode", "Undirected"));
                controller.loadDataset(dto);

                long newRev = controller.getDataRevision();
                assertTrue(newRev > initialRev, "Loading dataset must increment dataRevision");

                GraphCanvas canvas = controller.getGraphCanvas();
                assertNotNull(canvas.getLayoutSnapshot());
                assertEquals(3, canvas.getLayoutSnapshot().getNodeCount());
                assertTrue(canvas.getLayoutSnapshot().containsNode("X1"));
                assertTrue(canvas.getLayoutSnapshot().containsNode("X2"));
                assertTrue(canvas.getLayoutSnapshot().containsNode("X3"));
                assertFalse(canvas.getLayoutSnapshot().containsNode("A"));
            });
        } finally {
            runOnFx(controller::dispose);
        }
    }

    @Test
    @DisplayName("Stale async callback cannot overwrite new data or layout")
    void testStaleAsyncCallbackCannotOverwriteNewRevision() throws Exception {
        CountDownLatch solveStarted = new CountDownLatch(1);
        CountDownLatch allowSolveToComplete = new CountDownLatch(1);

        AlgorithmClient slowClient = new AlgorithmClient() {
            public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
                solveStarted.countDown();
                allowSolveToComplete.await(5, TimeUnit.SECONDS);
                // Return result for old graph
                return new GraphResponse("Dijkstra", List.of(), List.of(), "A", "L", List.of("A", "STALE"), 999);
            }
            public CpuResponse scheduleCpu(CpuRequest request) { throw new UnsupportedOperationException(); }
        };

        GraphController controller = createLoadedController(slowClient);
        try {
            // 1. Start slow calculation
            runOnFx(controller::triggerRun);
            assertTrue(solveStarted.await(3, TimeUnit.SECONDS));

            // 2. While calculation is pending, load a new dataset (which increments dataRevision)
            runOnFx(() -> {
                String data = """
                        {
                          "nodes": ["NEW1", "NEW2"],
                          "edges": [["NEW1","NEW2",5]],
                          "source": "NEW1",
                          "destination": "NEW2",
                          "algorithm": "Dijkstra",
                          "mode": "Undirected"
                        }
                        """;
                com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto summary =
                        new com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto("id2", null, "demouser", false, "GRAPH", "Test2", "Desc2", "PUBLIC", 1, 0, "now", "now");
                DatasetDetailDto dto = new DatasetDetailDto(summary, data, Map.of("algorithm", "Dijkstra", "mode", "Undirected"));
                controller.loadDataset(dto);
            });

            // 3. Allow slow calculation to deliver
            allowSolveToComplete.countDown();
            Thread.sleep(200);

            // 4. Verify stale result was discarded and did not overwrite NEW1, NEW2
            runOnFx(() -> {
                GraphCanvas canvas = controller.getGraphCanvas();
                assertTrue(canvas.getLayoutSnapshot().containsNode("NEW1"), "New topology must be preserved");
                assertTrue(canvas.getLayoutSnapshot().containsNode("NEW2"), "New topology must be preserved");
                assertFalse(canvas.getLayoutSnapshot().containsNode("STALE"), "Stale result must be discarded");
                assertEquals("—", controller.getResultCost().getText(), "Cost must not be overwritten by stale result");
            });
        } finally {
            allowSolveToComplete.countDown();
            runOnFx(controller::dispose);
        }
    }

    @Test
    @DisplayName("Dragging node retains dataRevision via revision-preserving applyMove")
    void testDragPreservesDataRevision() throws Exception {
        GraphController controller = createLoadedController(null);
        try {
            runOnFx(() -> {
                long revBefore = controller.getDataRevision();
                GraphCanvas canvas = controller.getGraphCanvas();
                GraphLayoutSnapshot snapshot = canvas.getLayoutSnapshot();
                assertNotNull(snapshot);
                assertEquals(revBefore, snapshot.getRevision());

                // Perform move
                GraphLayoutSnapshot updated = canvas.getLayoutSnapshot().withMovedNode("A", 125.0, 135.0, snapshot.getRevision());
                canvas.setLayoutSnapshot(updated);

                long revAfter = controller.getDataRevision();
                assertEquals(revBefore, revAfter, "dataRevision must remain unchanged during dragging");
                assertEquals(revBefore, canvas.getLayoutSnapshot().getRevision(), "Snapshot revision must remain unchanged");
            });
        } finally {
            runOnFx(controller::dispose);
        }
    }

    @Test
    @DisplayName("Committing input modal updates canvas with new topology even when run=false before solve")
    void testCommitAdvancedInputUpdatesCanvasEvenBeforeSolve() throws Exception {
        GraphController controller = createLoadedController(null);
        try {
            runOnFx(() -> {
                long rev = controller.getDataRevision() + 1;
                GraphRequest customReq = new GraphRequest(
                        "Dijkstra", "Undirected", "P", "Q",
                        List.of("P", "Q", "R"),
                        List.of(new Object[]{"P", "Q", 5}, new Object[]{"Q", "R", 8})
                );
                String canonical = new com.algorithmstudio.service.input.GraphInputParser().canonical(customReq);
                try {
                    var method = GraphController.class.getDeclaredMethod("renderInitialTopology",
                            String.class, String.class, String.class, String.class, String.class, long.class);
                    method.setAccessible(true);
                    method.invoke(controller, canonical, "Dijkstra", "Undirected", "P", "Q", rev);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }

                GraphCanvas canvas = controller.getGraphCanvas();
                GraphLayoutSnapshot snap = canvas.getLayoutSnapshot();
                assertNotNull(snap);
                assertEquals(rev, snap.getRevision());
                assertEquals(3, snap.getNodeCount());
                assertTrue(snap.containsNode("P"));
                assertTrue(snap.containsNode("Q"));
                assertTrue(snap.containsNode("R"));
                assertFalse(snap.containsNode("A"));
            });
        } finally {
            runOnFx(controller::dispose);
        }
    }

    @Test
    @DisplayName("Malformed payload is rejected atomically preserving canonical payload, revision, and snapshot")
    void testMalformedPayloadPreservesValidStateAndSnapshot() throws Exception {
        GraphController controller = createLoadedController(null);
        try {
            runOnFx(() -> {
                controller.setSuppressAlertsForTesting(true);

                String initialPayload = controller.getCanonicalPayload();
                long initialRev = controller.getDataRevision();
                com.algorithmstudio.component.GraphLayoutSnapshot initialSnapshot = controller.getGraphLayoutSnapshot();
                assertNotNull(initialSnapshot, "Initial snapshot must be valid");

                // Load malformed dataset
                String malformedData = "{ this is not valid json }";
                com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto summary =
                        new com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto("badId", null, "demouser", false, "GRAPH", "Bad", "Desc", "PUBLIC", 1, 0, "now", "now");
                DatasetDetailDto badDto = new DatasetDetailDto(summary, malformedData, Map.of());
                controller.loadDataset(badDto);

                long newRev = controller.getDataRevision();
                assertEquals(initialRev, newRev, "dataRevision must NOT increment on rejected malformed dataset");
                assertEquals(initialPayload, controller.getCanonicalPayload(), "Canonical payload must remain identical to initial valid graph");
                assertEquals(initialSnapshot, controller.getGraphLayoutSnapshot(), "Valid snapshot must be preserved on rejected load");

                // Canvas layout must be preserved
                GraphCanvas canvas = controller.getGraphCanvas();
                assertNotNull(canvas.getLayoutSnapshot(), "Canvas layout must be preserved on rejected load");
            });
        } finally {
            runOnFx(controller::dispose);
        }
    }
}
