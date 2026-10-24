package com.algorithmstudio.controller;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Visual verification test & screenshot capture runner for CPU-MULTIWINDOW-01:
 * Generates high-fidelity visual evidence across themes and viewport breakpoints:
 * 1. Desktop Light (1366x768) - All 3 tabs open, Tab 1 active, + button disabled with tooltip
 * 2. Desktop Dark (1366x768) - All 3 tabs open, Tab 2 active, + button disabled
 * 3. Small Viewport Light (1024x640) - 3 tabs with long renamed titles, Trial badge visible, measured collapsed sidebar, Tab 3 active showing ellipsis
 * 4. Narrow Viewport Dark (960x640) - 3 tabs with long renamed titles, Trial badge visible, collapsed sidebar, Tab 2 active
 * 5. Desktop Light Single Workspace (1366x768) - 1 tab open, close button hidden, + button enabled
 * 6. Desktop Dark Trial Mode (1366x768) - Trial badge visible in topbar, tabs bar adjacent, trial locked actions
 */
public class CpuMultiwindowVisualCaptureTest {

    private static final List<Throwable> uncaughtExceptions = new CopyOnWriteArrayList<>();
    private static Thread.UncaughtExceptionHandler previousHandler;

    private static Stage testStage;

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> uncaughtExceptions.add(e));
    }

    @AfterAll
    static void verifyNoUnhandledFxExceptions() {
        try {
            assertTrue(uncaughtExceptions.isEmpty(), () -> "Detected unhandled exceptions: " + uncaughtExceptions);
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previousHandler);
        }
    }

    @AfterEach
    void tearDown() {
        try {
            assertTrue(uncaughtExceptions.isEmpty(), () -> "Detected unhandled exceptions: " + uncaughtExceptions);
        } finally {
            uncaughtExceptions.clear();
            AppState.getInstance().resetForTesting();
            AppState.getInstance().setCurrentUser(new User("tester", "pass", "Tester", "other", null));
            AppState.getInstance().setCurrentTheme("light");
            AppState.getInstance().setSidebarCollapsed(false);
            ThemeManager.setScene(null);
        }
    }

    private static File getScreenshotsDir() {
        File dir = new File("docs/ui/cpu-multiwindow/screenshots");
        if (!dir.isAbsolute() && !dir.exists()) {
            File alt = new File("../docs/ui/cpu-multiwindow/screenshots");
            if (alt.exists() || new File("../docs").exists()) {
                dir = alt;
            }
        }
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    static class DeterministicCpuClient implements AlgorithmClient {
        @Override
        public GraphResponse solveShortestPath(GraphRequest request) {
            return new GraphResponse("Dijkstra", List.of("A", "L"), List.of(), "A", "L", List.of("A", "L"), 10);
        }

        @Override
        public CpuResponse scheduleCpu(CpuRequest request) {
            List<ProcessMetric> metrics = List.of(
                    new ProcessMetric("P1", 0, 5, 2, 5, 0),
                    new ProcessMetric("P2", 1, 3, 1, 8, 4),
                    new ProcessMetric("P3", 2, 6, 4, 14, 6),
                    new ProcessMetric("P4", 3, 2, 3, 16, 11),
                    new ProcessMetric("P5", 5, 4, 2, 20, 11),
                    new ProcessMetric("P6", 6, 5, 1, 25, 14)
            );
            List<GanttSegment> segments = List.of(
                    new GanttSegment("P1", 0, 5),
                    new GanttSegment("P2", 5, 8),
                    new GanttSegment("P3", 8, 14),
                    new GanttSegment("P4", 14, 16),
                    new GanttSegment("P5", 16, 20),
                    new GanttSegment("P6", 20, 25)
            );
            return new CpuResponse(request != null ? request.getAlgorithm() : "RR", 3, segments, metrics, 7.67, 14.67, 0.24, 25);
        }
    }

    private static void applyDeterministicCompletedResult(CpuController controller, String algorithm) {
        List<ProcessMetric> metrics = List.of(
                new ProcessMetric("P1", 0, 5, 2, 5, 0),
                new ProcessMetric("P2", 1, 3, 1, 8, 4),
                new ProcessMetric("P3", 2, 6, 4, 14, 6),
                new ProcessMetric("P4", 3, 2, 3, 16, 11),
                new ProcessMetric("P5", 5, 4, 2, 20, 11),
                new ProcessMetric("P6", 6, 5, 1, 25, 14)
        );
        List<GanttSegment> segments = List.of(
                new GanttSegment("P1", 0, 5),
                new GanttSegment("P2", 5, 8),
                new GanttSegment("P3", 8, 14),
                new GanttSegment("P4", 14, 16),
                new GanttSegment("P5", 16, 20),
                new GanttSegment("P6", 20, 25)
        );
        CpuResponse response = new CpuResponse(algorithm, 3, segments, metrics, 7.67, 14.67, 0.24, 25);
        try {
            var method = CpuController.class.getDeclaredMethod("applyResponse", CpuResponse.class);
            method.setAccessible(true);
            method.invoke(controller, response);
            var busyField = CpuController.class.getDeclaredField("busy");
            busyField.setAccessible(true);
            busyField.set(controller, false);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void configureControllerFactory(MainController main) {
        CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
        if (mgr != null) {
            mgr.setControllerFactory(type -> {
                if (type == CpuController.class) {
                    CpuController cc = new CpuController(new DeterministicCpuClient());
                    cc.setValidationServiceForTesting(p -> List.of());
                    return cc;
                }
                try {
                    return type.getDeclaredConstructor().newInstance();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        }
    }

    private static Scene saveSnapshot(Parent root, int width, int height, String theme, String filename) throws IOException {
        Scene scene = new Scene(root, width, height);
        ThemeManager.setScene(scene);
        AppState.getInstance().setCurrentTheme(theme);
        ThemeManager.applyTheme(theme);

        if (testStage == null) {
            testStage = new Stage();
        }
        testStage.setScene(scene);
        testStage.setWidth(width);
        testStage.setHeight(height);
        testStage.show();

        root.resizeRelocate(0, 0, width, height);
        root.applyCss();
        root.layout();

        // Double layout pulse for complete CSS cascade and chart sizing
        root.applyCss();
        root.layout();

        SnapshotParameters params = new SnapshotParameters();
        WritableImage image = root.snapshot(params, null);

        File outFile = new File(getScreenshotsDir(), filename);
        boolean success = ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", outFile);
        if (!success) {
            throw new IOException("Failed to save image to " + outFile.getAbsolutePath());
        }
        System.out.println("Saved visual evidence: " + outFile.getAbsolutePath());
        return scene;
    }

    @Test
    @DisplayName("Generate visual evidence screenshots for CPU-MULTIWINDOW-01")
    void testGenerateVisualEvidenceScreenshots() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                // 1. Desktop Light (1366x768) - All 3 tabs, Tab 1 active, + disabled
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().setCurrentUser(new User("demouser", "pass", "Demo User", "other", null));
                    AppState.getInstance().setCurrentTheme("light");

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();
                    configureControllerFactory(main);
                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("cpu");
                        CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                        CpuWorkspace ws1 = mgr.getActiveWorkspace();

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws2 = mgr.createWorkspace(null); // CPU 2

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws3 = mgr.createWorkspace(null); // CPU 3

                        mgr.selectWorkspace(ws1); // Select Tab 1
                        CpuController cc1 = ws1.getController();
                        applyDeterministicCompletedResult(cc1, "RR");
                        assertTrue(!cc1.isBusy(), "Controller must not be busy");
                        assertNotNull(cc1.getCurrentResponse(), "Current response must not be null");
                        assertEquals(6, cc1.getTableCpu().getItems().size(), "Table must have 6 rows");
                        assertEquals(6, cc1.getGanttChartPane().getTrack().getChildren().size(), "Gantt chart must have 6 blocks");

                        saveSnapshot(root, 1366, 768, "light", "01_desktop_light_1366x768_all_3_tabs.png");
                    } finally {
                        main.disposePermanently();
                    }
                }

                // 2. Desktop Dark (1366x768) - All 3 tabs, Tab 2 active, + disabled
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().setCurrentUser(new User("demouser", "pass", "Demo User", "other", null));
                    AppState.getInstance().setCurrentTheme("dark");

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();
                    configureControllerFactory(main);
                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("cpu");
                        CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                        CpuWorkspace ws1 = mgr.getActiveWorkspace();

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws2 = mgr.createWorkspace(null); // CPU 2

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws3 = mgr.createWorkspace(null); // CPU 3

                        mgr.selectWorkspace(ws2); // Select Tab 2
                        CpuController cc2 = ws2.getController();
                        applyDeterministicCompletedResult(cc2, "RR");
                        assertTrue(!cc2.isBusy(), "Controller must not be busy");
                        assertNotNull(cc2.getCurrentResponse(), "Current response must not be null");
                        assertEquals(6, cc2.getTableCpu().getItems().size(), "Table must have 6 rows");
                        assertEquals(6, cc2.getGanttChartPane().getTrack().getChildren().size(), "Gantt chart must have 6 blocks");

                        saveSnapshot(root, 1366, 768, "dark", "02_desktop_dark_1366x768_all_3_tabs.png");
                    } finally {
                        main.disposePermanently();
                    }
                }

                // 3. Small Viewport Light (1024x640) - 3 tabs with long titles, Trial badge visible, measured collapsed sidebar, Tab 3 active showing ellipsis
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().enterTrial();
                    AppState.getInstance().setCurrentTheme("light");
                    AppState.getInstance().setSidebarCollapsed(false);

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();
                    configureControllerFactory(main);
                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("cpu");
                        CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                        CpuWorkspace ws1 = mgr.getActiveWorkspace();
                        ws1.setTitle("Workload Batch High-Priority 2026");

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws2 = mgr.createWorkspace("Interactive Time-Sharing Server Cluster");

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws3 = mgr.createWorkspace("Real-Time Telemetry Processing Engine");

                        mgr.selectWorkspace(ws3); // Select Tab 3 with long title
                        ws3.getTabNode().requestFocus();
                        CpuController cc3 = ws3.getController();
                        applyDeterministicCompletedResult(cc3, "RR");
                        assertTrue(!cc3.isBusy(), "Controller must not be busy");
                        assertNotNull(cc3.getCurrentResponse(), "Current response must not be null");
                        assertEquals(6, cc3.getTableCpu().getItems().size(), "Table must have 6 rows");
                        assertEquals(6, cc3.getGanttChartPane().getTrack().getChildren().size(), "Gantt chart must have 6 blocks");

                        Scene scene = saveSnapshot(root, 1024, 640, "light", "03_small_viewport_light_1024x640_3_long_titles_trial_collapsed.png");

                        // Bounds and clipping assertions
                        Bounds themeBounds = main.getBtnThemeToggle().localToScene(main.getBtnThemeToggle().getBoundsInLocal());
                        assertTrue(themeBounds.getMinX() >= 0, "Theme toggle minX must be >= 0");
                        assertTrue(themeBounds.getMaxX() <= scene.getWidth(), "Theme toggle maxX (" + themeBounds.getMaxX() + ") must be within scene width (1024)");
                        assertTrue(main.getBtnThemeToggle().isVisible(), "Theme toggle must be visible");

                        for (CpuWorkspace ws : mgr.getWorkspaces()) {
                            Button closeBtn = ws.getCloseButton();
                            assertTrue(closeBtn.isVisible(), "Close button must be visible for ws: " + ws.getTitle());
                            Bounds closeBounds = closeBtn.localToScene(closeBtn.getBoundsInLocal());
                            assertTrue(closeBounds.getMinX() > 0, "Close button minX must be > 0: " + closeBounds.getMinX());
                            assertTrue(closeBounds.getMaxX() <= scene.getWidth(), "Close button maxX (" + closeBounds.getMaxX() + ") must be within scene width (1024)");
                        }

                        Bounds addBounds = main.getBtnAddCpuWorkspaceWrapper().localToScene(main.getBtnAddCpuWorkspaceWrapper().getBoundsInLocal());
                        assertTrue(addBounds.getMaxX() <= scene.getWidth(), "+ button wrapper maxX must be within scene width");

                        assertTrue(main.getBadgeTrial().isVisible(), "Trial badge must be visible");
                        Bounds badgeBounds = main.getBadgeTrial().localToScene(main.getBadgeTrial().getBoundsInLocal());
                        assertTrue(badgeBounds.getMaxX() <= scene.getWidth(), "Trial badge maxX must be within scene width");

                        assertTrue(ws3.getTabNode().getStyleClass().contains("cpu-tab-active"), "Active workspace tab must have cpu-tab-active class");
                    } finally {
                        main.disposePermanently();
                    }
                }

                // 4. Narrow Viewport Dark (960x640) - 3 tabs with long titles, Trial badge visible, collapsed sidebar, Tab 2 active
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().enterTrial();
                    AppState.getInstance().setCurrentTheme("dark");
                    AppState.getInstance().setSidebarCollapsed(true);

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();
                    configureControllerFactory(main);
                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("cpu");
                        CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                        CpuWorkspace ws1 = mgr.getActiveWorkspace();
                        ws1.setTitle("Workload Batch High-Priority 2026");

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws2 = mgr.createWorkspace("Interactive Time-Sharing Server Cluster");

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws3 = mgr.createWorkspace("Real-Time Telemetry Processing Engine");

                        mgr.selectWorkspace(ws2); // Select Tab 2 with long title
                        ws2.getTabNode().requestFocus();
                        CpuController cc2 = ws2.getController();
                        applyDeterministicCompletedResult(cc2, "RR");
                        assertTrue(!cc2.isBusy(), "Controller must not be busy");
                        assertNotNull(cc2.getCurrentResponse(), "Current response must not be null");
                        assertEquals(6, cc2.getTableCpu().getItems().size(), "Table must have 6 rows");
                        assertEquals(6, cc2.getGanttChartPane().getTrack().getChildren().size(), "Gantt chart must have 6 blocks");

                        Scene scene = saveSnapshot(root, 960, 640, "dark", "04_small_viewport_dark_960x640_3_long_titles_trial_collapsed.png");

                        // Bounds and clipping assertions at 960 breakpoint
                        Bounds themeBounds = main.getBtnThemeToggle().localToScene(main.getBtnThemeToggle().getBoundsInLocal());
                        assertTrue(themeBounds.getMinX() >= 0, "Theme toggle minX must be >= 0");
                        assertTrue(themeBounds.getMaxX() <= scene.getWidth(), "Theme toggle maxX (" + themeBounds.getMaxX() + ") must be within scene width (960)");
                        assertTrue(main.getBtnThemeToggle().isVisible(), "Theme toggle must be visible");

                        for (CpuWorkspace ws : mgr.getWorkspaces()) {
                            Button closeBtn = ws.getCloseButton();
                            assertTrue(closeBtn.isVisible(), "Close button must be visible for ws: " + ws.getTitle());
                            Bounds closeBounds = closeBtn.localToScene(closeBtn.getBoundsInLocal());
                            assertTrue(closeBounds.getMinX() > 0, "Close button minX must be > 0: " + closeBounds.getMinX());
                            assertTrue(closeBounds.getMaxX() <= scene.getWidth(), "Close button maxX (" + closeBounds.getMaxX() + ") must be within scene width (960)");
                        }

                        Bounds addBounds = main.getBtnAddCpuWorkspaceWrapper().localToScene(main.getBtnAddCpuWorkspaceWrapper().getBoundsInLocal());
                        assertTrue(addBounds.getMaxX() <= scene.getWidth(), "+ button wrapper maxX must be within scene width");

                        assertTrue(main.getBadgeTrial().isVisible(), "Trial badge must be visible");
                        Bounds badgeBounds = main.getBadgeTrial().localToScene(main.getBadgeTrial().getBoundsInLocal());
                        assertTrue(badgeBounds.getMaxX() <= scene.getWidth(), "Trial badge maxX must be within scene width");

                        assertTrue(ws2.getTabNode().getStyleClass().contains("cpu-tab-active"), "Active workspace tab must have cpu-tab-active class");
                    } finally {
                        main.disposePermanently();
                    }
                }

                // 5. Desktop Light Single Workspace (1366x768) - Close button hidden, + enabled
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().setCurrentUser(new User("demouser", "pass", "Demo User", "other", null));
                    AppState.getInstance().setCurrentTheme("light");

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();
                    configureControllerFactory(main);
                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("cpu");
                        CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                        CpuWorkspace ws1 = mgr.getActiveWorkspace();
                        CpuController cc1 = ws1.getController();
                        applyDeterministicCompletedResult(cc1, "RR");
                        assertTrue(!cc1.isBusy(), "Controller must not be busy");
                        assertNotNull(cc1.getCurrentResponse(), "Current response must not be null");
                        assertEquals(6, cc1.getTableCpu().getItems().size(), "Table must have 6 rows");
                        assertEquals(6, cc1.getGanttChartPane().getTrack().getChildren().size(), "Gantt chart must have 6 blocks");

                        saveSnapshot(root, 1366, 768, "light", "05_desktop_light_single_tab_close_hidden.png");
                    } finally {
                        main.disposePermanently();
                    }
                }

                // 6. Desktop Dark Trial Mode (1366x768) - Trial badge visible, tabs adjacent, trial locks
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().enterTrial();
                    AppState.getInstance().setCurrentTheme("dark");

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();
                    configureControllerFactory(main);
                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("cpu");
                        CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        mgr.createWorkspace(null);

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        mgr.createWorkspace(null);

                        CpuController activeCc = mgr.getActiveWorkspace().getController();
                        applyDeterministicCompletedResult(activeCc, "RR");
                        assertTrue(!activeCc.isBusy(), "Controller must not be busy");
                        assertNotNull(activeCc.getCurrentResponse(), "Current response must not be null");
                        assertEquals(6, activeCc.getTableCpu().getItems().size(), "Table must have 6 rows");
                        assertEquals(6, activeCc.getGanttChartPane().getTrack().getChildren().size(), "Gantt chart must have 6 blocks");

                        saveSnapshot(root, 1366, 768, "dark", "06_desktop_dark_trial_mode_with_badge_and_tabs.png");
                    } finally {
                        main.disposePermanently();
                    }
                }

                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            } finally {
                // Ensure complete neutral state restoration even if snapshot fails
                AppState.getInstance().resetForTesting();
                AppState.getInstance().setCurrentUser(new User("tester", "pass", "Tester", "other", null));
                AppState.getInstance().setCurrentTheme("light");
                AppState.getInstance().setSidebarCollapsed(false);
                ThemeManager.setScene(null);
            }
        });

        future.get(25, TimeUnit.SECONDS);

        File dir = getScreenshotsDir();
        assertTrue(new File(dir, "01_desktop_light_1366x768_all_3_tabs.png").exists(), "01 must exist");
        assertTrue(new File(dir, "02_desktop_dark_1366x768_all_3_tabs.png").exists(), "02 must exist");
        assertTrue(new File(dir, "03_small_viewport_light_1024x640_3_long_titles_trial_collapsed.png").exists(), "03 must exist");
        assertTrue(new File(dir, "04_small_viewport_dark_960x640_3_long_titles_trial_collapsed.png").exists(), "04 must exist");
        assertTrue(new File(dir, "05_desktop_light_single_tab_close_hidden.png").exists(), "05 must exist");
        assertTrue(new File(dir, "06_desktop_dark_trial_mode_with_badge_and_tabs.png").exists(), "06 must exist");
    }
}
