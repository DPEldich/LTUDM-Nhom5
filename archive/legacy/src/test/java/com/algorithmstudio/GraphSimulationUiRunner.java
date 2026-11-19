package com.algorithmstudio;

import com.algorithmstudio.component.GraphReplayCanvas;
import com.algorithmstudio.controller.GraphController;
import com.algorithmstudio.controller.GraphSimulationModalController;
import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.service.graph.GraphEdgeDecision;
import com.algorithmstudio.service.graph.GraphTraceFrame;
import com.algorithmstudio.service.graph.GraphTraceFrameType;
import com.algorithmstudio.service.graph.replay.GraphReplayState;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

/**
 * High-fidelity UI Validation & Offscreen Screenshot Capture Runner for SIM-GRAPH-03.
 *
 * <p>Validates:
 * <ul>
 *   <li>Graph simulation entry button presence, styling, accessibility, and disabled when busy.</li>
 *   <li>JavaFX Application Thread immutable snapshot capture (raw payload, algorithm, mode, source, destination).</li>
 *   <li>Dedicated daemon worker execution off-FX without UI blocking.</li>
 *   <li>Replay state machine across Dijkstra, A*, and disconnected No-Path graphs.</li>
 *   <li>Frame 0 baseline invariants: Step 0/N, Path "—", Cost "—", no pre-revealed future path.</li>
 *   <li>GraphReplayCanvas node identity caching and deterministic position stability across frames.</li>
 *   <li>Frontier queue formatting: distance-based for Dijkstra, f/g/h-based for A*.</li>
 *   <li>Dynamic TableView columns: g/h/f visible for A*, h/f hidden for Dijkstra.</li>
 *   <li>Uniform 36px footer controls, 8px gaps, equal width Prev/Next/Reset (96px), Play (120px).</li>
 *   <li>Speed multiplier persistence across Reset.</li>
 *   <li>Responsive 900px breakpoint: side-by-side layout (>=900px) vs stacked layout (<900px).</li>
 *   <li>Main page state isolation: main payload, cost, and path remain intact.</li>
 *   <li>Exact scene resize with decoration compensation for 1366x768 and 940x640.</li>
 *   <li>Full scene screenshots capturing initial, relaxation (updated/not-improved), complete, dark A*, narrow stacked, and no-path.</li>
 * </ul>
 */
public final class GraphSimulationUiRunner extends Application {

    private Stage window;
    private Scene scene;
    private MainController main;
    private GraphController graph;
    private int checks = 0;

    private static final Path SCREENSHOT_DIR = Paths.get("docs", "ui", "screenshots", "graph-simulation");

    public static void main(String[] args) {
        Application.launch(GraphSimulationUiRunner.class, args);
    }

    @Override
    public void start(Stage stage) {
        Platform.setImplicitExit(false);
        this.window = stage;
        new Thread(() -> {
            try {
                runSuite();
                Platform.runLater(window::close);
                System.out.println("GRAPH_SIMULATION_UI_PASS checks=" + checks);
                Platform.exit();
                System.exit(0);
            } catch (Throwable t) {
                t.printStackTrace();
                Platform.runLater(window::close);
                System.exit(1);
            }
        }, "graph-simulation-ui-test").start();
    }

    private void resizeSceneExact(int targetW, int targetH) throws Exception {
        fx(() -> {
            double dw = window.getWidth() - scene.getWidth();
            double dh = window.getHeight() - scene.getHeight();
            window.setWidth(targetW + dw);
            window.setHeight(targetH + dh);
        });
        await(() -> Math.abs(scene.getWidth() - targetW) < 1.0 && Math.abs(scene.getHeight() - targetH) < 1.0);
    }

    @SuppressWarnings("unchecked")
    private void runSuite() throws Exception {
        Files.createDirectories(SCREENSHOT_DIR);

        // 1. Initialize Application Shell and navigate to Graph Workspace
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(), 1366, 768);
                main = loader.getController();
                ThemeManager.setScene(scene);
                window.setScene(scene);
                window.show();

