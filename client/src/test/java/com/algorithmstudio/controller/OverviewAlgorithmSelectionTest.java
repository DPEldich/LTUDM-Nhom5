package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ToggleButton;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verification test suite for Task TQ-01:
 * - Overview FXML loading & clean bindings
 * - Graph and CPU algorithm selectors containing exactly supported algorithms
 * - Complete coverage of all supported selections and no-autoselection loss
 * - Responsive grid stacking behavior based on container width
 * - PROOF: Navigation transmits algorithm to Graph & CPU screens (initial and cached)
 *   WITHOUT submitting calculation/scheduling or leaving an active background task
 * - Section 2 ("Run IT, NOW!") sample exploration navigation without modifying algorithm
 */
public class OverviewAlgorithmSelectionTest {

    private static final List<Throwable> uncaughtExceptions = new CopyOnWriteArrayList<>();
    private static Thread.UncaughtExceptionHandler previousHandler;

    @BeforeAll
    static void setupFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Already started
        }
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

    @Test
    @DisplayName("TQ-01: overview.fxml loads cleanly with real controller, no legacy node bindings")
    void testOverviewFxmlLoadsCleanly() throws Exception {
        CompletableFuture<Object[]> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/overview.fxml"));
                Parent root = loader.load();
                OverviewController controller = loader.getController();
                future.complete(new Object[]{root, controller});
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });

        Object[] res = future.get(5, TimeUnit.SECONDS);
        assertNotNull(res[0], "Overview root must not be null");
        assertNotNull(res[1], "OverviewController must be instantiated");
        assertTrue(res[1] instanceof OverviewController);
    }

    @Test
    @DisplayName("TQ-01: Selectors display all supported algorithms, verify all selections and no-autoselection loss")
    void testSupportedAlgorithmsInSelectors() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/overview.fxml"));
                loader.load();
                OverviewController controller = loader.getController();

                // 1. Graph Selector verification
                ComboBox<String> graphCombo = controller.getComboGraphAlgorithm();
                assertNotNull(graphCombo, "Graph ComboBox selector must exist");
                assertEquals(List.of("Dijkstra", "A*"), graphCombo.getItems(),
                        "Graph selector must contain exactly the supported algorithms: Dijkstra, A*");
                assertEquals("Dijkstra", controller.getSelectedGraphAlgorithm(),
                        "Default graph algorithm must be Dijkstra");

                // Test switching graph algorithm
                controller.setSelectedGraphAlgorithm("A*");
                assertEquals("A*", controller.getSelectedGraphAlgorithm());
                controller.setSelectedGraphAlgorithm("Dijkstra");
                assertEquals("Dijkstra", controller.getSelectedGraphAlgorithm());

                // 2. CPU Selector verification
                assertNotNull(controller.getGridCpuAlgorithms(), "CPU algorithm grid must exist");
                assertNotNull(controller.getBtnAlgFcfs(), "FCFS toggle must exist");
                assertNotNull(controller.getBtnAlgSjf(), "SJF toggle must exist");
                assertNotNull(controller.getBtnAlgPriority(), "Priority toggle must exist");
                assertNotNull(controller.getBtnAlgRr(), "RR toggle must exist");
                assertNotNull(controller.getBtnAlgSrtf(), "SRTF toggle must exist");
                assertNotNull(controller.getBtnAlgMlfq(), "MLFQ toggle must exist");

                assertEquals("RR", controller.getSelectedCpuAlgorithm(),
                        "Default CPU algorithm must be RR");

                // Test ALL supported CPU algorithm selections
                String[] supportedCpu = {"FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ"};
                ToggleButton[] toggles = {
                        controller.getBtnAlgFcfs(),
                        controller.getBtnAlgSjf(),
                        controller.getBtnAlgPriority(),
                        controller.getBtnAlgRr(),
                        controller.getBtnAlgSrtf(),
                        controller.getBtnAlgMlfq()
                };

                for (int i = 0; i < supportedCpu.length; i++) {
                    String alg = supportedCpu[i];
                    ToggleButton targetToggle = toggles[i];

                    controller.setSelectedCpuAlgorithm(alg);
                    assertEquals(alg, controller.getSelectedCpuAlgorithm(), "Algorithm must be " + alg);
                    assertTrue(targetToggle.isSelected(), targetToggle.getText() + " must be selected");

                    // Ensure single-selection: all other toggles must NOT be selected
                    for (int j = 0; j < toggles.length; j++) {
                        if (i != j) {
                            assertFalse(toggles[j].isSelected(), toggles[j].getText() + " must not be selected");
                        }
                    }

                    // Test NO-AUTOSELECTION LOSS: attempting to untoggle an active button must be prevented
                    targetToggle.fire();
                    assertTrue(targetToggle.isSelected(), "Active toggle " + alg + " must remain selected after click (no selection loss)");
                }

                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });

        future.get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("TQ-01: Responsive stacking switches layout based on container width (< 820px)")
    void testResponsiveStacking() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/overview.fxml"));
                loader.load();
                OverviewController controller = loader.getController();

                // Default desktop width (e.g. 1100px)
                controller.updateLayoutResponsiveness(1100.0);
                assertFalse(controller.isLayoutStacked(), "Wide desktop layout must not be stacked");

                // Compact width below threshold (e.g. 700px)
                controller.updateLayoutResponsiveness(700.0);
                assertTrue(controller.isLayoutStacked(), "Layout below 820px must be stacked vertically");

                // Return to wide width
                controller.updateLayoutResponsiveness(850.0);
                assertFalse(controller.isLayoutStacked(), "Layout >= 820px must restore side-by-side arrangement");

                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });

        future.get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("TQ-01: PROOF: Navigation transmits algorithm WITHOUT auto-calculation or active task (initial & cached)")
    void testAlgorithmPropagationAndNoAutoCalculation() throws Exception {
        CompletableFuture<MainController> mainFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                AppState.getInstance().resetForTesting();
                AppState.getInstance().setCurrentUser(new User("demouser", "", "Demo User", "other", null));
                AppState.getInstance().setCurrentTheme("light");

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                MainController mainCtrl = loader.getController();
                mainFuture.complete(mainCtrl);
            } catch (Throwable t) {
                mainFuture.completeExceptionally(t);
            }
        });

        MainController mainController = mainFuture.get(5, TimeUnit.SECONDS);

        try {
            // -------------------------------------------------------------------------
            // 1. Initial navigation to Graph from Overview with A* selected
            // -------------------------------------------------------------------------
            CompletableFuture<Void> initialGraphFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    mainController.showView("overview");
                    OverviewController ovCtrl = (OverviewController) mainController.getController("overview");
                    assertNotNull(ovCtrl, "OverviewController must exist");

                    ovCtrl.setSelectedGraphAlgorithm("A*");
                    ovCtrl.getBtnOpenGraph().fire();

                    GraphController gc = (GraphController) mainController.getController("graph");
                    assertNotNull(gc, "GraphController must be loaded");

                    assertEquals("A*", gc.getSelectedAlgorithm(),
                            "GraphController must receive A* algorithm selected from Overview");

                    // PROOF: No calculation submitted, no active task running, controller not busy
                    assertNull(gc.getActiveTask(),
                            "GraphController must NOT submit calculation or have an active task on initial overview navigation");
                    assertFalse(gc.isBusy(),
                            "GraphController must not be busy on initial overview navigation");

                    initialGraphFuture.complete(null);
                } catch (Throwable t) {
                    initialGraphFuture.completeExceptionally(t);
                }
            });
            initialGraphFuture.get(5, TimeUnit.SECONDS);

            // -------------------------------------------------------------------------
            // 2. Initial navigation to CPU from Overview with Priority selected
            // -------------------------------------------------------------------------
            CompletableFuture<Void> initialCpuFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    mainController.showView("overview");
                    OverviewController ovCtrl = (OverviewController) mainController.getController("overview");
                    assertNotNull(ovCtrl);

                    ovCtrl.setSelectedCpuAlgorithm("Priority");
                    ovCtrl.getBtnOpenCpu().fire();

                    CpuController cc = (CpuController) mainController.getController("cpu");
                    assertNotNull(cc, "CpuController must be loaded");

                    assertEquals("Priority", cc.getSelectedAlgorithm(),
                            "CpuController must receive Priority algorithm selected from Overview");

                    // PROOF: No scheduling submitted, no active task running, controller not busy
                    assertNull(cc.getActiveTask(),
                            "CpuController must NOT submit scheduling or have an active task on initial overview navigation");
                    assertFalse(cc.isBusy(),
                            "CpuController must not be busy on initial overview navigation");

                    initialCpuFuture.complete(null);
                } catch (Throwable t) {
                    initialCpuFuture.completeExceptionally(t);
                }
            });
            initialCpuFuture.get(5, TimeUnit.SECONDS);

            // -------------------------------------------------------------------------
            // 3. CACHED screen navigation: Return to Overview, change algorithms, re-navigate
            // -------------------------------------------------------------------------
            CompletableFuture<Void> cachedNavFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    // Navigate to Graph with Dijkstra
                    mainController.showView("overview");
                    OverviewController ovCtrl = (OverviewController) mainController.getController("overview");
                    assertNotNull(ovCtrl);

                    ovCtrl.setSelectedGraphAlgorithm("Dijkstra");
                    ovCtrl.getBtnOpenGraph().fire();

                    GraphController cachedGc = (GraphController) mainController.getController("graph");
                    assertEquals("Dijkstra", cachedGc.getSelectedAlgorithm(),
                            "Cached GraphController must be updated to Dijkstra upon re-navigation");
                    assertNull(cachedGc.getActiveTask(),
                            "Cached GraphController must NOT have active task on re-navigation from overview");
                    assertFalse(cachedGc.isBusy(),
                            "Cached GraphController must not be busy on re-navigation from overview");

                    // Navigate to CPU with SRTF
                    mainController.showView("overview");
                    ovCtrl.setSelectedCpuAlgorithm("SRTF");
                    ovCtrl.getBtnOpenCpu().fire();

                    CpuController cachedCc = (CpuController) mainController.getController("cpu");
                    assertEquals("SRTF", cachedCc.getSelectedAlgorithm(),
                            "Cached CpuController must be updated to SRTF upon re-navigation");
                    assertNull(cachedCc.getActiveTask(),
                            "Cached CpuController must NOT have active task on re-navigation from overview");
                    assertFalse(cachedCc.isBusy(),
                            "Cached CpuController must not be busy on re-navigation from overview");

                    cachedNavFuture.complete(null);
                } catch (Throwable t) {
                    cachedNavFuture.completeExceptionally(t);
                }
            });
            cachedNavFuture.get(5, TimeUnit.SECONDS);

            // -------------------------------------------------------------------------
            // 4. Section 2 ("Run IT, NOW!") buttons navigate without altering existing selection
            // -------------------------------------------------------------------------
            CompletableFuture<Void> section2NavFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    // Set distinct manual selections
                    GraphController gc = (GraphController) mainController.getController("graph");
                    gc.setSelectedAlgorithm("A*");

                    CpuController cc = (CpuController) mainController.getController("cpu");
                    cc.setSelectedAlgorithm("MLFQ");

                    // Navigate from Overview Section 2 to Graph
                    mainController.showView("overview");
                    OverviewController ovCtrl = (OverviewController) mainController.getController("overview");

                    ovCtrl.getBtnRunItGraph().fire();
                    assertEquals("graph", AppState.getInstance().getCurrentView());
                    assertEquals("A*", gc.getSelectedAlgorithm(),
                            "Section 2 'Run IT, NOW!' button must not overwrite Graph screen's current algorithm");
                    assertNull(gc.getActiveTask(),
                            "Section 2 navigation must not submit calculation");

                    // Navigate from Overview Section 2 to CPU
                    mainController.showView("overview");
                    ovCtrl.getBtnRunItCpu().fire();
                    assertEquals("cpu", AppState.getInstance().getCurrentView());
                    assertEquals("MLFQ", cc.getSelectedAlgorithm(),
                            "Section 2 'Run IT, NOW!' button must not overwrite CPU screen's current algorithm");
                    assertNull(cc.getActiveTask(),
                            "Section 2 navigation must not submit scheduling");

                    section2NavFuture.complete(null);
                } catch (Throwable t) {
                    section2NavFuture.completeExceptionally(t);
                }
            });
            section2NavFuture.get(5, TimeUnit.SECONDS);

        } finally {
            CompletableFuture<Void> disposeFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                mainController.disposePermanently();
                AppState.getInstance().setCurrentUser(null);
                disposeFuture.complete(null);
            });
            disposeFuture.get(5, TimeUnit.SECONDS);
        }
    }
}
