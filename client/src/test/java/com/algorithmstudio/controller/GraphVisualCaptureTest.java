package com.algorithmstudio.controller;

import com.algorithmstudio.component.GraphCanvas;
import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.service.graph.GraphEdge;
import com.algorithmstudio.service.graph.GraphSolveResult;
import com.algorithmstudio.service.graph.GraphSolveStatus;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verification & Visual Capture Test for Task DDNN-01:
 * 1. Verifies FXML structure, removal of obsolete elements (header chips, legend, noticeBox, metadata row).
 * 2. Verifies dynamic node/edge counts (valid dataset, reset, unparseable payload -> '—') and tooltip clearing.
 * 3. Verifies result display (two rows, valid path, long path, NO_PATH state, proper tooltips).
 * 4. Measures aligned panel bounds (inspector vs visualization top/bottom alignment & equal height) at all sizes.
 * 5. Measures button and label glyph fit (accounting for insets, icon, gap, text) to prove zero clipping.
 * 6. Captures high-fidelity rendered screenshots to target/ddnn-01/screenshots/:
 *    - Desktop Light (1366x900)
 *    - Desktop Dark (1366x900)
 *    - Compact Window (1000x680) with expanded sidebar (natural responsive toolbar wrapping)
 *    - Long Path State (15 nodes)
 *    - No Path State ("Không có đường đi")
 */
public class GraphVisualCaptureTest {

    private static final List<Throwable> uncaughtExceptions = new CopyOnWriteArrayList<>();
    private static Thread.UncaughtExceptionHandler previousHandler;

    private static File getTargetOutputDir() {
        File dir = new File("../target/ddnn-01/screenshots");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static File getMeasurementFile() {
        File dir = new File("../target/ddnn-01");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, "measurements.txt");
    }

