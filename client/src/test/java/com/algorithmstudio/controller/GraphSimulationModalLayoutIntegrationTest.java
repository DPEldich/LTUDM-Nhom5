package com.algorithmstudio.controller;

import com.algorithmstudio.component.GraphCanvas;
import com.algorithmstudio.component.GraphGeometryHelper;
import com.algorithmstudio.component.GraphLayoutFactory;
import com.algorithmstudio.component.GraphLayoutSnapshot;
import com.algorithmstudio.component.GraphNodeMovePolicy;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.graph.*;
import com.algorithmstudio.service.graph.replay.GraphReplaySession;
import com.algorithmstudio.service.graph.replay.GraphReplayState;
import com.algorithmstudio.service.input.GraphInputParser;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused JUnit integration tests for simulation modal layout synchronization (MN-03):
 * - Actual moved-main -> replay same snapshot
 * - Immutable capture despite later main graph movement
 * - Reopen modal gets latest snapshot after main moves
 * - Frame transitions, reset, and speed changes preserve session layout
 * - Overlapping sessions callback stale guard (early token/epoch cannot overwrite newer layout)
 * - Incompatible snapshot rejected with clear UI error (no silent fallback or partial merge)
 * - Null layout fallback old API usability for direct setReadyState
 * - Stale/absent layout recovery and clear failure paths in GraphController
 */
class GraphSimulationModalLayoutIntegrationTest {

    private static Stage testStage;

