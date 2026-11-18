package com.algorithmstudio.controller;

import com.algorithmstudio.component.GraphLayoutFactory;
import com.algorithmstudio.component.GraphLayoutSnapshot;
import com.algorithmstudio.model.*;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.cpu.CpuSchedulingEngine;
import com.algorithmstudio.service.cpu.CpuSimulationSnapshot;
import com.algorithmstudio.service.cpu.CpuSimulationTrace;
import com.algorithmstudio.service.graph.GraphShortestPathEngine;
import com.algorithmstudio.service.graph.GraphSimulationSnapshot;
import com.algorithmstudio.service.graph.GraphTrace;
import com.algorithmstudio.service.graph.GraphTraceOptions;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Labeled;
import javafx.scene.effect.BoxBlur;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused verification tests for SIM-APPEARANCE-01:
 * - Application shell blur behind overlay while Graph/CPU simulation is open.
 * - Foreground simulation modal remains sharp (no blur on modal container or scene root).
 * - Narrowly scoped dimming around 25% (simulation-backdrop) scoped away from other modals.
 * - Exact restoration of previous shell effect on all exit paths (normal close, Escape, modal replacement, dispose, session changes).
 * - Idempotent cleanup: sentinel effect preserved across simulation, ordinary modals, and disposal.
 * - Direct CPU<->Graph switching clears owners and preserves original shell effect across round-trip.
 * - Simulation shells match workspace backgrounds in light and dark themes.
 * - ComboBox speed values (0.5×, 1.0×, 2.0×) render completely without truncation.
 * - Real JavaFX visual capture generation under target/simulation-appearance with valid trace fixtures.
 */
public class SimulationModalAppearanceTest {

    private Stage testStage;

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    @AfterEach
    void tearDown() throws Exception {
        runOnFx(() -> {
            if (testStage != null) {
                testStage.close();
                testStage = null;
            }
            AppState.getInstance().resetForTesting();
            AppState.getInstance().setCurrentUser(new User("tester", "pass", "Test User", "other", null));
            ThemeManager.setScene(null);
        });
    }

    @FunctionalInterface
    interface FxAction {
        void run() throws Throwable;
    }