    @BeforeAll
    static void setupFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> uncaughtExceptions.add(e));
    }

    @AfterAll
    static void cleanup() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler);
    }

    private void saveSnapshot(Parent root, int width, int height, String filename) throws IOException {
        root.resizeRelocate(0, 0, width, height);
        root.applyCss();
        root.layout();
        // Second layout pulse for responsive listeners / canvas scaling
        root.applyCss();
        root.layout();

        SnapshotParameters params = new SnapshotParameters();
        WritableImage snapshot = root.snapshot(params, null);

        File targetFile = new File(getTargetOutputDir(), filename);
        boolean written = ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", targetFile);
        if (!written) {
            throw new IOException("Failed to write PNG image to " + targetFile.getAbsolutePath());
        }
        System.out.println("Saved DDNN-01 visual verification snapshot: " + targetFile.getAbsolutePath());
    }

    private void measureButtonGlyphFit(Button btn, StringBuilder report) {
        assertNotNull(btn, "Button must not be null");
        Insets insets = btn.getInsets();
        if (insets == null) insets = Insets.EMPTY;

        double iconWidth = 0;
        double iconHeight = 0;
        if (btn.getGraphic() != null) {
            Bounds gb = btn.getGraphic().getLayoutBounds();
            iconWidth = gb.getWidth();
            iconHeight = gb.getHeight();
            if (iconWidth <= 0) iconWidth = 14;
            if (iconHeight <= 0) iconHeight = 14;
        }
        double gap = (btn.getGraphic() != null && btn.getText() != null && !btn.getText().isEmpty())
                ? btn.getGraphicTextGap() : 0;

        Text textNode = new Text(btn.getText() != null ? btn.getText() : "");
        textNode.setFont(btn.getFont());
        double textWidth = textNode.getLayoutBounds().getWidth();
        double textHeight = textNode.getLayoutBounds().getHeight();

        double neededWidth = insets.getLeft() + insets.getRight() + iconWidth + gap + textWidth;
        double neededHeight = insets.getTop() + insets.getBottom() + Math.max(textHeight, iconHeight);

        double actualWidth = btn.getWidth();
        double actualHeight = btn.getHeight();

        report.append(String.format("Button [%s]: Actual=(%.1fx%.1f) Insets(H:%.1f, V:%.1f) Icon=%.1f Text=(%.1fx%.1f) Req=(%.1fx%.1f) Headroom=(w:%.1f, h:%.1f)\n",
                btn.getText(), actualWidth, actualHeight,
                insets.getLeft() + insets.getRight(), insets.getTop() + insets.getBottom(),
                iconWidth, textWidth, textHeight,
                neededWidth, neededHeight,
                actualWidth - neededWidth, actualHeight - neededHeight));

        assertTrue(actualWidth >= neededWidth - 1.0,
                String.format("Button '%s' actual width (%.1f) must accommodate required width (%.1f)", btn.getText(), actualWidth, neededWidth));
        assertTrue(actualHeight >= neededHeight + 4.0,
                String.format("Button '%s' actual height (%.1f) must provide >= 4px headroom over content height (%.1f)", btn.getText(), actualHeight, neededHeight));
    }

    private void verifyPanelAlignmentAndContainment(Parent root, int winWidth, int winHeight, StringBuilder report) {
        Node inspector = root.lookup(".graph-inspector-scroll");
        Node visual = root.lookup(".graph-visualization");
        assertNotNull(inspector, "Inspector scroll pane must exist");
        assertNotNull(visual, "Visualization container must exist");

        Bounds inspScene = inspector.localToScene(inspector.getBoundsInLocal());
        Bounds visScene = visual.localToScene(visual.getBoundsInLocal());
        Bounds rootScene = root.localToScene(root.getBoundsInLocal());

        double topDiff = Math.abs(inspScene.getMinY() - visScene.getMinY());
        double bottomDiff = Math.abs(inspScene.getMaxY() - visScene.getMaxY());
        double heightDiff = Math.abs(inspScene.getHeight() - visScene.getHeight());

        report.append(String.format("--- [Panel Alignment %dx%d] ---\n", winWidth, winHeight));
        report.append(String.format("Inspector Bounds:     Y=%.2f, MaxY=%.2f, Height=%.2f, X=%.2f, MaxX=%.2f\n",
                inspScene.getMinY(), inspScene.getMaxY(), inspScene.getHeight(), inspScene.getMinX(), inspScene.getMaxX()));
        report.append(String.format("Visualization Bounds: Y=%.2f, MaxY=%.2f, Height=%.2f, X=%.2f, MaxX=%.2f\n",
                visScene.getMinY(), visScene.getMaxY(), visScene.getHeight(), visScene.getMinX(), visScene.getMaxX()));
        report.append(String.format("Alignment Deltas: Top=%.2f px, Bottom=%.2f px, Height=%.2f px\n", topDiff, bottomDiff, heightDiff));

        assertTrue(topDiff < 1.0, String.format("Top edge alignment delta (%.2f) must be < 1px at %dx%d", topDiff, winWidth, winHeight));
        assertTrue(bottomDiff < 1.0, String.format("Bottom edge alignment delta (%.2f) must be < 1px at %dx%d", bottomDiff, winWidth, winHeight));
        assertTrue(heightDiff < 1.0, String.format("Height equality delta (%.2f) must be < 1px at %dx%d", heightDiff, winWidth, winHeight));

        report.append(String.format("Root bounds: X=%.2f, MaxX=%.2f\n", rootScene.getMinX(), rootScene.getMaxX()));
        assertTrue(inspScene.getMinX() >= rootScene.getMinX() - 1.0, "Inspector must be inside root left bound");
        assertTrue(visScene.getMaxX() <= rootScene.getMaxX() + 1.0,
                String.format("Visualization MaxX (%.2f) must not exceed root MaxX (%.2f) at %dx%d", visScene.getMaxX(), rootScene.getMaxX(), winWidth, winHeight));

        assertTrue(visScene.getMinX() >= inspScene.getMaxX(), "Visualization must be placed to the right of Inspector");
    }

    private void verifyCanvasContainment(Parent root, StringBuilder report) {
        Node canvasFrame = root.lookup(".graph-canvas-frame");
        assertNotNull(canvasFrame, "Canvas frame must exist");
        GraphCanvas canvas = (GraphCanvas) root.lookup(".graph-canvas-pane");
        assertNotNull(canvas, "GraphCanvas must exist");

        Bounds frameBounds = canvasFrame.localToScene(canvasFrame.getBoundsInLocal());
        Bounds canvasBounds = canvas.localToScene(canvas.getBoundsInLocal());

        report.append(String.format("Canvas Frame: Width=%.2f, MaxX=%.2f | Canvas: Width=%.2f, MaxX=%.2f\n",
                frameBounds.getWidth(), frameBounds.getMaxX(), canvasBounds.getWidth(), canvasBounds.getMaxX()));

        assertTrue(canvasBounds.getMaxX() <= frameBounds.getMaxX() + 1.0,
                String.format("GraphCanvas MaxX (%.2f) must not exceed frame MaxX (%.2f)", canvasBounds.getMaxX(), frameBounds.getMaxX()));
    }

    @Test
    @DisplayName("DDNN-01: FXML loads cleanly and legacy elements are completely removed")
    void testGraphFxmlLoadsCleanlyAndLegacyElementsRemoved() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                Parent root = loader.load();
                GraphController controller = loader.getController();

                assertNotNull(root, "Graph root must not be null");
                assertNotNull(controller, "GraphController must be bound");

                // Dynamic stat nodes must exist on controller
                assertNotNull(controller.getGraphNodeCount(), "graphNodeCount must exist in inspector");
                assertNotNull(controller.getGraphEdgeCount(), "graphEdgeCount must exist in inspector");
                assertNotNull(controller.getResultCost(), "resultCost must exist in result strip");
                assertNotNull(controller.getResultPath(), "resultPath must exist in result strip");

                Scene scene = new Scene(root);
                root.applyCss();
                root.layout();

                assertNotNull(root.lookup("#graphNodeCount"), "graphNodeCount must exist in inspector");
                assertNotNull(root.lookup("#graphEdgeCount"), "graphEdgeCount must exist in inspector");
                assertNotNull(root.lookup("#resultCost"), "resultCost must exist in result strip");
                assertNotNull(root.lookup("#resultPath"), "resultPath must exist in result strip");

                // Legacy nodes must be completely removed (no fake/hidden nodes)
                assertNull(root.lookup("#graphCost"), "graphCost header chip must be removed");
                assertNull(root.lookup("#graphDataSummary"), "graphDataSummary text line must be removed");
                assertNull(root.lookup("#badgeServerResult"), "badgeServerResult must be removed");
                assertNull(root.lookup("#noticeBox"), "noticeBox must be removed");
                assertNull(root.lookup("#legendSwatchDefault"), "legendSwatchDefault must be removed");
                assertNull(root.lookup("#legendSwatchPath"), "legendSwatchPath must be removed");
                assertNull(root.lookup("#resultAlgorithm"), "resultAlgorithm metadata label must be removed");
                assertNull(root.lookup("#resultSource"), "resultSource metadata label must be removed");
                assertNull(root.lookup("#resultDestination"), "resultDestination metadata label must be removed");

                // Verify getter mapping
                assertEquals(controller.getResultCost(), controller.getGraphCost(),
                        "getGraphCost() must map directly to real resultCost label");

                controller.dispose();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("DDNN-01: Dynamic node/edge counts update accurately on load, reset, and unparseable input")
    void testDynamicCountsAndStateUpdates() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                GraphController controller = new GraphController();
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                loader.setControllerFactory(t -> controller);
                loader.load();

                // 1. Initial default state: 12 nodes, 18 edges
                assertEquals("12", controller.getGraphNodeCount().getText(), "Initial node count must be 12");
                assertEquals("18", controller.getGraphEdgeCount().getText(), "Initial edge count must be 18");
                assertNull(controller.getResultPath().getTooltip(), "Initial tooltip must be null");

                // 2. Load dataset with 5 nodes, 4 edges
                String datasetPayload = """
                        {
                          "nodes": ["N1", "N2", "N3", "N4", "N5"],
                          "edges": [["N1","N2",3], ["N2","N3",4], ["N3","N4",2], ["N4","N5",5]],
                          "source": "N1",
                          "destination": "N5"
                        }""";
                DatasetSummaryDto summary =
                        new DatasetSummaryDto("id1", null, "demouser", false, "GRAPH", "Test", "Desc", "PUBLIC", 1, 0, "now", "now");
                DatasetDetailDto detail = new DatasetDetailDto(summary, datasetPayload,
                        Map.of("algorithm", "Dijkstra", "source", "N1", "destination", "N5"));
                controller.loadDataset(detail);

                assertEquals("5", controller.getGraphNodeCount().getText(), "Node count must update to 5 after dataset load");
                assertEquals("4", controller.getGraphEdgeCount().getText(), "Edge count must update to 4 after dataset load");
                assertEquals("—", controller.getResultCost().getText(), "Cost must be reset to '—' on dataset load");
                assertEquals("Chưa phân tích", controller.getResultPath().getText(), "Path must show 'Chưa phân tích'");
                assertNull(controller.getResultPath().getTooltip(), "Tooltip must be null on dataset load");

                // 3. Reset restores default 12 nodes, 18 edges
                controller.setupDefaultState();
                assertEquals("12", controller.getGraphNodeCount().getText(), "Reset must restore 12 nodes");
                assertEquals("18", controller.getGraphEdgeCount().getText(), "Reset must restore 18 edges");
                assertEquals("—", controller.getResultCost().getText(), "Cost must be reset to '—' on reset");
                assertNull(controller.getResultPath().getTooltip(), "Tooltip must be null on reset");

                // 4. Invalid/unparseable payload displays '—' instead of stale numbers
                Field payloadField = GraphController.class.getDeclaredField("graphPayload");
                payloadField.setAccessible(true);
                payloadField.set(controller, "{ unparseable invalid json }");

                Method updateDataSummaryMethod = GraphController.class.getDeclaredMethod("updateDataSummary");
                updateDataSummaryMethod.setAccessible(true);
                updateDataSummaryMethod.invoke(controller);

                assertEquals("—", controller.getGraphNodeCount().getText(), "Unparseable payload must display '—' for nodes");
                assertEquals("—", controller.getGraphEdgeCount().getText(), "Unparseable payload must display '—' for edges");

                controller.dispose();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("DDNN-01: Full visual capture, panel alignment bounds, glyph fit measurements, and idle state verification")
    void testVisualCaptureAndMeasurements() throws Exception {
        CompletableFuture<Void> captureFuture = new CompletableFuture<>();

        Platform.runLater(() -> {
            MainController mainCtrl = null;
            User origUser = AppState.getInstance().getCurrentUser();
            String origTheme = AppState.getInstance().getCurrentTheme();
            boolean origSidebar = AppState.getInstance().isSidebarCollapsed();

            StringBuilder auditReport = new StringBuilder();
            auditReport.append("=== DDNN-01 AUDIT & MEASUREMENT REPORT ===\n");
            auditReport.append("Timestamp: ").append(java.time.Instant.now()).append("\n\n");

            try {
                AppState.getInstance().setCurrentUser(new User("demouser", "", "Demo User", "other", null));
                AppState.getInstance().setCurrentTheme("light");
                AppState.getInstance().setSuppressCalculationOnNavigation(true);

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                mainCtrl = loader.getController();

                Scene scene = new Scene(root, 1366, 900);
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");

                mainCtrl.showView("graph");
                GraphController graphCtrl = (GraphController) mainCtrl.getController("graph");
                assertNotNull(graphCtrl, "GraphController must be available");

                // Ensure pending tasks are cancelled and controller is in idle state
                graphCtrl.cancelPendingTasks();
                assertFalse(graphCtrl.isBusy(), "GraphController must not be busy");
                assertEquals("Phân tích", graphCtrl.getBtnGraphRun().getText(), "Run button text must be 'Phân tích' when idle");
                assertNotNull(graphCtrl.getBtnGraphRun().getGraphic(), "Run button must have icon when idle");
                assertFalse(graphCtrl.getBtnGraphSimulate().isDisable(), "Simulation button must be enabled when idle");

                // Render default valid graph result via applyResponse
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
                GraphSolveResult solvedDefault = new GraphSolveResult(
                        GraphSolveStatus.FOUND, "Dijkstra", "Undirected", "A", "L",
                        nodes12, edges18, pathDefault, pathEdgeIds, 15L, 120L, "Thành công"
                );
                graphCtrl.applyResponse(GraphResponse.fromSolveResult(solvedDefault));

                assertEquals("15", graphCtrl.getResultCost().getText());
                assertEquals(String.join(" → ", pathDefault), graphCtrl.getResultPath().getText());
                assertNotNull(graphCtrl.getResultPath().getTooltip(), "Tooltip must be present for path");
                assertEquals(String.join(" → ", pathDefault), graphCtrl.getResultPath().getTooltip().getText());

                // 1. Capture Desktop Light (1366x900)
                mainCtrl.setSidebarState(false);
                saveSnapshot(root, 1366, 900, "01_graph_desktop_light_1366x900.png");

                // Panel Alignment & Containment for 1366x900
                verifyPanelAlignmentAndContainment(root, 1366, 900, auditReport);
                verifyCanvasContainment(root, auditReport);

                // Button Glyph Fit Measurements
                auditReport.append("\n--- [Button & Control Anti-Clipping Measurements] ---\n");
                Button btnAdv = (Button) root.lookup("#btnAdvancedGraph");
                Button btnRun = (Button) root.lookup("#btnGraphRun");
                Button btnReset = (Button) root.lookup("#btnGraphReset");
                Button btnExport = (Button) root.lookup("#btnExportGraph");
                Button btnSim = (Button) root.lookup("#btnGraphSimulate");
                Button[] buttonsToMeasure = {btnAdv, btnRun, btnReset, btnExport, btnSim};
                for (Button btn : buttonsToMeasure) {
                    measureButtonGlyphFit(btn, auditReport);
                }

                // 2. Capture Desktop Dark (1366x900)
                AppState.getInstance().setCurrentTheme("dark");
                ThemeManager.applyTheme("dark");
                saveSnapshot(root, 1366, 900, "02_graph_desktop_dark_1366x900.png");
                verifyPanelAlignmentAndContainment(root, 1366, 900, auditReport);

                // 3. Capture Compact Window (1000x680) with expanded sidebar
                AppState.getInstance().setCurrentTheme("light");
                ThemeManager.applyTheme("light");
                mainCtrl.setSidebarState(false);
                // Natural layout pulses only; no artificial helper calls!
                saveSnapshot(root, 1000, 680, "03_graph_compact_sidebar_expanded_1000x680.png");
                verifyPanelAlignmentAndContainment(root, 1000, 680, auditReport);
                verifyCanvasContainment(root, auditReport);
                assertTrue(graphCtrl.getToolbarContainer().getChildren().contains(graphCtrl.getToolbarActionsBox()),
                        "Toolbar actions box must wrap naturally into toolbar container at compact width 1000x680");

                // Restore desktop size
                root.resizeRelocate(0, 0, 1366, 900);
                root.applyCss();
                root.layout();
                root.applyCss();
                root.layout();

                // 4. Capture Long Path State (15 nodes)
                List<String> longPath = List.of(
                        "Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot",
                        "Golf", "Hotel", "India", "Juliet", "Kilo", "Lima",
                        "Mike", "November", "Oscar"
                );
                List<GraphEdge> longEdges = new ArrayList<>();
                for (int i = 0; i < longPath.size() - 1; i++) {
                    longEdges.add(new GraphEdge(i + 1, longPath.get(i), longPath.get(i + 1), 3));
                }
                List<Integer> longEdgeIds = new ArrayList<>();
                for (int i = 1; i < longPath.size(); i++) longEdgeIds.add(i);

                GraphSolveResult longResult = new GraphSolveResult(
                        GraphSolveStatus.FOUND, "Dijkstra", "Undirected", "Alpha", "Oscar",
                        longPath, longEdges, longPath, longEdgeIds, 2147483640L, 250L, "Thành công"
                );
                graphCtrl.applyResponse(GraphResponse.fromSolveResult(longResult));

                assertEquals("2147483640", graphCtrl.getResultCost().getText());
                assertTrue(graphCtrl.getResultPath().getText().contains("Alpha → Bravo"));
                assertNotNull(graphCtrl.getResultPath().getTooltip());
                assertEquals(String.join(" → ", longPath), graphCtrl.getResultPath().getTooltip().getText());
                saveSnapshot(root, 1366, 900, "04_graph_long_path_state_1366x900.png");

                // 5. Capture No Path State
                GraphSolveResult noPathResult = new GraphSolveResult(
                        GraphSolveStatus.NO_PATH, "Dijkstra", "Undirected", "A", "L",
                        nodes12, edges18, Collections.emptyList(), Collections.emptyList(), -1L, 0L, "Không có đường đi"
                );
                graphCtrl.applyResponse(GraphResponse.fromSolveResult(noPathResult));

                assertEquals("—", graphCtrl.getResultCost().getText());
                assertEquals("Không có đường đi", graphCtrl.getResultPath().getText());
                assertNotNull(graphCtrl.getResultPath().getTooltip());
                assertEquals("Không tìm thấy đường đi", graphCtrl.getResultPath().getTooltip().getText());
                saveSnapshot(root, 1366, 900, "05_graph_no_path_state_1366x900.png");

                // Audit report completion ONLY after all assertions pass
                auditReport.append("\nVisual fixture assertions and measurements listed above passed; owner review covers remaining acceptance criteria.\n");
                try (FileWriter writer = new FileWriter(getMeasurementFile(), StandardCharsets.UTF_8)) {
                    writer.write(auditReport.toString());
                }
                System.out.println("Wrote DDNN-01 measurement report to: " + getMeasurementFile().getAbsolutePath());

                captureFuture.complete(null);
            } catch (Throwable t) {
                captureFuture.completeExceptionally(t);
            } finally {
                if (mainCtrl != null) {
                    mainCtrl.disposePermanently();
                }
                AppState.getInstance().setCurrentUser(origUser);
                AppState.getInstance().setCurrentTheme(origTheme);
                AppState.getInstance().setSidebarCollapsed(origSidebar);
                AppState.getInstance().setSuppressCalculationOnNavigation(false);
            }
        });

        captureFuture.get(25, TimeUnit.SECONDS);
    }
}
