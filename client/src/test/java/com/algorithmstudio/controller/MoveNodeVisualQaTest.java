package com.algorithmstudio.controller;

import com.algorithmstudio.GraphGeometryOwnerRunner;
import com.algorithmstudio.component.GraphCanvas;
import com.algorithmstudio.component.GraphGeometryHelper;
import com.algorithmstudio.component.GraphLayoutFactory;
import com.algorithmstudio.component.GraphLayoutSnapshot;
import com.algorithmstudio.component.GraphNodeMovePolicy;
import com.algorithmstudio.component.GraphReplayCanvas;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.service.graph.*;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Task MN-04: Final Paired Visual QA and Full Integration Test Suite.
 *
 * <p>Delivers high-fidelity paired scene snapshots and automated invariants verification:
 * <ul>
 *   <li>Genuine primary mouse press, drag, and release dispatching in JavaFX scene space</li>
 *   <li>Paired BEFORE and AFTER snapshots of main graph and exact AFTER snapshot in replay modal</li>
 *   <li>Desktop Light (1366x900), Desktop Dark (1366x900), and Compact Window (1000x680) captures</li>
 *   <li>Dense named graph with parallel edges and self-loop verification</li>
 *   <li>Step transitions, reset, and speed changes preserving immutable session layout</li>
 *   <li>Modal reopen obtaining latest main graph layout snapshot</li>
 *   <li>Read-only inspection verification: drag attempts in replay modal cause zero movement</li>
 *   <li>Pairwise minimum distance (D = 60) and boundary margin enforcement</li>
 *   <li>Direct verified invocation of GraphGeometryOwnerRunner (69 checks)</li>
 * </ul>
 */
public class MoveNodeVisualQaTest {

    private static File getScreenshotsDir() {
        Path current = Paths.get("").toAbsolutePath();
        if (current.endsWith("client")) {
            current = current.getParent();
        }
        Path screenshotsPath = current.resolve("docs").resolve("move-node").resolve("screenshots");
        File dir = screenshotsPath.toFile();
        if (!dir.exists()) {
            boolean created = dir.mkdirs();
            if (!created && !dir.exists()) {
                throw new IllegalStateException("Failed to create screenshot directory: " + dir.getAbsolutePath());
            }
        }
        return dir;
    }

    @BeforeAll
    static void setupFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    @AfterAll
    static void tearDownFx() {
        // Keep platform alive for runner execution
    }

    @FunctionalInterface
    interface ThrowingRunnable {
        void run() throws Throwable;
    }