    private static void runOnFx(FxAction action) throws Exception {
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
        try {
            future.get(10, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException ee) {
            if (ee.getCause() instanceof Exception e) throw e;
            throw new RuntimeException(ee.getCause());
        }
    }

    static class DummyAlgorithmClient implements AlgorithmClient {
        @Override
        public GraphResponse solveShortestPath(GraphRequest request) {
            return new GraphResponse("Dijkstra", List.of("A", "L"), List.of(), "A", "L", List.of("A", "L"), 10);
        }

        @Override
        public CpuResponse scheduleCpu(CpuRequest request) {
            return new CpuResponse("RR", 2, List.of(new GanttSegment("P1", 0, 4)), List.of(), 5.0, 10.0, 1.0, 4);
        }
    }

    private MainController loadMainController(double width, double height, String theme) throws Exception {
        CompletableFuture<MainController> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                AppState.getInstance().resetForTesting();
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                AppState.getInstance().setCurrentUser(new User("tester", "pass", "Test User", "other", null));
                AppState.getInstance().setCurrentTheme(theme);

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                StackPane root = loader.load();
                MainController controller = loader.getController();

                GraphWorkspaceManager graphMgr = controller.getGraphWorkspaceManager();
                if (graphMgr != null) {
                    graphMgr.setControllerFactory(type -> {
                        if (type == GraphController.class) {
                            GraphController gc = new GraphController();
                            gc.setValidationServiceForTesting(req -> List.of());
                            gc.setAlgorithmClientForTesting(new DummyAlgorithmClient());
                            return gc;
                        }
                        try {
                            return type.getDeclaredConstructor().newInstance();
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    });
                }

                CpuWorkspaceManager cpuMgr = controller.getCpuWorkspaceManager();
                if (cpuMgr != null) {
                    cpuMgr.setControllerFactory(type -> {
                        if (type == CpuController.class) {
                            CpuController cc = new CpuController();
                            cc.setValidationServiceForTesting(req -> List.of());
                            cc.setAlgorithmClientForTesting(new DummyAlgorithmClient());
                            return cc;
                        }
                        try {
                            return type.getDeclaredConstructor().newInstance();
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    });
                }

                testStage = new Stage();
                Scene scene = new Scene(root, width, height);
                testStage.setScene(scene);
                testStage.show();
                testStage.requestFocus();
                ThemeManager.setScene(scene);
                future.complete(controller);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        return future.get(8, TimeUnit.SECONDS);
    }

    private static GraphTrace createSampleGraphTrace() {
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F");
        List<Object[]> edges = List.of(
                new Object[]{"A", "B", 4},
                new Object[]{"A", "C", 2},
                new Object[]{"B", "D", 5},
                new Object[]{"C", "E", 3},
                new Object[]{"D", "F", 2},
                new Object[]{"E", "F", 4}
        );
        GraphRequest req = new GraphRequest("Dijkstra", "Undirected", "A", "F", nodes, edges);
        return new GraphShortestPathEngine().solveWithTrace(req, GraphTraceOptions.defaults());
    }

    private static CpuSimulationTrace createSampleCpuTrace() throws Exception {
        CpuRequest req = new CpuRequest("RR", 2, "Lower number = higher priority", List.of(
                new ProcessTask("P1", 0, 7, 1),
                new ProcessTask("P2", 2, 4, 2),
                new ProcessTask("P3", 4, 3, 3)
        ));
        CpuSimulationTrace trace = new CpuSchedulingEngine().scheduleWithTrace(req);
        assertNotNull(trace, "CPU trace must not be null");
        assertNotNull(trace.getFrames(), "CPU trace frames must not be null");
        assertFalse(trace.getFrames().isEmpty(), "CPU trace frames must be non-empty");
        return trace;
    }

    private static File getTargetOutputDir() {
        File dir = new File("target/simulation-appearance");
        if (!dir.exists()) {
            dir = new File("../target/simulation-appearance");
        }
        dir.mkdirs();
        return dir;
    }

    private static void assertModalSurface(Region surface, String theme) {
        Region reference = new Region();
        reference.getStyleClass().add("auth-glass-card");
        Region workspace = new Region();
        workspace.getStyleClass().add("graph-workspace");
        StackPane referenceRoot = new StackPane(reference, workspace);
        referenceRoot.getStyleClass().add("theme-" + theme);
        Scene referenceScene = new Scene(referenceRoot, 200, 120);
        referenceScene.getStylesheets().setAll(ThemeManager.getThemeStylesheets(theme));
        referenceRoot.applyCss();
        referenceRoot.layout();

        assertTrue(surface.getStyleClass().contains("auth-glass-card"));
        Region backgroundReference = workspace;
        assertEquals(backgroundReference.getBackground().getFills().size(), surface.getBackground().getFills().size());
        for (int i = 0; i < backgroundReference.getBackground().getFills().size(); i++) {
            assertEquals(backgroundReference.getBackground().getFills().get(i).getFill(),
                    surface.getBackground().getFills().get(i).getFill(), "Modal background matches its reference surface");
        }
        assertEquals(reference.getBorder().getStrokes().get(0).getTopStroke(),
                surface.getBorder().getStrokes().get(0).getTopStroke(), "Reflective glass edge matches authentication");
        assertEquals(1, surface.getOpacity(), 0.001, "Modal content stays fully opaque");
        for (Node node : surface.lookupAll(".simulation-table .table-cell")) {
            Region cell = (Region) node;
            for (var stroke : cell.getBorder().getStrokes()) {
                assertEquals(Color.TRANSPARENT, stroke.getRightStroke(), "Simulation cells have no vertical dividers");
                assertEquals(Color.TRANSPARENT, stroke.getLeftStroke(), "Simulation cells have no vertical dividers");
            }
        }
        List<String> sections = surface.getStyleClass().contains("comparison-modal-root")
                ? List.of(".comparison-header")
                : List.of(".simulation-header", ".simulation-footer");
        for (String section : sections) {
            Region region = (Region) surface.lookup(section);
            assertNotNull(region);
            for (var fill : region.getBackground().getFills()) {
                assertEquals(Color.TRANSPARENT, fill.getFill(), "Header and footer reveal the shared modal surface");
            }
        }
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Graph simulation applies blur to shell, leaves popup sharp, and clears on close")
    void testGraphSimulationAppliesBlurAndDimming() throws Exception {
        MainController main = loadMainController(1360, 880, "light");

        runOnFx(() -> {
            assertNotNull(main.getPrimaryShell(), "Primary shell must have fx:id injected");
            assertNull(main.getPrimaryShell().getEffect(), "Primary shell must have no blur initially");
            assertFalse(main.isSimulationBlurActive(), "Simulation blur flag must be false initially");

            GraphSimulationModalController modal = main.openGraphSimulationModal(new Button());
            assertNotNull(modal, "Graph simulation modal must be loaded");
            assertTrue(main.isGraphSimulationModalActive(), "Graph simulation modal must be active");
            assertTrue(main.isSimulationBlurActive(), "Simulation blur flag must be active");

            // Verify blur effect on shell
            assertTrue(main.getPrimaryShell().getEffect() instanceof GaussianBlur,
                    "Primary shell must have GaussianBlur effect applied");
            // Verify overlay has narrowly scoped 25% dimming class
            assertTrue(main.getModalOverlay().getStyleClass().contains("simulation-backdrop"),
                    "modalOverlay must have simulation-backdrop class applied");
            // Verify popup container itself is sharp (no blur on modalCardContainer or scene root)
            assertNull(main.getModalCardContainer().getEffect(),
                    "modalCardContainer must NOT have blur effect; popup must remain sharp");
            assertNull(main.getModalOverlay().getScene().getRoot().getEffect(),
                    "Scene root must NOT have blur effect");

            // Fast forward transition to deterministic completion without sleeps
            main.finishSimulationBlurTransition();
            GaussianBlur blur = (GaussianBlur) main.getPrimaryShell().getEffect();
            assertEquals(18.0, blur.getRadius(), 0.01, "Target blur radius must be 18.0px");

            // Normal close
            main.closeModal();
            assertFalse(main.isGraphSimulationModalActive(), "Graph modal must be closed");
            assertFalse(main.isSimulationBlurActive(), "Simulation blur must be inactive");
            assertNull(main.getPrimaryShell().getEffect(), "Primary shell effect must be restored to null");
            assertFalse(main.getModalOverlay().getStyleClass().contains("simulation-backdrop"),
                    "simulation-backdrop class must be removed from modalOverlay");
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: CPU simulation applies blur to shell and restores on close")
    void testCpuSimulationAppliesBlurAndDimming() throws Exception {
        MainController main = loadMainController(1360, 880, "dark");

        runOnFx(() -> {
            CpuSimulationModalController modal = main.openCpuSimulationModal(new Button());
            assertNotNull(modal, "CPU simulation modal must be loaded");
            assertTrue(main.isCpuSimulationModalActive(), "CPU simulation modal must be active");
            assertTrue(main.isSimulationBlurActive(), "Simulation blur flag must be active");

            assertTrue(main.getPrimaryShell().getEffect() instanceof GaussianBlur,
                    "Primary shell must have GaussianBlur effect");
            assertTrue(main.getModalOverlay().getStyleClass().contains("simulation-backdrop"),
                    "modalOverlay must have simulation-backdrop class");
            assertNull(main.getModalCardContainer().getEffect(), "Modal card container must not be blurred");

            main.finishSimulationBlurTransition();
            GaussianBlur blur = (GaussianBlur) main.getPrimaryShell().getEffect();
            assertEquals(18.0, blur.getRadius(), 0.01, "Target blur radius must be 18.0px");

            main.closeModal();
            assertFalse(main.isCpuSimulationModalActive());
            assertFalse(main.isSimulationBlurActive());
            assertNull(main.getPrimaryShell().getEffect());
            assertFalse(main.getModalOverlay().getStyleClass().contains("simulation-backdrop"));
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Prior custom shell effect is preserved and restored exactly")
    void testPreviousShellEffectRestoredExactly() throws Exception {
        MainController main = loadMainController(1360, 880, "light");

        runOnFx(() -> {
            BoxBlur customEffect = new BoxBlur(4.0, 4.0, 2);
            main.getPrimaryShell().setEffect(customEffect);
            assertSame(customEffect, main.getPrimaryShell().getEffect());

            main.openGraphSimulationModal(new Button());
            assertTrue(main.getPrimaryShell().getEffect() instanceof GaussianBlur,
                    "Simulation blur must replace custom effect during modal presentation");

            main.closeModal();
            assertSame(customEffect, main.getPrimaryShell().getEffect(),
                    "Exact prior effect instance must be restored upon modal close");
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Idempotent cleanup: sentinel BoxBlur preserved across simulation, ordinary modal, and dispose")
    void testSentinelEffectPreservedAcrossSimulationOrdinaryModalAndDispose() throws Exception {
        MainController main = loadMainController(1360, 880, "light");

        runOnFx(() -> {
            BoxBlur sentinel = new BoxBlur(5.0, 5.0, 2);
            main.getPrimaryShell().setEffect(sentinel);
            assertSame(sentinel, main.getPrimaryShell().getEffect());

            // 1. Open simulation modal
            main.openGraphSimulationModal(new Button());
            assertTrue(main.isSimulationBlurActive());
            assertTrue(main.getPrimaryShell().getEffect() instanceof GaussianBlur);

            // 2. Close simulation modal -> restores sentinel exactly
            main.closeModal();
            assertFalse(main.isSimulationBlurActive());
            assertSame(sentinel, main.getPrimaryShell().getEffect(),
                    "Sentinel effect must be restored after simulation modal close");

            // 3. Open ordinary modal (non-simulation dialog)
            main.openApiModal();
            assertTrue(main.getModalOverlay().isVisible());
            assertFalse(main.isSimulationBlurActive());
            assertSame(sentinel, main.getPrimaryShell().getEffect(),
                    "Sentinel effect must NOT be overwritten when ordinary modal opens");

            // 4. Close ordinary modal -> clearSimulationAppearance is idempotent
            main.closeModal();
            assertFalse(main.getModalOverlay().isVisible());
            assertFalse(main.isSimulationBlurActive());
            assertSame(sentinel, main.getPrimaryShell().getEffect(),
                    "Sentinel effect must remain the SAME instance after ordinary modal close");

            // 5. Dispose permanently -> cleanup is idempotent and does not erase sentinel
            main.disposePermanently();
            assertSame(sentinel, main.getPrimaryShell().getEffect(),
                    "Sentinel effect must remain the exact SAME instance after disposal");
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Disposal with no simulation ever opened preserves existing shell effect")
    void testDisposalWithNoSimulationEverOpenedPreservesExistingEffect() throws Exception {
        MainController main = loadMainController(1360, 880, "dark");

        runOnFx(() -> {
            BoxBlur sentinel = new BoxBlur(3.0, 3.0, 1);
            main.getPrimaryShell().setEffect(sentinel);
            assertSame(sentinel, main.getPrimaryShell().getEffect());

            main.disposePermanently();
            assertSame(sentinel, main.getPrimaryShell().getEffect(),
                    "Sentinel effect must be preserved when disposePermanently is called without prior simulation");
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Direct CPU->Graph switch clears cpuSimulationModalOwner and round trip preserves shell effect")
    void testDirectCpuToGraphSwitchClearsOwnerAndRoundTripPreservesShellEffect() throws Exception {
        MainController main = loadMainController(1360, 880, "light");

        runOnFx(() -> {
            BoxBlur sentinel = new BoxBlur(4.0, 4.0, 2);
            main.getPrimaryShell().setEffect(sentinel);

            Object dummyOwner = new Object();
            CpuSimulationModalController cpuModal = main.openCpuSimulationModal(new Button(), dummyOwner);
            assertNotNull(cpuModal);
            assertTrue(main.isCpuSimulationModalActive());
            assertSame(dummyOwner, main.getCpuSimulationModalOwner(), "CPU simulation owner must match dummyOwner");
            assertTrue(main.isSimulationBlurActive());

            // Switch directly to Graph simulation: bypasses closeModal, clears owner and leaves blur active
            GraphSimulationModalController graphModal = main.openGraphSimulationModal(new Button());
            assertNotNull(graphModal);
            assertFalse(main.isCpuSimulationModalActive(), "CPU simulation modal must be inactive");
            assertTrue(main.isGraphSimulationModalActive(), "Graph simulation modal must be active");
            assertNull(main.getCpuSimulationModalOwner(),
                    "MainController.cpuSimulationModalOwner must be null immediately after Graph replaces CPU");
            assertTrue(main.isSimulationBlurActive(), "Simulation blur must remain active during direct switch");

            // Switch back to CPU simulation (round trip)
            Object roundTripOwner = new Object();
            CpuSimulationModalController cpuModal2 = main.openCpuSimulationModal(new Button(), roundTripOwner);
            assertNotNull(cpuModal2);
            assertFalse(main.isGraphSimulationModalActive(), "Graph simulation must be inactive");
            assertTrue(main.isCpuSimulationModalActive(), "CPU simulation must be active again");
            assertSame(roundTripOwner, main.getCpuSimulationModalOwner(), "CPU simulation owner must be updated");
            assertTrue(main.isSimulationBlurActive(), "Simulation blur must remain active across round trip");

            // Close modal
            main.closeModal();
            assertFalse(main.isCpuSimulationModalActive());
            assertNull(main.getCpuSimulationModalOwner());
            assertFalse(main.isSimulationBlurActive());
            assertSame(sentinel, main.getPrimaryShell().getEffect(),
                    "Original sentinel shell effect must be preserved and restored after round trip switch");
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Replacement by non-simulation modal removes blur and simulation dimming")
    void testReplacementByNonSimulationModalRemovesBlurAndDimming() throws Exception {
        MainController main = loadMainController(1360, 880, "light");

        runOnFx(() -> {
            main.openGraphSimulationModal(new Button());
            assertTrue(main.isSimulationBlurActive());
            assertTrue(main.getModalOverlay().getStyleClass().contains("simulation-backdrop"));

            // Open an ordinary API dialog
            main.openApiModal();
            assertFalse(main.isGraphSimulationModalActive(), "Graph simulation must be closed");
            assertTrue(main.getModalOverlay().isVisible(), "Ordinary modal must be active");

            // Simulation blur and simulation-only dimming must be cleared
            assertFalse(main.isSimulationBlurActive(), "Simulation blur must be inactive");
            assertNull(main.getPrimaryShell().getEffect(), "Primary shell effect must be null");
            assertFalse(main.getModalOverlay().getStyleClass().contains("simulation-backdrop"),
                    "simulation-backdrop must NOT remain on non-simulation modal");
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Escape key dismisses active simulation modal and restores shell effect")
    void testEscapeKeyDismissesModalAndRestoresBlur() throws Exception {
        MainController main = loadMainController(1360, 880, "light");

        runOnFx(() -> {
            main.openGraphSimulationModal(new Button());
            assertTrue(main.isGraphSimulationModalActive());
            assertTrue(main.isSimulationBlurActive());

            // Send Escape key event to scene
            KeyEvent escapeEvent = new KeyEvent(
                    KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false
            );
            main.getModalOverlay().getScene().getRoot().fireEvent(escapeEvent);

            assertFalse(main.isGraphSimulationModalActive(), "Escape must dismiss modal");
            assertFalse(main.isSimulationBlurActive(), "Simulation blur must be cleared on Escape");
            assertNull(main.getPrimaryShell().getEffect(), "Primary shell blur must be removed");
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Disposal / window teardown clears blur cleanly")
    void testDisposalTeardownClearsBlur() throws Exception {
        MainController main = loadMainController(1360, 880, "dark");

        runOnFx(() -> {
            main.openCpuSimulationModal(new Button());
            assertTrue(main.isSimulationBlurActive());

            main.disposePermanently();
            assertFalse(main.isSimulationBlurActive(), "Blur flag must be reset on disposal");
            assertNull(main.getPrimaryShell().getEffect(), "Shell effect must be cleared on disposal");
            assertFalse(main.getModalOverlay().getStyleClass().contains("simulation-backdrop"));
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Session / authentication invalidation clears simulation and blur")
    void testAuthenticationSessionChangeClearsSimulationAndBlur() throws Exception {
        MainController main = loadMainController(1360, 880, "light");

        runOnFx(() -> {
            main.openGraphSimulationModal(new Button());
            assertTrue(main.isGraphSimulationModalActive());
            assertTrue(main.isSimulationBlurActive());

            // Invalidate user session
            AppState.getInstance().setCurrentUser(null);

            assertFalse(main.isGraphSimulationModalActive(), "Simulation must close when user session is invalidated");
            assertFalse(main.isSimulationBlurActive(), "Blur must be removed upon session invalidation");
            assertNull(main.getPrimaryShell().getEffect());
            assertFalse(main.getModalOverlay().getStyleClass().contains("simulation-backdrop"));
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Interrupted entry transition restores previous effect cleanly")
    void testInterruptedTransitionRestoredCleanly() throws Exception {
        MainController main = loadMainController(1360, 880, "light");

        runOnFx(() -> {
            BoxBlur custom = new BoxBlur(3, 3, 1);
            main.getPrimaryShell().setEffect(custom);

            // Open modal: starts 160ms transition from 0 to 18px
            main.openGraphSimulationModal(new Button());
            assertTrue(main.isSimulationBlurActive());

            // Immediately close without waiting for transition to finish
            main.closeModal();

            assertFalse(main.isSimulationBlurActive());
            assertSame(custom, main.getPrimaryShell().getEffect(),
                    "Interrupted transition must safely stop timeline and restore previous effect");
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Repeated open does not accumulate or leak blur")
    void testRepeatedOpenDoesNotAccumulateOrLeakBlur() throws Exception {
        MainController main = loadMainController(1360, 880, "light");

        runOnFx(() -> {
            main.openGraphSimulationModal(new Button());
            main.finishSimulationBlurTransition();

            // Re-call open while already open
            main.openGraphSimulationModal(new Button());
            assertTrue(main.isSimulationBlurActive());

            main.closeModal();
            assertFalse(main.isSimulationBlurActive());
            assertNull(main.getPrimaryShell().getEffect());
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Verify simulation scoped styling, brighter light surfaces, speed combo complete values and no footer hint")
    void testSimulationStyleScopedAwayFromOtherModals() throws Exception {
        MainController main = loadMainController(1360, 880, "light");

        runOnFx(() -> {
            // 1. Open an ordinary API dialog to inspect its unchanged styling
            main.openApiModal();
            assertFalse(main.getModalCardContainer().getChildren().isEmpty());
            Scene scene = main.getModalOverlay().getScene();
            scene.getRoot().applyCss();
            scene.getRoot().layout();

            assertFalse(main.getModalOverlay().getStyleClass().contains("simulation-backdrop"),
                    "Non-simulation modal must NOT have simulation-backdrop class");
            main.closeModal();

            // 2. Open Graph simulation modal
            GraphSimulationModalController graphModal = main.openGraphSimulationModal(new Button());
            assertNotNull(graphModal);

            GraphTrace trace = createSampleGraphTrace();
            List<String> nodes = List.of("A", "B", "C", "D", "E", "F");
            GraphLayoutSnapshot layout = GraphLayoutFactory.createInitialLayout(nodes, 1L);
            GraphSimulationSnapshot snapshot = new GraphSimulationSnapshot("{}", "Dijkstra", "Undirected", "A", "F");
            graphModal.setReadyState(snapshot, trace, layout);

            scene.getRoot().applyCss();
            scene.getRoot().layout();

            // Check simulation-backdrop applied
            assertTrue(main.getModalOverlay().getStyleClass().contains("simulation-backdrop"),
                    "modalOverlay must have simulation-backdrop for simulation modal");

            // Check that inner simulation card resolves brighter surface (#FAFAFB) than standard light surface (#F3F3F3)
            Region simCard = (Region) main.getModalOverlay().lookup(".simulation-card");
            assertNotNull(simCard, "Inner simulation card must be present");
            assertNotNull(simCard.getBackground(), "Simulation card must have computed background");
            Color simCardFill = (Color) simCard.getBackground().getFills().get(0).getFill();
            Color standardLightSurface = Color.web("#F3F3F3");
            assertTrue(simCardFill.getRed() > standardLightSurface.getRed(),
                    "Light simulation card surface (" + simCardFill + ") must be brighter than standard light surface (#F3F3F3)");

            // Check footer hint label is completely absent (prior footer fix preserved)
            assertNull(main.getModalOverlay().lookup("#lblFooterHint"),
                    "Footer hint label #lblFooterHint must remain completely absent (prior fix preserved)");

            // Check speed combo sizing and rendered values 0.5×, 1.0×, 2.0×
            ComboBox<String> graphSpeed = graphModal.getCmbSpeed();
            assertNotNull(graphSpeed, "Graph simulation speed combo must be present");
            assertTrue(graphSpeed.getItems().containsAll(List.of("0.5×", "1.0×", "2.0×")),
                    "Speed combo items must contain 0.5×, 1.0×, 2.0×");

            for (String speed : List.of("0.5×", "1.0×", "2.0×")) {
                graphSpeed.setValue(speed);
                scene.getRoot().applyCss();
                scene.getRoot().layout();

                assertEquals(speed, graphSpeed.getValue(), "Speed value must be set to " + speed);
                double prefW = graphSpeed.getPrefWidth() > 0 ? graphSpeed.getPrefWidth() : graphSpeed.prefWidth(-1);
                double minW = graphSpeed.getMinWidth() > 0 ? graphSpeed.getMinWidth() : graphSpeed.minWidth(-1);
                assertTrue(prefW >= 108.0, "Speed combo prefWidth must be at least 108px, actual: " + prefW);
                assertTrue(minW >= 108.0, "Speed combo minWidth must be at least 108px, actual: " + minW);

                Node cellNode = graphSpeed.lookup(".list-cell");
                if (cellNode instanceof Labeled labeled && labeled.getText() != null && !labeled.getText().isBlank()) {
                    assertEquals(speed, labeled.getText(), "Rendered speed text must be complete");
                    assertFalse(labeled.getText().contains("..."), "Rendered speed text must not be truncated with ellipsis");
                }
            }
            main.closeModal();
        });
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Dark simulation matches workspace background and preserves readable inner cards")
    void testSimulationMatchesWorkspaceInDarkTheme() throws Exception {
        MainController main = loadMainController(1360, 880, "dark");

        runOnFx(() -> {
            Scene scene = main.getModalOverlay().getScene();

            // 1. Inspect normal modal surface in dark theme
            main.openApiModal();
            assertFalse(main.getModalCardContainer().getChildren().isEmpty());
            scene.getRoot().applyCss();
            scene.getRoot().layout();

            Region normalCard = (Region) main.getModalCardContainer().getChildren().get(0);
            assertNotNull(normalCard, "Normal modal card must be present");
            assertNotNull(normalCard.getBackground(), "Normal modal card must have background");
            Color normalDarkFill = (Color) normalCard.getBackground().getFills().get(0).getFill();
            assertEquals(1, normalDarkFill.getOpacity(), 0.001, "Ordinary dialogs keep their opaque surface");
            main.closeModal();

            // 2. Inspect CPU simulation modal in dark theme
            CpuSimulationModalController cpuModal = main.openCpuSimulationModal(new Button());
            assertNotNull(cpuModal);

            CpuSimulationTrace trace = createSampleCpuTrace();
            cpuModal.setReadyState(trace.getSnapshot(), trace);

            scene.getRoot().applyCss();
            scene.getRoot().layout();

            // The shell matches the workspace, while data cards retain their readable surface.
            Region simRoot = (Region) main.getModalOverlay().lookup(".simulation-modal-root");
            assertNotNull(simRoot, "Simulation modal root must be present");
            assertNotNull(simRoot.getBackground(), "Simulation modal root must have background");
            assertModalSurface(simRoot, "dark");

            // Check inner simulation card resolves brighter (#2E2E31) than standard dark surface (#252526)
            Region simCard = (Region) main.getModalOverlay().lookup(".simulation-card");
            assertNotNull(simCard, "Inner simulation card must be present");
            assertNotNull(simCard.getBackground(), "Simulation card must have background");
            Color simDarkCardFill = (Color) simCard.getBackground().getFills().get(0).getFill();
            Color standardDarkSurface = Color.web("#252526");

            assertTrue(simDarkCardFill.getRed() > standardDarkSurface.getRed(),
                    "Dark simulation card (" + simDarkCardFill + ") must resolve brighter than standard dark surface (#252526)");

            // Check footer hint is absent
            assertNull(main.getModalOverlay().lookup("#lblFooterHint"),
                    "Footer hint label must be absent in CPU simulation modal");

            // Check CPU speed combo rendered complete values
            ComboBox<String> cpuSpeed = cpuModal.getCmbSpeed();
            assertNotNull(cpuSpeed, "CPU speed combo must be present");
            assertTrue(cpuSpeed.getItems().containsAll(List.of("0.5×", "1.0×", "2.0×")));

            for (String speed : List.of("0.5×", "1.0×", "2.0×")) {
                cpuSpeed.setValue(speed);
                scene.getRoot().applyCss();
                scene.getRoot().layout();

                assertEquals(speed, cpuSpeed.getValue());
                double prefW = cpuSpeed.getPrefWidth() > 0 ? cpuSpeed.getPrefWidth() : cpuSpeed.prefWidth(-1);
                double minW = cpuSpeed.getMinWidth() > 0 ? cpuSpeed.getMinWidth() : cpuSpeed.minWidth(-1);
                assertTrue(prefW >= 108.0, "CPU speed combo prefWidth must be >= 108px");
                assertTrue(minW >= 108.0, "CPU speed combo minWidth must be >= 108px");

                Node cellNode = cpuSpeed.lookup(".list-cell");
                if (cellNode instanceof Labeled labeled && labeled.getText() != null && !labeled.getText().isBlank()) {
                    assertEquals(speed, labeled.getText());
                    assertFalse(labeled.getText().contains("..."));
                }
            }

            main.closeModal();
        });
    }

    @Test
    @DisplayName("Comparison popup has no footer or dividers and keeps all six result rows reachable")
    void testComparisonGlassAndResultsAtDesktopAndCompactSizes() throws Exception {
        for (String theme : List.of("light", "dark")) {
            for (int width : List.of(1360, 960)) {
                int height = width == 1360 ? 880 : 640;
                MainController main = loadMainController(width, height, theme);
                try {
                    runOnFx(() -> {
                        main.showView("cpu");
                        CpuComparisonModalController modal = main.openCpuComparisonModal(new Button());
                        assertNotNull(modal);
                        assertEquals(List.of(modal.getBtnCloseHeader()), modal.getFocusableControls());
                        var snapshot = com.algorithmstudio.service.cpu.CpuComparisonSnapshot.captureFromCanonicalJson("""
                                [
                                  {"name":"P1","arrival":0,"burst":5,"priority":2},
                                  {"name":"P2","arrival":1,"burst":3,"priority":1},
                                  {"name":"P3","arrival":2,"burst":6,"priority":4},
                                  {"name":"P4","arrival":3,"burst":2,"priority":3}
                                ]
                                """);
                        var result = new com.algorithmstudio.service.cpu.DefaultCpuComparisonService().compare(snapshot);
                        modal.setReadyState(snapshot, result);
                        main.finishSimulationBlurTransition();
                        Scene scene = main.getModalOverlay().getScene();
                        scene.getRoot().applyCss();
                        scene.getRoot().layout();
                        scene.snapshot(null);
                        assertModalSurface(modal.getModalRoot(), theme);
                        assertTrue(main.getPrimaryShell().getEffect() instanceof GaussianBlur);
                        assertTrue(main.getModalOverlay().getStyleClass().contains("glass-modal-backdrop"));
                        assertNull(modal.getModalRoot().lookup("#iconModalHead"));
                        assertNull(modal.getModalRoot().lookup("#lblModalSubtitle"));
                        assertNull(modal.getModalRoot().lookup(".comparison-title"));
                        assertNull(modal.getModalRoot().lookup(".comparison-config-strip"));
                        assertNull(modal.getModalRoot().lookup(".comparison-footer"));
                        assertTrue(modal.getModalRoot().lookupAll(".comparison-separator").isEmpty());
                        assertEquals(6, modal.getTableComparison().getItems().size());
                        assertEquals(6, modal.getRowsWaitContainer().getChildren().size());
                        assertEquals(6, modal.getRowsTurnaroundContainer().getChildren().size());
                        assertEquals(List.of(modal.getBtnCloseHeader(), modal.getTableComparison()), modal.getFocusableControls());
                        Region header = (Region) modal.getModalRoot().lookup("#modalHeader");
                        assertTrue(header.getHeight() <= 48, "Results get a compact header containing only close");
                        assertNotNull(modal.getBtnCloseHeader().getGraphic());
                        var scroll = modal.getReadyScrollPane();
                        var table = modal.getTableComparison();
                        assertEquals(42, table.getFixedCellSize(), 0.01);
                        for (Node node : table.lookupAll(".badge-rank-1, .badge-rank-other")) {
                            Labeled badge = (Labeled) node;
                            assertTrue(badge.getText().matches("#[1-6]"));
                            assertEquals(15, badge.getFont().getSize(), 0.01);
                        }
                        assertTrue(modal.getModalRoot().lookupAll(".comparison-best-badge").isEmpty());
                        assertTrue(modal.getModalRoot().lookupAll(".badge-container").isEmpty());
                        for (var rows : List.of(modal.getRowsWaitContainer(), modal.getRowsTurnaroundContainer())) {
                            boolean waitMetric = rows == modal.getRowsWaitContainer();
                            for (int i = 0; i < result.getChartEntries().size(); i++) {
                                var entry = result.getChartEntries().get(i);
                                Node row = rows.getChildren().get(i);
                                boolean best = waitMetric ? entry.isBestWait() : entry.isBestTurnaround();
                                assertEquals(best, row.getStyleClass().contains("best-algorithm"));
                                Labeled name = (Labeled) row.lookup(".alg-name-label");
                                assertEquals(best ? 16 : 13, name.getFont().getSize(), 0.01);
                                if (best) {
                                    assertEquals("Consolas", name.getFont().getFamily());
                                    assertTrue(name.getFont().getStyle().contains("Bold"));
                                    assertTrue(name.getFont().getStyle().contains("Italic"));
                                }
                            }
                        }
                        for (Node node : table.lookupAll(".table-cell")) {
                            var cell = (javafx.scene.control.TableCell<?, ?>) node;
                            if (cell.isEmpty()) continue;
                            assertTrue(cell.getBorder() == null || cell.getBorder().getStrokes().stream()
                                    .allMatch(stroke -> stroke.getWidths().getRight() == 0),
                                    "Ranking cells must have no vertical dividers");
                            if (cell.getTableColumn().getText().startsWith("Avg")) {
                                assertEquals(javafx.geometry.Pos.CENTER, cell.getAlignment());
                                assertEquals(17, cell.getFont().getSize(), 0.01);
                                var entry = (CpuAlgorithmMetricEntry) cell.getTableRow().getItem();
                                assertEquals(entry.getRank() == 1, cell.getFont().getStyle().contains("Bold"),
                                        "Only the best-ranked algorithms have bold numeric values");
                            }
                        }
                        var viewport = scroll.lookup(".viewport");
                        assertTrue(modal.getModalRoot().getHeight() <= height * 0.92 + 1,
                                "Comparison popup keeps space above and below at compact sizes");
                        if (width == 1360) {
                            assertTrue(modal.getModalRoot().localToScene(modal.getModalRoot().getLayoutBounds()).getMaxY()
                                            - table.localToScene(table.getBoundsInLocal()).getMaxY() <= 24,
                                    "Desktop popup fits its results without unused space below the table");
                            assertTrue(table.localToScene(table.getBoundsInLocal()).getMaxY()
                                            <= viewport.localToScene(viewport.getBoundsInLocal()).getMaxY() + 1,
                                    "All six ranking rows fit without a footer covering the desktop results");
                        }
                        scroll.setVvalue(1);
                        scene.getRoot().layout();
                        assertTrue(table.localToScene(table.getBoundsInLocal()).getMaxY()
                                        <= viewport.localToScene(viewport.getBoundsInLocal()).getMaxY() + 1,
                                "The last ranking row remains reachable at every window size");
                        scroll.setVvalue(0);
                        scene.getRoot().layout();
                        File file = new File(getTargetOutputDir(), "comparison-glass-" + theme + "-" + width + ".png");
                        ImageIO.write(SwingFXUtils.fromFXImage(scene.snapshot(null), null), "png", file);
                        if (width == 1360) {
                            modal.getBtnCloseHeader().fire();
                        } else {
                            modal.getModalRoot().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                                    false, false, false, false));
                        }
                        assertFalse(main.isCpuComparisonModalActive());
                        assertFalse(main.getModalOverlay().getStyleClass().contains("glass-modal-backdrop"));
                        assertNull(main.getPrimaryShell().getEffect());
                    });
                } finally {
                    runOnFx(() -> {
                        main.disposePermanently();
                        if (testStage != null) { testStage.close(); testStage = null; }
                    });
                }
            }
        }
    }

    @Test
    @DisplayName("SIM-APPEARANCE-01: Generate real JavaFX visual previews in Light and Dark at desktop and compact dimensions")
    void testCaptureVisualPreviews() throws Exception {
        File outDir = getTargetOutputDir();

        // 1. Graph simulation Light Desktop (1360x880)
        captureGraphPreview(1360, 880, "light", new File(outDir, "graph-simulation-light-desktop.png"));

        // 2. Graph simulation Dark Desktop (1360x880)
        captureGraphPreview(1360, 880, "dark", new File(outDir, "graph-simulation-dark-desktop.png"));

        // 3. Graph simulation Light Compact (960x640)
        captureGraphPreview(960, 640, "light", new File(outDir, "graph-simulation-light-compact.png"));

        // 4. CPU simulation Light Desktop (1360x880)
        captureCpuPreview(1360, 880, "light", new File(outDir, "cpu-simulation-light-desktop.png"));

        // 5. CPU simulation Dark Desktop (1360x880)
        captureCpuPreview(1360, 880, "dark", new File(outDir, "cpu-simulation-dark-desktop.png"));

        // 6. CPU simulation Light Compact (960x640)
        captureCpuPreview(960, 640, "light", new File(outDir, "cpu-simulation-light-compact.png"));

        // 7. CPU simulation Dark Compact (960x640)
        captureCpuPreview(960, 640, "dark", new File(outDir, "cpu-simulation-dark-compact.png"));

        // Verify files exist and are non-empty
        assertTrue(new File(outDir, "graph-simulation-light-desktop.png").length() > 1000);
        assertTrue(new File(outDir, "graph-simulation-dark-desktop.png").length() > 1000);
        assertTrue(new File(outDir, "graph-simulation-light-compact.png").length() > 1000);
        assertTrue(new File(outDir, "cpu-simulation-light-desktop.png").length() > 1000);
        assertTrue(new File(outDir, "cpu-simulation-dark-desktop.png").length() > 1000);
        assertTrue(new File(outDir, "cpu-simulation-light-compact.png").length() > 1000);
        assertTrue(new File(outDir, "cpu-simulation-dark-compact.png").length() > 1000);
    }

    private void captureGraphPreview(double width, double height, String theme, File targetFile) throws Exception {
        MainController main = loadMainController(width, height, theme);
        runOnFx(() -> {
            try {
                main.showView("graph");
                GraphSimulationModalController modal = main.openGraphSimulationModal(new Button());
                assertNotNull(modal);

                // Populate with sample graph algorithm trace fixture
                Node overview = modal.getModalRoot().lookup("#overviewBar");
                Node header = modal.getModalRoot().lookup("#modalHeader");
                assertNotNull(overview);
                assertSame(header, overview.getParent(), "Graph summary belongs to the fixed header");
                assertFalse(overview.isVisible(), "Loading must not show stale replay statistics");
                assertNull(modal.getModalRoot().lookup("#lblModalTitle"));
                assertNull(modal.getModalRoot().lookup("#lblModalSubtitle"));
                assertNull(modal.getModalRoot().lookup("#iconModalHead"));
                GraphTrace trace = createSampleGraphTrace();
                List<String> nodes = List.of("A", "B", "C", "D", "E", "F");
                GraphLayoutSnapshot layout = GraphLayoutFactory.createInitialLayout(nodes, 1L);
                GraphSimulationSnapshot snapshot = new GraphSimulationSnapshot("{}", "Dijkstra", "Undirected", "A", "F");
                modal.setReadyState(snapshot, trace, layout);
                assertTrue(overview.isVisible());

                main.finishSimulationBlurTransition();

                Scene scene = main.getModalOverlay().getScene();
                scene.getRoot().applyCss();
                scene.getRoot().layout();

                assertModalSurface(modal.getModalRoot(), theme);
                var overviewBounds = overview.localToScene(overview.getLayoutBounds());
                var closeBounds = modal.getBtnCloseHeader().localToScene(modal.getBtnCloseHeader().getLayoutBounds());
                assertTrue(overviewBounds.getMaxX() <= closeBounds.getMinX(), "Wrapped summary must leave space for close");
                double headerY = header.localToScene(header.getLayoutBounds()).getMinY();
                modal.getReadyScrollPane().setVvalue(1);
                scene.getRoot().layout();
                assertEquals(headerY, header.localToScene(header.getLayoutBounds()).getMinY(), 0.1);
                modal.getReadyScrollPane().setVvalue(0);
                scene.getRoot().layout();
                SnapshotParameters params = new SnapshotParameters();
                WritableImage image = scene.snapshot(null);

                boolean written = ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", targetFile);
                assertTrue(written, "ImageIO must write " + targetFile.getName());
                System.out.println("Captured visual preview: " + targetFile.getAbsolutePath());
            } catch (Exception e) {
                throw new RuntimeException(e);
            } finally {
                main.closeModal();
                if (testStage != null) {
                    testStage.close();
                    testStage = null;
                }
            }
        });
    }

    private void captureCpuPreview(double width, double height, String theme, File targetFile) throws Exception {
        MainController main = loadMainController(width, height, theme);
        runOnFx(() -> {
            try {
                main.showView("cpu");
                CpuSimulationModalController modal = main.openCpuSimulationModal(new Button());
                assertNotNull(modal);

                // Populate with sample cpu algorithm trace fixture
                Node overview = modal.getModalRoot().lookup("#overviewBar");
                Node header = modal.getModalRoot().lookup("#modalHeader");
                assertNotNull(overview);
                assertSame(header, overview.getParent(), "CPU summary belongs to the fixed header");
                assertFalse(overview.isVisible(), "Loading must not show stale replay statistics");
                assertNull(modal.getModalRoot().lookup("#lblModalTitle"));
                assertNull(modal.getModalRoot().lookup("#lblModalSubtitle"));
                assertNull(modal.getModalRoot().lookup("#iconModalHead"));
                CpuSimulationTrace trace = createSampleCpuTrace();
                assertNotNull(trace, "CPU trace must not be null");
                assertNotNull(trace.getSnapshot(), "CPU snapshot must not be null");
                assertFalse(trace.getFrames().isEmpty(), "CPU trace frames must not be empty");

                modal.setReadyState(trace.getSnapshot(), trace);
                assertNotNull(modal.getSession(), "CPU replay session must be initialized");
                assertNotNull(modal.getCurrentTrace(), "CPU current trace must not be null");
                assertFalse(modal.getCurrentTrace().getFrames().isEmpty(), "CPU modal frames must not be empty");
                assertTrue(modal.getReadyScrollPane().isVisible(), "CPU readyScrollPane must be visible");
                assertFalse(modal.getLoadingView().isVisible(), "CPU loadingView must not be visible");
                assertFalse(modal.getErrorView().isVisible(), "CPU errorView must not be visible");
                assertTrue(overview.isVisible());

                main.finishSimulationBlurTransition();

                Scene scene = main.getModalOverlay().getScene();
                scene.getRoot().applyCss();
                scene.getRoot().layout();

                assertModalSurface(modal.getModalRoot(), theme);
                var overviewBounds = overview.localToScene(overview.getLayoutBounds());
                var closeBounds = modal.getBtnCloseHeader().localToScene(modal.getBtnCloseHeader().getLayoutBounds());
                assertTrue(overviewBounds.getMaxX() <= closeBounds.getMinX(), "CPU summary leaves room for close");
                double headerY = header.localToScene(header.getLayoutBounds()).getMinY();
                modal.getReadyScrollPane().setVvalue(1);
                scene.getRoot().layout();
                assertEquals(headerY, header.localToScene(header.getLayoutBounds()).getMinY(), 0.1);
                modal.getReadyScrollPane().setVvalue(0);
                scene.getRoot().layout();
                SnapshotParameters params = new SnapshotParameters();
                WritableImage image = scene.snapshot(null);

                boolean written = ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", targetFile);
                assertTrue(written, "ImageIO must write " + targetFile.getName());
                System.out.println("Captured visual preview: " + targetFile.getAbsolutePath());
                modal.setErrorState(new IllegalArgumentException("Fixture validation error"));
                assertFalse(overview.isVisible(), "Errors must hide previous replay statistics");
            } catch (Exception e) {
                throw new RuntimeException(e);
            } finally {
                main.closeModal();
                if (testStage != null) {
                    testStage.close();
                    testStage = null;
                }
            }
        });
    }
}