    private static final String VALID_PAYLOAD = """
            {
              "nodes": ["A","B","C","D","E","F","G","H","I","J","K","L"],
              "edges": [
                ["A","B",4],["A","C",2],["B","D",5],["B","E",7],
                ["C","E",3],["C","F",6],["D","G",2],["E","G",4],
                ["E","F",2],["F","H",3],["G","I",5],["H","I",1],
                ["H","J",4],["I","J",2],["I","K",6],["J","L",2],
                ["K","L",3],["G","K",4]
              ],
              "source": "A",
              "destination": "L"
            }""";

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    @AfterAll
    static void tearDownFx() throws Exception {
        runOnFx(() -> {
            if (testStage != null) {
                testStage.close();
                testStage = null;
            }
        });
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

    private static GraphSimulationModalController createModalController() throws Exception {
        AtomicReference<GraphSimulationModalController> ref = new AtomicReference<>();
        runOnFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(
                        GraphSimulationModalLayoutIntegrationTest.class.getResource("/com/algorithmstudio/view/graph_simulation_modal.fxml")
                );
                loader.load();
                GraphSimulationModalController ctrl = loader.getController();
                ctrl.setValidationServiceForTesting(req -> Collections.emptyList());
                ref.set(ctrl);
            } catch (Exception ex) {
                throw new RuntimeException("Failed to load modal fxml", ex);
            }
        });
        return ref.get();
    }

    private static GraphTrace createSampleTrace() {
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L");
        List<Object[]> rawEdges = List.of(
                new Object[]{"A", "B", 4},
                new Object[]{"A", "C", 2},
                new Object[]{"B", "D", 5},
                new Object[]{"B", "E", 7},
                new Object[]{"C", "E", 3}
        );
        GraphRequest req = new GraphRequest("Dijkstra", "Undirected", "A", "L", nodes, rawEdges);
        return new GraphShortestPathEngine().solveWithTrace(req, GraphTraceOptions.defaults());
    }

    @Test
    @DisplayName("MN-03: Actual moved-main canvas coordinates passed to replay modal identically")
    void testActualMovedMainToReplaySameSnapshot() throws Exception {
        GraphSimulationModalController modal = createModalController();
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L");
        GraphLayoutSnapshot initial = GraphLayoutFactory.createInitialLayout(nodes, 1L);

        // Move node C to (300.0, 200.0)
        GraphLayoutSnapshot movedMain = GraphNodeMovePolicy.applyMove(initial, "C", 300.0, 200.0, 1L);

        runOnFx(() -> {
            GraphSimulationSnapshot simSnapshot = new GraphSimulationSnapshot(
                    "{\"nodes\":[\"A\",\"B\",\"C\",\"D\",\"E\",\"F\",\"G\",\"H\",\"I\",\"J\",\"K\",\"L\"],\"edges\":[[\"A\",\"B\",4],[\"A\",\"C\",2]]}",
                    "Dijkstra", "Undirected", "A", "L"
            );

            // Configure fast synchronous trace provider
            modal.setTraceProviderForTesting((req, opts) -> createSampleTrace());

            modal.startSimulation(simSnapshot, movedMain);
        });

        // Wait for Ready state on FX thread
        long deadline = System.currentTimeMillis() + 3000;
        while (modal.getSession() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }

        runOnFx(() -> {
            assertNotNull(modal.getSession(), "Modal session must be ready");
            assertEquals(movedMain, modal.getCurrentLayout(), "Modal must retain exact moved layout snapshot");
            assertEquals(movedMain, modal.getReplayCanvas().getLayoutSnapshot(), "Replay canvas layout matches");

            StackPane paneC = modal.getReplayCanvas().getNodePanes().get("C");
            assertNotNull(paneC);
            assertEquals(300.0 - GraphGeometryHelper.NODE_RADIUS, paneC.getLayoutX(), 1e-6);
            assertEquals(200.0 - GraphGeometryHelper.NODE_RADIUS, paneC.getLayoutY(), 1e-6);

            modal.dispose();
        });
    }

    @Test
    @DisplayName("MN-03: Immutable capture: subsequent moves on main graph do not mutate running replay")
    void testImmutableCaptureDespiteLaterMainMove() throws Exception {
        GraphSimulationModalController modal = createModalController();
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L");
        GraphLayoutSnapshot initial = GraphLayoutFactory.createInitialLayout(nodes, 1L);
        GraphLayoutSnapshot snapshot1 = GraphNodeMovePolicy.applyMove(initial, "B", 350.0, 220.0, 1L);

        runOnFx(() -> {
            GraphSimulationSnapshot simSnapshot = new GraphSimulationSnapshot(
                    VALID_PAYLOAD, "Dijkstra", "Undirected", "A", "L"
            );
            modal.setTraceProviderForTesting((req, opts) -> createSampleTrace());
            modal.startSimulation(simSnapshot, snapshot1);
        });

        long deadline = System.currentTimeMillis() + 3000;
        while (modal.getSession() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }

        runOnFx(() -> {
            // Main graph moves node B to a different position (450.0, 300.0)
            GraphLayoutSnapshot snapshot2 = GraphNodeMovePolicy.applyMove(snapshot1, "B", 450.0, 300.0, 1L);
            assertNotEquals(snapshot1.getPosition("B"), snapshot2.getPosition("B"));

            // Replay canvas must STILL reflect snapshot1, unaffected by snapshot2
            assertEquals(snapshot1, modal.getCurrentLayout());
            assertEquals(snapshot1, modal.getReplayCanvas().getLayoutSnapshot());

            StackPane paneB = modal.getReplayCanvas().getNodePanes().get("B");
            assertEquals(350.0 - GraphGeometryHelper.NODE_RADIUS, paneB.getLayoutX(), 1e-6);
            assertEquals(220.0 - GraphGeometryHelper.NODE_RADIUS, paneB.getLayoutY(), 1e-6);

            modal.dispose();
        });
    }

    @Test
    @DisplayName("MN-03: Frame transitions, speed changes, and reset preserve session layout and object identities")
    void testFrameTransitionsResetAndSpeedPreserveSessionLayout() throws Exception {
        GraphSimulationModalController modal = createModalController();
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L");
        GraphLayoutSnapshot snapshot = GraphNodeMovePolicy.applyMove(
                GraphLayoutFactory.createInitialLayout(nodes, 1L), "D", 280.0, 320.0, 1L
        );

        runOnFx(() -> {
            GraphSimulationSnapshot simSnapshot = new GraphSimulationSnapshot(
                    VALID_PAYLOAD, "Dijkstra", "Undirected", "A", "L"
            );
            modal.setTraceProviderForTesting((req, opts) -> createSampleTrace());
            modal.startSimulation(simSnapshot, snapshot);
        });

        long deadline = System.currentTimeMillis() + 3000;
        while (modal.getSession() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }

        runOnFx(() -> {
            StackPane nodeD = modal.getReplayCanvas().getNodePanes().get("D");
            assertEquals(snapshot.getPosition("D").x() - GraphGeometryHelper.NODE_RADIUS, nodeD.getLayoutX(), 1e-6);
            assertEquals(snapshot.getPosition("D").y() - GraphGeometryHelper.NODE_RADIUS, nodeD.getLayoutY(), 1e-6);

            // Step next (Frame 1)
            modal.getBtnNext().fire();
            assertEquals(1, modal.getSession().getCurrentFrameIndex());
            assertEquals(snapshot, modal.getCurrentLayout());
            assertSame(nodeD, modal.getReplayCanvas().getNodePanes().get("D"), "Node identity preserved on step");

            // Change speed to 2.0x
            modal.getCmbSpeed().setValue("2.0×");
            modal.getCmbSpeed().getOnAction().handle(null);
            assertEquals(2.0, modal.getSession().getSpeedMultiplier(), 1e-6);

            // Reset step
            modal.getBtnReset().fire();
            assertEquals(0, modal.getSession().getCurrentFrameIndex());
            assertEquals(snapshot, modal.getCurrentLayout());
            assertSame(nodeD, modal.getReplayCanvas().getNodePanes().get("D"), "Node identity preserved on reset");
            assertEquals(2.0, modal.getSession().getSpeedMultiplier(), 1e-6, "Speed preserved across reset");

            modal.dispose();
        });
    }

    @Test
    @DisplayName("MN-03: Overlapping sessions callback stale guard prevents stale worker from overwriting newer session")
    void testOverlappingSessionsCallbackStaleGuard() throws Exception {
        GraphSimulationModalController modal = createModalController();
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L");
        GraphLayoutSnapshot layout1 = GraphLayoutFactory.createInitialLayout(nodes, 1L);
        GraphLayoutSnapshot layout2 = GraphNodeMovePolicy.applyMove(layout1, "A", 180.0, 180.0, 1L);

        CountDownLatch slowProviderStarted = new CountDownLatch(1);
        CountDownLatch releaseSlowProvider = new CountDownLatch(1);

        runOnFx(() -> {
            // First simulation with slow provider
            modal.setTraceProviderForTesting((req, opts) -> {
                slowProviderStarted.countDown();
                try {
                    releaseSlowProvider.await(3, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {}
                return createSampleTrace();
            });

            modal.startSimulation(new GraphSimulationSnapshot(VALID_PAYLOAD, "Dijkstra", "Undirected", "A", "L"), layout1);
        });

        assertTrue(slowProviderStarted.await(2, TimeUnit.SECONDS), "Slow worker 1 started");

        // Immediately launch second simulation with layout 2 and fast provider
        runOnFx(() -> {
            modal.setTraceProviderForTesting((req, opts) -> createSampleTrace());
            modal.startSimulation(new GraphSimulationSnapshot(VALID_PAYLOAD, "Dijkstra", "Undirected", "A", "L"), layout2);
        });

        // Release slow provider 1 so its delayed callback fires
        releaseSlowProvider.countDown();

        long deadline = System.currentTimeMillis() + 3000;
        while (modal.getSession() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }

        runOnFx(() -> {
            // Session 2 must be active with layout2, never overwritten by delayed session 1
            assertNotNull(modal.getSession());
            assertEquals(layout2, modal.getCurrentLayout(), "Session 2 layout must win over stale callback 1");
            assertEquals(layout2, modal.getReplayCanvas().getLayoutSnapshot());

            modal.dispose();
        });
    }

    @Test
    @DisplayName("MN-03: Incompatible snapshot rejected with clear UI error instead of silent merge or reset")
    void testIncompatibleSnapshotRejectedWithClearError() throws Exception {
        GraphSimulationModalController modal = createModalController();

        // 1. Snapshot with mismatched vertex set (only A and B, trace has 12 vertices)
        GraphLayoutSnapshot mismatchedLayout = new GraphLayoutSnapshot(
                1L, 1180, 580, Map.of(
                "A", new GraphLayoutSnapshot.Point2D(100, 100),
                "B", new GraphLayoutSnapshot.Point2D(200, 200)
        )
        );

        runOnFx(() -> {
            modal.setTraceProviderForTesting((req, opts) -> createSampleTrace());
            modal.startSimulation(new GraphSimulationSnapshot(VALID_PAYLOAD, "Dijkstra", "Undirected", "A", "L"), mismatchedLayout);
        });

        long deadline = System.currentTimeMillis() + 3000;
        while (modal.getErrorView() != null && !modal.getErrorView().isVisible() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }

        runOnFx(() -> {
            assertTrue(modal.getErrorView().isVisible(), "Error view must be displayed for mismatched layout");
            assertFalse(modal.getReadyScrollPane().isVisible(), "Ready view must not be shown");
            assertNull(modal.getSession(), "Session must not be initialized");
            assertTrue(modal.getBtnPlayPause().isDisabled(), "Footer controls disabled");
            assertTrue(modal.getLblErrorMessage().getText().contains("không tương thích")
                    || modal.getLblErrorMessage().getText().contains("không khớp"),
                    "Error message must clearly explain incompatibility: " + modal.getLblErrorMessage().getText());

            modal.dispose();
        });
    }

    @Test
    @DisplayName("MN-03: Geometrically invalid snapshot (overlapping vertices) rejected with clear UI error")
    void testGeometricallyInvalidSnapshotRejected() throws Exception {
        GraphSimulationModalController modal = createModalController();
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L");
        GraphLayoutSnapshot valid = GraphLayoutFactory.createInitialLayout(nodes, 1L);

        // Intentionally create overlapping vertices: A at (100, 100) and B at (105, 100) -> dist = 5 < D=60
        Map<String, GraphLayoutSnapshot.Point2D> overlapping = new LinkedHashMap<>(valid.getPositions());
        overlapping.put("A", new GraphLayoutSnapshot.Point2D(100.0, 100.0));
        overlapping.put("B", new GraphLayoutSnapshot.Point2D(105.0, 100.0));
        GraphLayoutSnapshot invalidLayout = new GraphLayoutSnapshot(1L, 1180, 580, overlapping);

        runOnFx(() -> {
            modal.setTraceProviderForTesting((req, opts) -> createSampleTrace());
            modal.startSimulation(new GraphSimulationSnapshot(VALID_PAYLOAD, "Dijkstra", "Undirected", "A", "L"), invalidLayout);
        });

        long deadline = System.currentTimeMillis() + 3000;
        while (modal.getErrorView() != null && !modal.getErrorView().isVisible() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }

        runOnFx(() -> {
            assertTrue(modal.getErrorView().isVisible(), "Error view must be shown for invalid distances");
            assertNull(modal.getSession());
            assertTrue(modal.getLblErrorMessage().getText().contains("không hợp lệ")
                    || modal.getLblErrorMessage().getText().contains("khoảng cách"),
                    "Error message must report geometric invalidity: " + modal.getLblErrorMessage().getText());

            modal.dispose();
        });
    }

    @Test
    @DisplayName("MN-03: Old API with null layout fallback usable for existing tests")
    void testNullLayoutOldApiFallbackUsableForDirectSetReadyState() throws Exception {
        GraphSimulationModalController modal = createModalController();
        GraphTrace trace = createSampleTrace();
        GraphSimulationSnapshot simSnapshot = new GraphSimulationSnapshot(VALID_PAYLOAD, "Dijkstra", "Undirected", "A", "L");

        runOnFx(() -> {
            // Direct call to old API setReadyState(snapshot, trace)
            modal.setReadyState(simSnapshot, trace);

            assertNotNull(modal.getSession(), "Session ready via old API");
            assertNotNull(modal.getCurrentLayout(), "Fallback layout created");
            assertEquals(12, modal.getCurrentLayout().getNodeCount());
            assertTrue(modal.getReadyScrollPane().isVisible());
            assertEquals(0, modal.getSession().getCurrentFrameIndex());

            modal.dispose();
        });
    }

    @Test
    @DisplayName("MN-03: GraphController ensures compatible topology client-side if layout is stale/absent at launch")
    void testGraphControllerEnsuresCompatibleTopologyAtLaunch() throws Exception {
        runOnFx(() -> {
            GraphController graphController = new GraphController();
            GraphCanvas canvas = new GraphCanvas();
            graphController.setGraphCanvasForTesting(canvas);

            // Mock MainController to capture the startSimulation call
            AtomicReference<GraphSimulationSnapshot> capturedSnapshot = new AtomicReference<>();
            AtomicReference<GraphLayoutSnapshot> capturedLayout = new AtomicReference<>();

            MainController mockMain = new MainController() {
                @Override
                public GraphSimulationModalController openGraphSimulationModal(javafx.scene.Node triggerNode) {
                    try {
                        GraphSimulationModalController ctrl = createModalController();
                        return new GraphSimulationModalController() {
                            @Override
                            public void startSimulation(GraphSimulationSnapshot snap, GraphLayoutSnapshot layout) {
                                capturedSnapshot.set(snap);
                                capturedLayout.set(layout);
                            }
                        };
                    } catch (Exception e) {
                        return null;
                    }
                }
            };
            graphController.setMainController(mockMain);

            // Trigger open simulation when canvas initially has no layout
            graphController.triggerOpenSimulation();

            assertNotNull(capturedSnapshot.get(), "Snapshot must be captured");
            assertNotNull(capturedLayout.get(), "Layout must be ensured before launch");
            assertEquals(12, capturedLayout.get().getNodeCount());
            assertTrue(capturedLayout.get().containsNode("A"));
            assertTrue(capturedLayout.get().containsNode("L"));
        });
    }
}