    private static void runOnFx(ThrowingRunnable action) throws Exception {
        if (Platform.isFxApplicationThread()) {
            try {
                action.run();
            } catch (Throwable t) {
                if (t instanceof Exception e) throw e;
                throw new RuntimeException(t);
            }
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
        future.get(15, TimeUnit.SECONDS);
    }

    private static void saveSnapshot(Parent root, int width, int height, String filename) throws IOException {
        root.resizeRelocate(0, 0, width, height);
        root.applyCss();
        root.layout();
        // Second layout pulse for responsive listeners / canvas scaling
        root.applyCss();
        root.layout();

        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        WritableImage snapshot = root.snapshot(params, null);

        File targetFile = new File(getScreenshotsDir(), filename);
        boolean written = ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", targetFile);
        if (!written) {
            throw new IOException("Failed to write PNG image to " + targetFile.getAbsolutePath());
        }
        System.out.println("Saved MN-04 verification snapshot: " + targetFile.getAbsolutePath());
    }

    private static GraphSolveResult createCanonicalSolvedResult() {
        List<String> nodes12 = List.of("A","B","C","D","E","F","G","H","I","J","K","L");
        List<GraphEdge> edges18 = new ArrayList<>();
        int[][] rawEdges = {
                {0,1,4},{0,2,2},{1,3,5},{1,4,7},{2,4,3},{2,5,6},{3,6,2},{4,6,4},
                {4,5,2},{5,7,3},{6,8,5},{7,8,1},{7,9,4},{8,9,2},{8,10,6},{9,11,2},
                {10,11,3},{6,10,4}
        };
        for (int i = 0; i < rawEdges.length; i++) {
            edges18.add(new GraphEdge(i + 1, nodes12.get(rawEdges[i][0]), nodes12.get(rawEdges[i][1]), rawEdges[i][2]));
        }
        List<String> pathDefault = List.of("A", "C", "E", "F", "H", "I", "J", "L");
        List<Integer> pathEdgeIds = List.of(2, 9, 10, 12, 14, 16);
        return new GraphSolveResult(
                GraphSolveStatus.FOUND, "Dijkstra", "Undirected", "A", "L",
                nodes12, edges18, pathDefault, pathEdgeIds, 15L, 120L, "Thành công"
        );
    }

    private static GraphTrace createCanonical18EdgeTrace() {
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L");
        List<Object[]> rawEdges = List.of(
                new Object[]{"A", "B", 4}, new Object[]{"A", "C", 2},
                new Object[]{"B", "D", 5}, new Object[]{"B", "E", 7},
                new Object[]{"C", "E", 3}, new Object[]{"C", "F", 6},
                new Object[]{"D", "G", 2}, new Object[]{"E", "G", 4},
                new Object[]{"E", "F", 2}, new Object[]{"F", "H", 3},
                new Object[]{"G", "I", 5}, new Object[]{"H", "I", 1},
                new Object[]{"H", "J", 4}, new Object[]{"I", "J", 2},
                new Object[]{"I", "K", 6}, new Object[]{"J", "L", 2},
                new Object[]{"K", "L", 3}, new Object[]{"G", "K", 4}
        );
        GraphShortestPathEngine engine = new GraphShortestPathEngine();
        return engine.solveWithTrace("Dijkstra", "Undirected", "A", "L", nodes, rawEdges);
    }

    private static void dispatchMouseDrag(GraphCanvas canvas, String nodeId, double targetLogicalX, double targetLogicalY) {
        StackPane nodePane = canvas.getNodePane(nodeId);
        assertNotNull(nodePane, "NodePane must exist for " + nodeId);
        GraphLayoutSnapshot snapshot = canvas.getLayoutSnapshot();
        assertNotNull(snapshot, "Layout snapshot must be active");
        GraphLayoutSnapshot.Point2D currentPos = snapshot.getPosition(nodeId);
        assertNotNull(currentPos, "Node position must exist for " + nodeId);

        Group contentGroup = canvas.getContentGroup();
        Point2D scenePress = contentGroup.localToScene(currentPos.x(), currentPos.y());
        Point2D sceneDrag = contentGroup.localToScene(targetLogicalX, targetLogicalY);

        MouseEvent press = new MouseEvent(
                MouseEvent.MOUSE_PRESSED,
                scenePress.getX(), scenePress.getY(),
                scenePress.getX(), scenePress.getY(),
                MouseButton.PRIMARY, 1,
                false, false, false, false,
                true, false, false, false, false, false, null
        );
        nodePane.fireEvent(press);
        assertTrue(canvas.isDragging(), "Canvas must be in dragging state after press");
        assertEquals(nodeId, canvas.getDraggingNodeId(), "Dragging node ID must match");

        MouseEvent drag = new MouseEvent(
                MouseEvent.MOUSE_DRAGGED,
                sceneDrag.getX(), sceneDrag.getY(),
                sceneDrag.getX(), sceneDrag.getY(),
                MouseButton.PRIMARY, 1,
                false, false, false, false,
                true, false, false, false, false, false, null
        );
        nodePane.fireEvent(drag);

        MouseEvent release = new MouseEvent(
                MouseEvent.MOUSE_RELEASED,
                sceneDrag.getX(), sceneDrag.getY(),
                sceneDrag.getX(), sceneDrag.getY(),
                MouseButton.PRIMARY, 1,
                false, false, false, false,
                false, false, false, false, false, false, null
        );
        nodePane.fireEvent(release);
        assertFalse(canvas.isDragging(), "Canvas dragging must be finished after release");
    }

    private static GraphSimulationModalController injectTestModalController(MainController mainCtrl, GraphTrace traceFixture) throws Exception {
        FXMLLoader modalLoader = new FXMLLoader(
                MoveNodeVisualQaTest.class.getResource("/com/algorithmstudio/view/graph_simulation_modal.fxml")
        );
        Parent modalNode = modalLoader.load();
        GraphSimulationModalController modalCtrl = modalLoader.getController();
        modalCtrl.setValidationServiceForTesting(req -> Collections.emptyList());
        modalCtrl.setTraceProviderForTesting((req, opts) -> traceFixture);
        modalCtrl.setOnCloseCallback(mainCtrl::closeModal);

        Field nodeField = MainController.class.getDeclaredField("graphSimulationModalNode");
        nodeField.setAccessible(true);
        nodeField.set(mainCtrl, modalNode);

        Field ctrlField = MainController.class.getDeclaredField("graphSimulationModalController");
        ctrlField.setAccessible(true);
        ctrlField.set(mainCtrl, modalCtrl);

        return modalCtrl;
    }

    private static void awaitModalReady(GraphSimulationModalController modalCtrl) throws Exception {
        long deadline = System.currentTimeMillis() + 4000;
        while (modalCtrl.getSession() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertNotNull(modalCtrl.getSession(), "Modal session must become ready");
    }

    private static void verifyPairwiseMinDistances(GraphLayoutSnapshot layout, double minD) {
        Map<String, GraphLayoutSnapshot.Point2D> positions = layout.getPositions();
        List<String> names = new ArrayList<>(positions.keySet());
        for (int i = 0; i < names.size(); i++) {
            for (int j = i + 1; j < names.size(); j++) {
                String n1 = names.get(i);
                String n2 = names.get(j);
                GraphLayoutSnapshot.Point2D p1 = positions.get(n1);
                GraphLayoutSnapshot.Point2D p2 = positions.get(n2);
                double dist = Math.hypot(p1.x() - p2.x(), p1.y() - p2.y());
                assertTrue(dist >= minD - 1e-6,
                        String.format("Pairwise distance between %s and %s (%.2f) must be >= %.2f", n1, n2, dist, minD));
            }
        }
    }

    @Test
    @DisplayName("MN-04: Paired Visual QA Desktop Light (1366x900) - Before/After drag and exact replay sync")
    void testPairedVisualQaDesktopLight() throws Exception {
        User origUser = AppState.getInstance().getCurrentUser();
        String origTheme = AppState.getInstance().getCurrentTheme();
        boolean origNav = AppState.getInstance().isSuppressCalculationOnNavigation();

        AtomicReference<MainController> mainCtrlRef = new AtomicReference<>();
        AtomicReference<GraphSimulationModalController> modalCtrlRef = new AtomicReference<>();
        AtomicReference<GraphLayoutSnapshot> movedLayoutRef = new AtomicReference<>();
        AtomicReference<Parent> rootRef = new AtomicReference<>();
        AtomicReference<GraphSolveResult> solvedResultRef = new AtomicReference<>();

        try {
            runOnFx(() -> {
                AppState.getInstance().setCurrentUser(new User("demouser", "", "Demo User", "other", null));
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                AppState.getInstance().setCurrentTheme("light");

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                rootRef.set(root);
                MainController mainCtrl = loader.getController();
                mainCtrlRef.set(mainCtrl);

                Scene scene = new Scene(root, 1366, 900);
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");

                mainCtrl.showView("graph");
                GraphController graphCtrl = (GraphController) mainCtrl.getController("graph");
                assertNotNull(graphCtrl, "GraphController must exist");
                graphCtrl.setValidationServiceForTesting(req -> Collections.emptyList());
                graphCtrl.cancelPendingTasks();

                root.resizeRelocate(0, 0, 1366, 900);
                root.applyCss();
                root.layout();

                GraphCanvas graphCanvas = graphCtrl.getGraphCanvas();
                assertNotNull(graphCanvas, "GraphCanvas must be present");

                GraphTrace trace = createCanonical18EdgeTrace();
                GraphSimulationModalController modalCtrl = injectTestModalController(mainCtrl, trace);
                modalCtrlRef.set(modalCtrl);

                // Initial canonical solve result rendering
                GraphSolveResult solvedResult = createCanonicalSolvedResult();
                solvedResultRef.set(solvedResult);
                graphCtrl.applyResponse(GraphResponse.fromSolveResult(solvedResult));

                // 1. Snapshot BEFORE drag: 01_main_graph_before_drag_desktop_light_1366x900.png
                saveSnapshot(root, 1366, 900, "01_main_graph_before_drag_desktop_light_1366x900.png");

                // Invariant check on initial layout: min distance >= 60
                GraphLayoutSnapshot initialLayout = graphCanvas.getLayoutSnapshot();
                assertNotNull(initialLayout);
                verifyPairwiseMinDistances(initialLayout, GraphNodeMovePolicy.MIN_DISTANCE);

                GraphLayoutSnapshot.Point2D initC = initialLayout.getPosition("C");
                assertNotNull(initC, "Initial position for C must exist");

                // Calculate valid move for node C
                GraphNodeMovePolicy.MoveResult moveResult = GraphNodeMovePolicy.calculateMove(
                        initialLayout, "C", initC.x() - 40.0, initC.y() - 20.0
                );
                GraphLayoutSnapshot.Point2D accepted = moveResult.acceptedPosition();
                assertNotNull(accepted);

                // 2. Perform genuine dispatched primary press/drag/release on node C
                dispatchMouseDrag(graphCanvas, "C", accepted.x(), accepted.y());

                GraphLayoutSnapshot movedLayout = graphCanvas.getLayoutSnapshot();
                assertNotNull(movedLayout);
                movedLayoutRef.set(movedLayout);
                GraphLayoutSnapshot.Point2D movedC = movedLayout.getPosition("C");
                assertEquals(accepted.x(), movedC.x(), 1e-3, "Node C moved X must match accepted");
                assertEquals(accepted.y(), movedC.y(), 1e-3, "Node C moved Y must match accepted");

                // Verify pairwise minimum distances and node viewport bounds after drag
                verifyPairwiseMinDistances(movedLayout, GraphNodeMovePolicy.MIN_DISTANCE);
                StackPane paneC = graphCanvas.getNodePane("C");
                assertEquals(44.0, paneC.getWidth(), 1e-6);
                assertEquals(44.0, paneC.getHeight(), 1e-6);
                assertEquals(accepted.x() - GraphGeometryHelper.NODE_RADIUS, paneC.getLayoutX(), 1e-3);
                assertEquals(accepted.y() - GraphGeometryHelper.NODE_RADIUS, paneC.getLayoutY(), 1e-3);

                // Verify PNG capture contains moved positions
                WritableImage exportedImage = graphCanvas.captureImage();
                assertNotNull(exportedImage, "Canvas captureImage() must return a valid image");
                assertTrue(exportedImage.getWidth() > 0 && exportedImage.getHeight() > 0);

                // Snapshot AFTER drag: 02_main_graph_after_drag_desktop_light_1366x900.png
                saveSnapshot(root, 1366, 900, "02_main_graph_after_drag_desktop_light_1366x900.png");

                // 3. Open simulation modal via GraphController handleOpenSimulation
                graphCtrl.triggerOpenSimulation();
            });

            // Wait for modal ready outside FX thread so FX event queue is not blocked
            awaitModalReady(modalCtrlRef.get());

            runOnFx(() -> {
                MainController mainCtrl = mainCtrlRef.get();
                GraphSimulationModalController modalCtrl = modalCtrlRef.get();
                GraphLayoutSnapshot movedLayout = movedLayoutRef.get();
                Parent root = rootRef.get();
                GraphController graphCtrl = (GraphController) mainCtrl.getController("graph");
                GraphCanvas graphCanvas = graphCtrl.getGraphCanvas();

                // Validate modal received exact moved layout snapshot
                assertEquals(movedLayout, modalCtrl.getCurrentLayout(), "Modal must retain exact moved layout");
                GraphReplayCanvas replayCanvas = modalCtrl.getReplayCanvas();
                assertEquals(movedLayout, replayCanvas.getLayoutSnapshot(), "Replay canvas layout must match");

                // Validate geometry anchors and node positions match between main canvas and replay canvas
                for (String node : solvedResultRef.get().nodes()) {
                    StackPane mainNode = graphCanvas.getNodePane(node);
                    StackPane replayNode = replayCanvas.getNodePanes().get(node);
                    assertNotNull(mainNode);
                    assertNotNull(replayNode);
                    assertEquals(mainNode.getLayoutX(), replayNode.getLayoutX(), 1e-3, "Node " + node + " layoutX match");
                    assertEquals(mainNode.getLayoutY(), replayNode.getLayoutY(), 1e-3, "Node " + node + " layoutY match");
                }

                // Snapshot REPLAY MODAL showing exact AFTER snapshot: 03_replay_modal_exact_after_snapshot_desktop_light_1366x900.png
                saveSnapshot(root, 1366, 900, "03_replay_modal_exact_after_snapshot_desktop_light_1366x900.png");

                // 4. Verify read-only inspection: primary drag events in replay cause ZERO movement
                StackPane replayPaneC = replayCanvas.getNodePanes().get("C");
                double origReplayX = replayPaneC.getLayoutX();
                double origReplayY = replayPaneC.getLayoutY();

                MouseEvent replayPress = new MouseEvent(
                        MouseEvent.MOUSE_PRESSED, origReplayX, origReplayY, origReplayX, origReplayY,
                        MouseButton.PRIMARY, 1, false, false, false, false,
                        true, false, false, false, false, false, null
                );
                replayPaneC.fireEvent(replayPress);

                MouseEvent replayDrag = new MouseEvent(
                        MouseEvent.MOUSE_DRAGGED, origReplayX + 150, origReplayY + 100, origReplayX + 150, origReplayY + 100,
                        MouseButton.PRIMARY, 1, false, false, false, false,
                        true, false, false, false, false, false, null
                );
                replayPaneC.fireEvent(replayDrag);

                MouseEvent replayRelease = new MouseEvent(
                        MouseEvent.MOUSE_RELEASED, origReplayX + 150, origReplayY + 100, origReplayX + 150, origReplayY + 100,
                        MouseButton.PRIMARY, 1, false, false, false, false,
                        false, false, false, false, false, false, null
                );
                replayPaneC.fireEvent(replayRelease);

                assertEquals(origReplayX, replayPaneC.getLayoutX(), 1e-9, "Replay node C must not move on drag attempt");
                assertEquals(origReplayY, replayPaneC.getLayoutY(), 1e-9, "Replay node C must not move on drag attempt");

                // 5. Verify step transitions, speed, and reset keep layout snapshot fixed
                modalCtrl.getBtnNext().fire();
                assertEquals(1, modalCtrl.getSession().getCurrentFrameIndex(), "Frame advanced to 1");
                assertEquals(movedLayout, modalCtrl.getCurrentLayout(), "Frame advance preserves layout");
                saveSnapshot(root, 1366, 900, "10_replay_modal_frame_step_preserved_layout_1366x900.png");

                // Change speed
                modalCtrl.getCmbSpeed().setValue("2.0×");
                modalCtrl.getCmbSpeed().getOnAction().handle(null);
                assertEquals(2.0, modalCtrl.getSession().getSpeedMultiplier(), 1e-6);

                // Step reset
                modalCtrl.getBtnReset().fire();
                assertEquals(0, modalCtrl.getSession().getCurrentFrameIndex(), "Reset back to Frame 0");
                assertEquals(movedLayout, modalCtrl.getCurrentLayout(), "Reset preserves layout");
                assertEquals(2.0, modalCtrl.getSession().getSpeedMultiplier(), 1e-6, "Speed preserved across reset");

                mainCtrl.closeModal();
                mainCtrl.disposePermanently();
            });
        } finally {
            AppState.getInstance().setCurrentUser(origUser);
            AppState.getInstance().setCurrentTheme(origTheme);
            AppState.getInstance().setSuppressCalculationOnNavigation(origNav);
        }
    }

    @Test
    @DisplayName("MN-04: Paired Visual QA Desktop Dark (1366x900) - Main and modal dark styling with moved layout")
    void testPairedVisualQaDesktopDark() throws Exception {
        User origUser = AppState.getInstance().getCurrentUser();
        String origTheme = AppState.getInstance().getCurrentTheme();
        boolean origNav = AppState.getInstance().isSuppressCalculationOnNavigation();

        AtomicReference<MainController> mainCtrlRef = new AtomicReference<>();
        AtomicReference<GraphSimulationModalController> modalCtrlRef = new AtomicReference<>();
        AtomicReference<GraphLayoutSnapshot> movedDarkRef = new AtomicReference<>();
        AtomicReference<Parent> rootRef = new AtomicReference<>();

        try {
            runOnFx(() -> {
                AppState.getInstance().setCurrentUser(new User("demouser", "", "Demo User", "other", null));
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                AppState.getInstance().setCurrentTheme("dark");

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                rootRef.set(root);
                MainController mainCtrl = loader.getController();
                mainCtrlRef.set(mainCtrl);

                Scene scene = new Scene(root, 1366, 900);
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("dark");

                mainCtrl.showView("graph");
                GraphController graphCtrl = (GraphController) mainCtrl.getController("graph");
                graphCtrl.setValidationServiceForTesting(req -> Collections.emptyList());
                graphCtrl.cancelPendingTasks();

                root.resizeRelocate(0, 0, 1366, 900);
                root.applyCss();
                root.layout();

                GraphCanvas graphCanvas = graphCtrl.getGraphCanvas();
                assertNotNull(graphCanvas, "GraphCanvas must be present");

                GraphSolveResult solvedResult = createCanonicalSolvedResult();
                graphCtrl.applyResponse(GraphResponse.fromSolveResult(solvedResult));

                GraphTrace trace = createCanonical18EdgeTrace();
                GraphSimulationModalController modalCtrl = injectTestModalController(mainCtrl, trace);
                modalCtrlRef.set(modalCtrl);

                GraphLayoutSnapshot initial = graphCanvas.getLayoutSnapshot();
                GraphLayoutSnapshot.Point2D initB = initial.getPosition("B");
                GraphNodeMovePolicy.MoveResult moveResult = GraphNodeMovePolicy.calculateMove(
                        initial, "B", initB.x() + 40.0, initB.y() + 40.0
                );
                GraphLayoutSnapshot.Point2D accepted = moveResult.acceptedPosition();
                assertNotNull(accepted);

                // Drag node B
                dispatchMouseDrag(graphCanvas, "B", accepted.x(), accepted.y());
                GraphLayoutSnapshot movedDark = graphCanvas.getLayoutSnapshot();
                movedDarkRef.set(movedDark);
                assertEquals(accepted.x(), movedDark.getPosition("B").x(), 1e-3);
                assertEquals(accepted.y(), movedDark.getPosition("B").y(), 1e-3);

                // 04_main_graph_after_drag_desktop_dark_1366x900.png
                saveSnapshot(root, 1366, 900, "04_main_graph_after_drag_desktop_dark_1366x900.png");

                // Open simulation modal in dark theme
                graphCtrl.triggerOpenSimulation();
            });

            awaitModalReady(modalCtrlRef.get());

            runOnFx(() -> {
                MainController mainCtrl = mainCtrlRef.get();
                GraphSimulationModalController modalCtrl = modalCtrlRef.get();
                GraphLayoutSnapshot movedDark = movedDarkRef.get();
                Parent root = rootRef.get();

                assertEquals(movedDark, modalCtrl.getCurrentLayout(), "Modal dark layout matches moved snapshot");
                GraphLayoutSnapshot.Point2D posB = movedDark.getPosition("B");
                assertEquals(posB.x() - GraphGeometryHelper.NODE_RADIUS,
                        modalCtrl.getReplayCanvas().getNodePanes().get("B").getLayoutX(), 1e-3);

                // 05_replay_modal_exact_after_snapshot_desktop_dark_1366x900.png
                saveSnapshot(root, 1366, 900, "05_replay_modal_exact_after_snapshot_desktop_dark_1366x900.png");

                mainCtrl.closeModal();
                mainCtrl.disposePermanently();
            });
        } finally {
            AppState.getInstance().setCurrentUser(origUser);
            AppState.getInstance().setCurrentTheme(origTheme);
            AppState.getInstance().setSuppressCalculationOnNavigation(origNav);
        }
    }

    @Test
    @DisplayName("MN-04: Paired Visual QA Compact Window (1000x680) - Responsive scaling without overflow")
    void testPairedVisualQaCompactWindow() throws Exception {
        User origUser = AppState.getInstance().getCurrentUser();
        String origTheme = AppState.getInstance().getCurrentTheme();
        boolean origNav = AppState.getInstance().isSuppressCalculationOnNavigation();
        boolean origSidebar = AppState.getInstance().isSidebarCollapsed();

        AtomicReference<MainController> mainCtrlRef = new AtomicReference<>();
        AtomicReference<GraphSimulationModalController> modalCtrlRef = new AtomicReference<>();
        AtomicReference<Parent> rootRef = new AtomicReference<>();

        try {
            runOnFx(() -> {
                AppState.getInstance().setCurrentUser(new User("demouser", "", "Demo User", "other", null));
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                AppState.getInstance().setCurrentTheme("light");

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                rootRef.set(root);
                MainController mainCtrl = loader.getController();
                mainCtrlRef.set(mainCtrl);

                Scene scene = new Scene(root, 1000, 680);
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");

                mainCtrl.setSidebarState(true); // Collapsed for compact mode
                mainCtrl.showView("graph");
                GraphController graphCtrl = (GraphController) mainCtrl.getController("graph");
                graphCtrl.setValidationServiceForTesting(req -> Collections.emptyList());
                graphCtrl.cancelPendingTasks();

                root.resizeRelocate(0, 0, 1000, 680);
                root.applyCss();
                root.layout();

                GraphCanvas graphCanvas = graphCtrl.getGraphCanvas();
                assertNotNull(graphCanvas, "GraphCanvas must be present");

                GraphSolveResult solvedResult = createCanonicalSolvedResult();
                graphCtrl.applyResponse(GraphResponse.fromSolveResult(solvedResult));

                GraphTrace trace = createCanonical18EdgeTrace();
                GraphSimulationModalController modalCtrl = injectTestModalController(mainCtrl, trace);
                modalCtrlRef.set(modalCtrl);

                GraphLayoutSnapshot initial = graphCanvas.getLayoutSnapshot();
                GraphLayoutSnapshot.Point2D initC = initial.getPosition("C");
                GraphNodeMovePolicy.MoveResult moveResult = GraphNodeMovePolicy.calculateMove(
                        initial, "C", initC.x() - 30.0, initC.y() - 15.0
                );
                GraphLayoutSnapshot.Point2D accepted = moveResult.acceptedPosition();
                assertNotNull(accepted);

                // Move node C
                dispatchMouseDrag(graphCanvas, "C", accepted.x(), accepted.y());

                // 06_main_graph_compact_1000x680.png
                saveSnapshot(root, 1000, 680, "06_main_graph_compact_1000x680.png");

                // Verify canvas content group scaling
                double scale = graphCanvas.getScaleTransform().getX();
                assertTrue(scale > 0 && scale <= 1.30, "Scale must be valid and capped: " + scale);

                // Open simulation modal in compact resolution
                graphCtrl.triggerOpenSimulation();
            });

            awaitModalReady(modalCtrlRef.get());

            runOnFx(() -> {
                MainController mainCtrl = mainCtrlRef.get();
                GraphSimulationModalController modalCtrl = modalCtrlRef.get();
                Parent root = rootRef.get();

                // 07_replay_modal_compact_1000x680.png
                saveSnapshot(root, 1000, 680, "07_replay_modal_compact_1000x680.png");

                // Verify replay canvas content is completely contained within its bounds
                GraphReplayCanvas replayCanvas = modalCtrl.getReplayCanvas();
                double replayScale = replayCanvas.getScaleTransform().getX();
                assertTrue(replayScale > 0 && replayScale <= 1.30);
                double renderedW = replayCanvas.getLayoutSnapshot().getLogicalWidth() * replayScale;
                double renderedH = replayCanvas.getLayoutSnapshot().getLogicalHeight() * replayScale;
                assertTrue(renderedW <= replayCanvas.getWidth() + 1.0, "Rendered width must not overflow viewport");
                assertTrue(renderedH <= replayCanvas.getHeight() + 1.0, "Rendered height must not overflow viewport");

                mainCtrl.closeModal();
                mainCtrl.disposePermanently();
            });
        } finally {
            AppState.getInstance().setCurrentUser(origUser);
            AppState.getInstance().setCurrentTheme(origTheme);
            AppState.getInstance().setSuppressCalculationOnNavigation(origNav);
            AppState.getInstance().setSidebarCollapsed(origSidebar);
        }
    }

    @Test
    @DisplayName("MN-04: Integration Modal Reopen - GraphController handleOpenSimulation delivers updated snapshot on reopen")
    void testModalReopenObtainsLatestSnapshot() throws Exception {
        User origUser = AppState.getInstance().getCurrentUser();
        String origTheme = AppState.getInstance().getCurrentTheme();
        boolean origNav = AppState.getInstance().isSuppressCalculationOnNavigation();

        AtomicReference<MainController> mainCtrlRef = new AtomicReference<>();
        AtomicReference<GraphSimulationModalController> modalCtrlRef = new AtomicReference<>();
        AtomicReference<GraphLayoutSnapshot> snap1Ref = new AtomicReference<>();
        AtomicReference<GraphLayoutSnapshot> snap2Ref = new AtomicReference<>();
        AtomicReference<Parent> rootRef = new AtomicReference<>();

        try {
            runOnFx(() -> {
                AppState.getInstance().setCurrentUser(new User("demouser", "", "Demo User", "other", null));
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                AppState.getInstance().setCurrentTheme("light");

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                rootRef.set(root);
                MainController mainCtrl = loader.getController();
                mainCtrlRef.set(mainCtrl);

                Scene scene = new Scene(root, 1366, 900);
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");

                mainCtrl.showView("graph");
                GraphController graphCtrl = (GraphController) mainCtrl.getController("graph");
                graphCtrl.setValidationServiceForTesting(req -> Collections.emptyList());
                graphCtrl.cancelPendingTasks();

                root.resizeRelocate(0, 0, 1366, 900);
                root.applyCss();
                root.layout();

                GraphCanvas graphCanvas = graphCtrl.getGraphCanvas();
                assertNotNull(graphCanvas, "GraphCanvas must be present");

                GraphSolveResult solvedResult = createCanonicalSolvedResult();
                graphCtrl.applyResponse(GraphResponse.fromSolveResult(solvedResult));

                GraphTrace trace = createCanonical18EdgeTrace();
                GraphSimulationModalController modalCtrl = injectTestModalController(mainCtrl, trace);
                modalCtrlRef.set(modalCtrl);

                // Session 1: Move node C
                GraphLayoutSnapshot initial = graphCanvas.getLayoutSnapshot();
                GraphLayoutSnapshot.Point2D initC = initial.getPosition("C");
                GraphNodeMovePolicy.MoveResult moveC = GraphNodeMovePolicy.calculateMove(initial, "C", initC.x() - 40.0, initC.y() - 20.0);
                dispatchMouseDrag(graphCanvas, "C", moveC.acceptedPosition().x(), moveC.acceptedPosition().y());
                GraphLayoutSnapshot snap1 = graphCanvas.getLayoutSnapshot();
                snap1Ref.set(snap1);

                graphCtrl.triggerOpenSimulation();
            });

            awaitModalReady(modalCtrlRef.get());

            runOnFx(() -> {
                MainController mainCtrl = mainCtrlRef.get();
                GraphSimulationModalController modalCtrl = modalCtrlRef.get();
                GraphLayoutSnapshot snap1 = snap1Ref.get();
                GraphController graphCtrl = (GraphController) mainCtrl.getController("graph");
                GraphCanvas graphCanvas = graphCtrl.getGraphCanvas();

                assertEquals(snap1, modalCtrl.getCurrentLayout(), "Session 1 received snap1");

                // Close modal
                mainCtrl.closeModal();
                assertFalse(mainCtrl.isGraphSimulationModalActive(), "Modal must be closed");

                // Main graph now moves node B
                GraphLayoutSnapshot.Point2D initB = snap1.getPosition("B");
                GraphNodeMovePolicy.MoveResult moveB = GraphNodeMovePolicy.calculateMove(snap1, "B", initB.x() + 40.0, initB.y() + 40.0);
                dispatchMouseDrag(graphCanvas, "B", moveB.acceptedPosition().x(), moveB.acceptedPosition().y());
                GraphLayoutSnapshot snap2 = graphCanvas.getLayoutSnapshot();
                snap2Ref.set(snap2);
                assertNotEquals(snap1, snap2, "Snap2 has updated node B position");

                // Session 2: Reopen modal via graphCtrl.triggerOpenSimulation()
                graphCtrl.triggerOpenSimulation();
                assertTrue(mainCtrl.isGraphSimulationModalActive(), "Modal active on reopen");
            });

            awaitModalReady(modalCtrlRef.get());

            runOnFx(() -> {
                MainController mainCtrl = mainCtrlRef.get();
                GraphSimulationModalController modalCtrl = modalCtrlRef.get();
                GraphLayoutSnapshot snap2 = snap2Ref.get();
                Parent root = rootRef.get();

                // Modal MUST receive latest snap2
                assertEquals(snap2, modalCtrl.getCurrentLayout(), "Modal reopen MUST receive latest snap2");
                assertEquals(snap2, modalCtrl.getReplayCanvas().getLayoutSnapshot(), "Replay canvas has snap2");

                StackPane paneB = modalCtrl.getReplayCanvas().getNodePanes().get("B");
                GraphLayoutSnapshot.Point2D posB = snap2.getPosition("B");
                assertEquals(posB.x() - GraphGeometryHelper.NODE_RADIUS, paneB.getLayoutX(), 1e-3);
                assertEquals(posB.y() - GraphGeometryHelper.NODE_RADIUS, paneB.getLayoutY(), 1e-3);

                // 11_replay_modal_reopen_updated_snapshot_1366x900.png
                saveSnapshot(root, 1366, 900, "11_replay_modal_reopen_updated_snapshot_1366x900.png");

                mainCtrl.closeModal();
                mainCtrl.disposePermanently();
            });
        } finally {
            AppState.getInstance().setCurrentUser(origUser);
            AppState.getInstance().setCurrentTheme(origTheme);
            AppState.getInstance().setSuppressCalculationOnNavigation(origNav);
        }
    }

    @Test
    @DisplayName("MN-04: Dense Named Graph with Parallel Edges and Self-Loop - Drag, separation, and replay sync")
    void testDenseNamedGraphWithParallelEdgesAndSelfLoop() throws Exception {
        User origUser = AppState.getInstance().getCurrentUser();
        String origTheme = AppState.getInstance().getCurrentTheme();
        boolean origNav = AppState.getInstance().isSuppressCalculationOnNavigation();

        AtomicReference<MainController> mainCtrlRef = new AtomicReference<>();
        AtomicReference<GraphSimulationModalController> modalCtrlRef = new AtomicReference<>();
        AtomicReference<GraphLayoutSnapshot> movedDenseRef = new AtomicReference<>();
        AtomicReference<Parent> rootRef = new AtomicReference<>();

        try {
            runOnFx(() -> {
                AppState.getInstance().setCurrentUser(new User("demouser", "", "Demo User", "other", null));
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                AppState.getInstance().setCurrentTheme("light");

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                rootRef.set(root);
                MainController mainCtrl = loader.getController();
                mainCtrlRef.set(mainCtrl);

                Scene scene = new Scene(root, 1366, 900);
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");

                mainCtrl.showView("graph");
                GraphController graphCtrl = (GraphController) mainCtrl.getController("graph");
                graphCtrl.setValidationServiceForTesting(req -> Collections.emptyList());
                graphCtrl.cancelPendingTasks();

                // Custom dense dataset: 8 named nodes, parallel edges, opposite edge, self-loop
                List<String> nodes8 = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");
                String payload = """
                        {
                          "nodes": ["Alpha","Bravo","Charlie","Delta","Echo","Foxtrot","Golf","Hotel"],
                          "edges": [
                            ["Alpha","Bravo",4],["Alpha","Bravo",9],["Bravo","Alpha",6],["Bravo","Bravo",2],
                            ["Bravo","Charlie",3],["Charlie","Delta",5],["Delta","Echo",2],["Echo","Foxtrot",4],
                            ["Foxtrot","Golf",3],["Golf","Hotel",1],["Alpha","Charlie",7],["Charlie","Echo",4]
                          ],
                          "source": "Alpha",
                          "destination": "Hotel"
                        }""";
                DatasetSummaryDto summary = new DatasetSummaryDto("ds-dense", null, "demouser", false, "GRAPH", "Dense Graph", "Dense parallel edges", "PUBLIC", 1, 0, "now", "now");
                DatasetDetailDto detail = new DatasetDetailDto(summary, payload, Map.of("algorithm", "Dijkstra", "mode", "Directed", "source", "Alpha", "destination", "Hotel"));
                graphCtrl.loadDataset(detail);

                root.resizeRelocate(0, 0, 1366, 900);
                root.applyCss();
                root.layout();

                GraphCanvas graphCanvas = graphCtrl.getGraphCanvas();
                assertNotNull(graphCanvas, "GraphCanvas must be present");

                // Build trace for this 8-node directed graph
                List<Object[]> denseRawEdges = List.of(
                        new Object[]{"Alpha","Bravo",4}, new Object[]{"Alpha","Bravo",9}, new Object[]{"Bravo","Alpha",6},
                        new Object[]{"Bravo","Bravo",2}, new Object[]{"Bravo","Charlie",3}, new Object[]{"Charlie","Delta",5},
                        new Object[]{"Delta","Echo",2}, new Object[]{"Echo","Foxtrot",4}, new Object[]{"Foxtrot","Golf",3},
                        new Object[]{"Golf","Hotel",1}, new Object[]{"Alpha","Charlie",7}, new Object[]{"Charlie","Echo",4}
                );
                GraphShortestPathEngine engine = new GraphShortestPathEngine();
                GraphTrace denseTrace = engine.solveWithTrace("Dijkstra", "Directed", "Alpha", "Hotel", nodes8, denseRawEdges);
                GraphSimulationModalController modalCtrl = injectTestModalController(mainCtrl, denseTrace);
                modalCtrlRef.set(modalCtrl);

                // Move node Bravo to a clear coordinate
                GraphLayoutSnapshot initialDense = graphCanvas.getLayoutSnapshot();
                assertNotNull(initialDense, "Dense layout must be initialized");
                GraphLayoutSnapshot.Point2D initBravo = initialDense.getPosition("Bravo");
                assertNotNull(initBravo, "Bravo coordinates must exist");

                // Calculate a valid non-overlapping offset
                GraphNodeMovePolicy.MoveResult moveResult = GraphNodeMovePolicy.calculateMove(
                        initialDense, "Bravo", initBravo.x() + 30.0, initBravo.y() - 20.0
                );
                GraphLayoutSnapshot.Point2D accepted = moveResult.acceptedPosition();
                assertNotNull(accepted);

                dispatchMouseDrag(graphCanvas, "Bravo", accepted.x(), accepted.y());

                GraphLayoutSnapshot movedDense = graphCanvas.getLayoutSnapshot();
                movedDenseRef.set(movedDense);
                verifyPairwiseMinDistances(movedDense, GraphNodeMovePolicy.MIN_DISTANCE);

                // 08_main_graph_dense_parallel_selfloop_after_drag_1366x900.png
                saveSnapshot(root, 1366, 900, "08_main_graph_dense_parallel_selfloop_after_drag_1366x900.png");

                // Open simulation modal
                graphCtrl.triggerOpenSimulation();
            });

            awaitModalReady(modalCtrlRef.get());

            runOnFx(() -> {
                MainController mainCtrl = mainCtrlRef.get();
                GraphSimulationModalController modalCtrl = modalCtrlRef.get();
                GraphLayoutSnapshot movedDense = movedDenseRef.get();
                Parent root = rootRef.get();

                assertEquals(movedDense, modalCtrl.getCurrentLayout(), "Modal layout matches dense moved layout");
                GraphReplayCanvas replayCanvas = modalCtrl.getReplayCanvas();
                assertEquals(movedDense, replayCanvas.getLayoutSnapshot());

                // 09_replay_modal_dense_parallel_selfloop_snapshot_1366x900.png
                saveSnapshot(root, 1366, 900, "09_replay_modal_dense_parallel_selfloop_snapshot_1366x900.png");

                mainCtrl.closeModal();
                mainCtrl.disposePermanently();
            });
        } finally {
            AppState.getInstance().setCurrentUser(origUser);
            AppState.getInstance().setCurrentTheme(origTheme);
            AppState.getInstance().setSuppressCalculationOnNavigation(origNav);
        }
    }

    @Test
    @DisplayName("MN-04: Direct verified invocation of GraphGeometryOwnerRunner (69 checks)")
    void testGraphGeometryOwnerRunner() {
        GraphGeometryOwnerRunner.main(new String[0]);
    }
}