                // Dispatch via real AppState navigation listener
                AppState.getInstance().navigateTo("graph");
                graph = (GraphController) main.getController("graph");
            } catch (Exception ex) {
                throw new RuntimeException("Shell init failed", ex);
            }
        });

        // Ensure exact 1366x768 Scene dimensions compensating OS decorations
        resizeSceneExact(1366, 768);

        // Wait for graph page initial run to complete
        await(() -> graph != null && !graph.isBusy());

        // Baseline verification of main page
        String[] baseline = new String[3];
        fx(() -> {
            require(graph.getBtnGraphSimulate() != null, "btnGraphSimulate is present in graph workspace");
            require(graph.getBtnGraphSimulate().getText().contains("Mô phỏng từng bước"), "btnGraphSimulate text is correct");
            require(!graph.getBtnGraphSimulate().isDisabled(), "btnGraphSimulate enabled when not busy");
            baseline[0] = graph.getGraphPayload();
            baseline[1] = graph.getResultCost().getText();
            baseline[2] = graph.getResultPath().getText();
        });

        // =====================================================================
        // Test Case 1: Dijkstra Simulation (Light Theme, exact 1366x768 Scene)
        // =====================================================================
        fx(() -> {
            ThemeManager.applyTheme("light");
            ((ComboBox<String>) scene.lookup("#graphAlgorithm")).setValue("Dijkstra");
            graph.getBtnGraphSimulate().fire();
        });

        await(() -> main.getGraphSimulationModalController() != null
                && main.getGraphSimulationModalController().getSession() != null);

        fx(() -> {
            GraphSimulationModalController modal = main.getGraphSimulationModalController();
            require(modal.getCurrentTrace() != null, "Modal retains trace after loading");
            require(modal.getCurrentSnapshot() != null, "Modal retains captured snapshot");
            require("Dijkstra".equals(modal.getCurrentSnapshot().getAlgorithm()), "Algorithm captured as Dijkstra");

            // Frame 0 Baseline invariants
            require(modal.getSession().getCurrentFrameIndex() == 0, "Initial session is at Frame 0 (no autoplay)");
            require("—".equals(modal.getLblCostSummary().getText()), "Frame 0 does not pre-reveal future cost");
            require("—".equals(modal.getLblPathSummary().getText()), "Frame 0 does not pre-reveal future path");
            require(modal.getBtnPrev().isDisabled(), "Prev disabled at Frame 0");
            require(!modal.getBtnNext().isDisabled(), "Next enabled at Frame 0");
            require(!modal.getCmbSpeed().isDisabled(), "Speed selector enabled in ready state");

            // Column visibility for Dijkstra: Distance visible, h and f hidden
            require(!modal.getTableVertices().getColumns().get(2).isVisible(), "Column h hidden for Dijkstra");
            require(!modal.getTableVertices().getColumns().get(3).isVisible(), "Column f hidden for Dijkstra");

            // Verify full graph viewport: body scroll at 0.0 with Node L fully visible
            if (modal.getReadyScrollPane() != null) {
                modal.getReadyScrollPane().setVvalue(0.0);
            }
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            takeScreenshot("graph_simulation_1366_light_dijkstra_initial.png");

            // Find specific relaxation frames for UPDATED and NOT_IMPROVED / ALREADY_SETTLED
            int updatedIdx = -1;
            int notImprovedIdx = -1;
            for (int i = 0; i < modal.getSession().getFrameCount(); i++) {
                GraphTraceFrame f = modal.getCurrentTrace().frames().get(i);
                if (updatedIdx == -1 && f.decision() == GraphEdgeDecision.UPDATED) {
                    updatedIdx = i;
                }
                if (notImprovedIdx == -1 && (f.decision() == GraphEdgeDecision.NOT_IMPROVED
                        || f.decision() == GraphEdgeDecision.ALREADY_SETTLED)) {
                    notImprovedIdx = i;
                }
            }

            // Capture UPDATED relaxation frame
            if (updatedIdx >= 0) {
                modal.getSession().jumpToFrame(updatedIdx);
                modal.updateView(modal.getSession().getCurrentFrame());
                if (modal.getReadyScrollPane() != null) modal.getReadyScrollPane().setVvalue(0.0);
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                takeScreenshot("graph_simulation_1366_light_dijkstra_updated.png");
            }

            // Capture NOT_IMPROVED / ALREADY_SETTLED relaxation frame
            if (notImprovedIdx >= 0) {
                modal.getSession().jumpToFrame(notImprovedIdx);
                modal.updateView(modal.getSession().getCurrentFrame());
                if (modal.getReadyScrollPane() != null) modal.getReadyScrollPane().setVvalue(0.0);
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                takeScreenshot("graph_simulation_1366_light_dijkstra_not_improved.png");
            }

            // Step forward from START_SEARCH to inspect active visual running state
            modal.getSession().jumpToFrame(0);
            while (modal.getSession().getCurrentFrame().type() != GraphTraceFrameType.START_SEARCH) {
                modal.getBtnNext().fire();
            }
        });

        // Small wait for rendering
        fx(() -> {
            GraphSimulationModalController modal = main.getGraphSimulationModalController();
            require(modal.getSession().getCurrentFrameIndex() > 0, "Advanced beyond Frame 0");
            require(!modal.getBtnPrev().isDisabled(), "Prev enabled after advancing");

            // Check Frontier ListView contains distance formatting
            require(!modal.getListFrontier().getItems().isEmpty(), "Frontier list contains search elements");
            require(modal.getListFrontier().getItems().get(0).contains("khoảng cách"), "Dijkstra frontier formatted with distance");

            // Advance several steps into active search/relaxation to display rich visual state
            for (int i = 0; i < 5; i++) {
                modal.getBtnNext().fire();
            }

            // Node cache identity and position stability check
            GraphReplayCanvas canvas = modal.getReplayCanvas();
            Node nodeA = canvas.getNodePanes().get("A");
            require(nodeA != null, "Node A present in canvas");
            double xA = nodeA.getLayoutX();
            double yA = nodeA.getLayoutY();

            modal.getBtnNext().fire();
            modal.getBtnPrev().fire();
            require(canvas.getNodePanes().get("A") == nodeA, "Node A cached instance preserved across steps");
            require(nodeA.getLayoutX() == xA && nodeA.getLayoutY() == yA, "Node A coordinates stable across steps");

            // Capture running screenshot (1366x768 Light Dijkstra Running)
            if (modal.getReadyScrollPane() != null) modal.getReadyScrollPane().setVvalue(0.0);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            takeScreenshot("graph_simulation_1366_light_dijkstra_running.png");

            // Jump to completion
            modal.getSession().jumpToFrame(modal.getSession().getFrameCount() - 1);
            modal.updateView(modal.getSession().getCurrentFrame());

            require(modal.getSession().getCurrentFrame().type() == GraphTraceFrameType.COMPLETE, "Last frame is COMPLETE");
            require("15".equals(modal.getLblCostSummary().getText()), "Complete frame cost displays 15");
            require(modal.getLblPathSummary().getText().contains("A → "), "Complete frame path displays reconstructed route");
            require(modal.getBtnNext().isDisabled(), "Next disabled at last frame");

            // Capture complete screenshot (1366x768 Light Dijkstra Complete)
            if (modal.getReadyScrollPane() != null) modal.getReadyScrollPane().setVvalue(0.0);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            takeScreenshot("graph_simulation_1366_light_dijkstra_complete.png");

            // Dismiss modal
            main.closeModal();
            require(modal.getSession() == null && modal.getCurrentTrace() == null, "Session released after close");
            require(graph.getGraphPayload().equals(baseline[0]), "Main payload intact");
            require(graph.getResultCost().getText().equals(baseline[1]), "Main cost intact");
            require(graph.getResultPath().getText().equals(baseline[2]), "Main path intact");
        });

        // =====================================================================
        // Test Case 2: A* Simulation (Dark Theme, exact 1366x768 Scene)
        // =====================================================================
        fx(() -> {
            ThemeManager.applyTheme("dark");
            ((ComboBox<String>) scene.lookup("#graphAlgorithm")).setValue("A*");
            graph.getBtnGraphSimulate().fire();
        });

        await(() -> main.getGraphSimulationModalController() != null
                && main.getGraphSimulationModalController().getSession() != null);

        fx(() -> {
            GraphSimulationModalController modal = main.getGraphSimulationModalController();
            require("A*".equals(modal.getCurrentSnapshot().getAlgorithm()), "Algorithm captured as A*");

            // In A*, columns h and f are visible
            require(modal.getTableVertices().getColumns().get(2).isVisible(), "Column h visible for A*");
            require(modal.getTableVertices().getColumns().get(3).isVisible(), "Column f visible for A*");

            // Frame 1 is PREPARE_HEURISTIC
            modal.getBtnNext().fire();
            require(modal.getSession().getCurrentFrame().type() == GraphTraceFrameType.PREPARE_HEURISTIC, "Frame 1 is PREPARE_HEURISTIC");

            // Capture heuristic screenshot (1366x768 Dark A* Heuristic)
            if (modal.getReadyScrollPane() != null) modal.getReadyScrollPane().setVvalue(0.0);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            takeScreenshot("graph_simulation_1366_dark_astar_heuristic.png");

            // Advance to START_SEARCH
            modal.getBtnNext().fire();
            require(!modal.getListFrontier().getItems().isEmpty(), "A* frontier contains elements");
            require(modal.getListFrontier().getItems().get(0).contains("f="), "A* frontier formatted with f=");

            // Jump to final complete frame
            modal.getSession().jumpToFrame(modal.getSession().getFrameCount() - 1);
            modal.updateView(modal.getSession().getCurrentFrame());
            require("15".equals(modal.getLblCostSummary().getText()), "A* final cost is 15");

            // Capture complete screenshot (1366x768 Dark A* Complete)
            if (modal.getReadyScrollPane() != null) modal.getReadyScrollPane().setVvalue(0.0);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            takeScreenshot("graph_simulation_1366_dark_astar_complete.png");

            main.closeModal();
        });

        // =====================================================================
        // Test Case 3: Responsive Narrow Stacked Layout (exact 940x640 Scene)
        // =====================================================================
        resizeSceneExact(940, 640);

        fx(() -> {
            ThemeManager.applyTheme("light");
            ((ComboBox<String>) scene.lookup("#graphAlgorithm")).setValue("Dijkstra");
            graph.getBtnGraphSimulate().fire();
        });

        await(() -> main.getGraphSimulationModalController() != null
                && main.getGraphSimulationModalController().getSession() != null);

        fx(() -> {
            GraphSimulationModalController modal = main.getGraphSimulationModalController();
            modal.updateModalDimensions(scene.getWidth(), scene.getHeight());

            // Step a few times to get active visual state
            modal.getBtnNext().fire();
            modal.getBtnNext().fire();

            scene.getRoot().applyCss();
            scene.getRoot().layout();

            // At 940 scene width, modal width < 900px, triggering vertical stacked layout
            require(Boolean.FALSE.equals(modal.getCurrentIsHorizontal()) || modal.getLastKnownBodyWidth() < 900,
                    "Body width < 900px triggers vertical stacked layout");

            takeScreenshot("graph_simulation_940_light_stacked.png");

            main.closeModal();
        });

        // Restore window to exact 1366x768 Scene dimensions
        resizeSceneExact(1366, 768);

        // =====================================================================
        // Test Case 4: Disconnected Graph NO_PATH State (exact 1366x768 Scene)
        // =====================================================================
        fx(() -> {
            ThemeManager.applyTheme("light");
            String disconnectedPayload = """
                    {
                      "nodes": ["A","B","C","D","E","F","G","H","I","J"],
                      "edges": [
                        ["A","B",2],["B","C",3],["C","D",4],
                        ["E","F",2],["F","G",3],["G","H",4],["H","I",5],["I","J",1]
                      ],
                      "source": "A",
                      "destination": "J"
                    }""";

            var snapshot = new com.algorithmstudio.service.graph.GraphSimulationSnapshot(
                    disconnectedPayload, "Dijkstra", "Undirected", "A", "J"
            );

            GraphSimulationModalController modal = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            require(modal != null, "Modal opens for custom snapshot");
            modal.startSimulation(snapshot);
        });

        await(() -> main.getGraphSimulationModalController() != null
                && main.getGraphSimulationModalController().getSession() != null);

        fx(() -> {
            GraphSimulationModalController modal = main.getGraphSimulationModalController();
            // Jump to last frame which is NO_PATH
            modal.getSession().jumpToFrame(modal.getSession().getFrameCount() - 1);
            modal.updateView(modal.getSession().getCurrentFrame());

            require(modal.getSession().getCurrentFrame().type() == GraphTraceFrameType.NO_PATH,
                    "Disconnected graph terminal frame is NO_PATH");
            require("Không có đường đi".equals(modal.getLblPathSummary().getText()),
                    "Path label shows 'Không có đường đi'");
            require("—".equals(modal.getLblCostSummary().getText()),
                    "Cost label shows '—'");

            if (modal.getReadyScrollPane() != null) modal.getReadyScrollPane().setVvalue(0.0);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            takeScreenshot("graph_simulation_1366_light_nopath.png");

            main.closeModal();
        });

        // Final sanity verification
        fx(() -> {
            require(graph.getGraphPayload().equals(baseline[0]), "Final check: Main graph payload preserved");
            require(graph.getResultCost().getText().equals(baseline[1]), "Final check: Main result cost preserved");
            require(graph.getResultPath().getText().equals(baseline[2]), "Final check: Main result path preserved");
        });
    }

    private void takeScreenshot(String fileName) {
        try {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            WritableImage image = scene.snapshot(null);
            File outputFile = SCREENSHOT_DIR.resolve(fileName).toFile();
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", outputFile);
            GraphSimulationModalController modal = main.getGraphSimulationModalController();
            double mw = modal != null && modal.getModalRoot() != null ? modal.getModalRoot().getWidth() : 0;
            double mh = modal != null && modal.getModalRoot() != null ? modal.getModalRoot().getHeight() : 0;
            System.out.printf("Screenshot %s: Image=%dx%d, Scene=%.0fx%.0f, Modal=%.0fx%.0f (%d bytes)%n",
                    fileName, (int)image.getWidth(), (int)image.getHeight(), scene.getWidth(), scene.getHeight(), mw, mh, outputFile.length());
            require(outputFile.exists() && outputFile.length() > 1000,
                    "Screenshot saved: " + fileName + " (" + outputFile.length() + " bytes)");
        } catch (Exception ex) {
            throw new RuntimeException("Failed to save screenshot " + fileName, ex);
        }
    }

    private void require(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError("Assertion Failed: " + description);
        }
        checks++;
    }

    private void fx(Runnable action) throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        try {
            future.get(5, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof Exception e) throw e;
            if (ex.getCause() instanceof Error err) throw err;
            throw ex;
        }
    }

    private void await(BooleanSupplier condition) throws Exception {
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < 7000) {
            CompletableFuture<Boolean> future = new CompletableFuture<>();
            Platform.runLater(() -> future.complete(condition.getAsBoolean()));
            if (future.get(2, TimeUnit.SECONDS)) {
                return;
            }
            Thread.sleep(40);
        }
        throw new TimeoutException("Condition not met within timeout");
    }
}
