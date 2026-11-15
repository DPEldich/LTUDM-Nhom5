package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verification test suite for Task OVERVIEW-NODES:
 * - Overview FXML loading & clean bindings
 * - All 8 algorithm node tiles (Dijkstra, A*, FCFS, SJF, Priority, RR, SRTF, MLFQ)
 *   with distinct Vietnamese hooks, exclusive single-selection, and default Dijkstra
 * - Responsive layout stacking (< 820px)
 * - Navigation via "+ Add" button transmits selection to Graph & CPU workspaces
 *   WITHOUT submitting calculation or leaving an active background task
 * - Section 2 ("CHECK IT OUT") sample exploration navigation preserving target algorithm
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
    @DisplayName("OVERVIEW-NODES: overview.fxml loads cleanly with real controller and feature card")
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

        Parent root = (Parent) res[0];
        assertNotNull(root.lookup("#cardFeature"), "Feature card must exist");
        assertNotNull(root.lookup("#nodeField"), "Node field must exist");
        assertNotNull(root.lookup("#detailPanel"), "Detail panel must exist");
        assertNotNull(root.lookup("#btnAddAlgorithm"), "Add button must exist");
        assertNotNull(root.lookup("#summaryTitle"), "Summary title must exist");
        assertNotNull(root.lookup("#summaryHook"), "Summary hook must exist");
    }

    @Test
    @DisplayName("OVERVIEW-NODES: All 8 nodes and distinct hooks with exclusive selection and default Dijkstra")
    void testEightNodesAndHooksWithExclusiveSelection() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/overview.fxml"));
                Parent root = loader.load();

                ToggleButton btnDijkstra = (ToggleButton) root.lookup("#btnNodeDijkstra");
                ToggleButton btnAstar = (ToggleButton) root.lookup("#btnNodeAstar");
                ToggleButton btnFcfs = (ToggleButton) root.lookup("#btnNodeFcfs");
                ToggleButton btnSjf = (ToggleButton) root.lookup("#btnNodeSjf");
                ToggleButton btnPriority = (ToggleButton) root.lookup("#btnNodePriority");
                ToggleButton btnRr = (ToggleButton) root.lookup("#btnNodeRr");
                ToggleButton btnSrtf = (ToggleButton) root.lookup("#btnNodeSrtf");
                ToggleButton btnMlfq = (ToggleButton) root.lookup("#btnNodeMlfq");

                Label summaryTitle = (Label) root.lookup("#summaryTitle");
                Label summaryHook = (Label) root.lookup("#summaryHook");

                // 1. Initial State: Dijkstra selected by default
                assertTrue(btnDijkstra.isSelected(), "Dijkstra button must be selected by default");
                assertEquals("Dijkstra", summaryTitle.getText());
                assertTrue(summaryHook.getText().contains("Dijkstra luôn xét đỉnh gần nguồn nhất"),
                        "Initial hook must be Dijkstra's Vietnamese hook");

                // 2. All 8 nodes verification
                String[] expectedTitles = {
                        "Dijkstra",
                        "A*",
                        "First Come, First Served",
                        "Shortest Job First",
                        "Priority Scheduling",
                        "Round Robin",
                        "Shortest Remaining Time First",
                        "Multilevel Feedback Queue"
                };
                String[] hookSubstrings = {
                        "Dijkstra luôn xét đỉnh gần nguồn nhất",
                        "A* kết hợp chi phí đã đi",
                        "Tiến trình đến trước được dùng CPU trước",
                        "Khi CPU rảnh, SJF chọn tiến trình",
                        "CPU ưu tiên tiến trình có mức ưu tiên cao nhất",
                        "Mỗi tiến trình nhận một lát thời gian gọi là quantum",
                        "CPU luôn ưu tiên tiến trình còn ít thời gian chạy nhất",
                        "MLFQ xếp tiến trình vào nhiều hàng đợi ưu tiên"
                };
                List<ToggleButton> toggles = List.of(
                        btnDijkstra, btnAstar, btnFcfs, btnSjf,
                        btnPriority, btnRr, btnSrtf, btnMlfq
                );

                for (int i = 0; i < toggles.size(); i++) {
                    String expectedTitle = expectedTitles[i];
                    String expectedHookSnippet = hookSubstrings[i];
                    ToggleButton targetToggle = toggles.get(i);

                    assertNotNull(targetToggle, "Node toggle for " + expectedTitle + " must not be null");

                    // Select algorithm by firing node
                    targetToggle.fire();
                    assertTrue(targetToggle.isSelected(), targetToggle.getText() + " must be selected");
                    assertEquals(expectedTitle, summaryTitle.getText(), "Summary title label must display " + expectedTitle);
                    assertTrue(summaryHook.getText().contains(expectedHookSnippet),
                            "Summary hook must contain snippet for " + expectedTitle);

                    // Exclusive selection invariant: all other 7 nodes must NOT be selected
                    for (int j = 0; j < toggles.size(); j++) {
                        if (i != j) {
                            assertFalse(toggles.get(j).isSelected(), toggles.get(j).getText() + " must not be selected when " + expectedTitle + " is active");
                        }
                    }

                    // Enforce NO-AUTOSELECTION LOSS: untoggle on click/fire must be prevented
                    targetToggle.fire();
                    assertTrue(targetToggle.isSelected(), "Active toggle " + expectedTitle + " must remain selected after click (no selection loss)");
                }

                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });

        future.get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Selection animates names in and out, enlarges the active tile and survives rapid or repeated clicks")
    void testSelectionEmphasisAndShake() throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                Parent root = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/overview.fxml")).load();
                Scene scene = new Scene(root, 1100, 800);
                root.getStyleClass().add("theme-light");
                scene.getStylesheets().setAll(ThemeManager.getThemeStylesheets("light"));
                root.applyCss();
                root.layout();
                List<ToggleButton> tiles = List.of("Dijkstra", "Astar", "Fcfs", "Sjf", "Priority", "Rr", "Srtf", "Mlfq")
                        .stream().map(name -> (ToggleButton) root.lookup("#btnNode" + name)).toList();
                assertNodeEmphasis(tiles, tiles.get(0));
                ToggleButton fcfs = tiles.get(2);
                double fcfsAngle = fcfs.getRotate();
                AtomicBoolean shook = new AtomicBoolean();
                fcfs.rotateProperty().addListener((obs, oldValue, value) -> {
                    if (Math.abs(value.doubleValue() - fcfsAngle) > 0.1) shook.set(true);
                });
                AtomicBoolean nameAppeared = new AtomicBoolean();
                AtomicBoolean nameDisappeared = new AtomicBoolean();
                fcfs.getGraphic().lookup(".algo-node-name").opacityProperty().addListener((obs, before, value) -> {
                    if (value.doubleValue() > 0 && value.doubleValue() < 1) nameAppeared.set(true);
                });
                tiles.get(0).getGraphic().lookup(".algo-node-name").opacityProperty().addListener((obs, before, value) -> {
                    if (value.doubleValue() > 0 && value.doubleValue() < 1) nameDisappeared.set(true);
                });
                fcfs.fire();
                Label title = (Label) root.lookup("#summaryTitle");
                Label hook = (Label) root.lookup("#summaryHook");
                assertEquals(0.0, title.getOpacity(), 0.001, "Title must fade in on selection");
                assertEquals(0.0, hook.getOpacity(), 0.001, "Hook must fade in after the title");
                assertTrue(title.getTranslateY() > 0, "Title must slide into place");
                assertTrue(hook.getTranslateY() > title.getTranslateY(), "Hook has its own motion");
                PauseTransition firstSettle = new PauseTransition(Duration.millis(450));
                firstSettle.setOnFinished(event -> {
                    try {
                        assertTrue(shook.get(), "Click must visibly shake the selected tile");
                        assertTrue(nameAppeared.get(), "Selected name must fade through intermediate opacity");
                        assertTrue(nameDisappeared.get(), "Previous name must fade out through intermediate opacity");
                        assertEquals(fcfsAngle, fcfs.getRotate(), 0.001, "Shake must restore the original tilt");
                        assertNodeEmphasis(tiles, fcfs);
                        assertSummaryMotionSettled(title, hook);
                        assertEquals("First Come, First Served", ((Label) root.lookup("#summaryTitle")).getText());

                        ToggleButton rr = tiles.get(5);
                        double rrAngle = rr.getRotate();
                        AtomicBoolean shookAgain = new AtomicBoolean();
                        rr.rotateProperty().addListener((obs, oldValue, value) -> {
                            if (Math.abs(value.doubleValue() - rrAngle) > 0.1) shookAgain.set(true);
                        });
                        tiles.get(3).fire();
                        rr.fire();
                        tiles.get(6).fire();
                        rr.fire();
                        // A real press on the selected tile must replay the shake without deselecting it.
                        rr.fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                                false, false, false, false, true, false, false, false, false, false, null));
                        assertEquals(0.0, title.getOpacity(), 0.001, "Reselecting must replay the text motion");
                        PauseTransition finalSettle = new PauseTransition(Duration.millis(450));
                        finalSettle.setOnFinished(lastEvent -> {
                            try {
                                root.applyCss();
                                assertNodeEmphasis(tiles, rr);
                                assertSummaryMotionSettled(title, hook);
                                assertTrue(shookAgain.get(), "Repeated clicks must replay the shake");
                                assertEquals(rrAngle, rr.getRotate(), 0.001, "Repeated clicks must not accumulate rotation");
                                assertEquals(fcfsAngle, fcfs.getRotate(), 0.001);
                                assertEquals("Round Robin", ((Label) root.lookup("#summaryTitle")).getText());
                                done.complete(null);
                            } catch (Throwable error) { done.completeExceptionally(error); }
                        });
                        finalSettle.play();
                    } catch (Throwable error) { done.completeExceptionally(error); }
                });
                firstSettle.play();
            } catch (Throwable error) { done.completeExceptionally(error); }
        });
        done.get(5, TimeUnit.SECONDS);
    }

    private static void assertNodeEmphasis(List<ToggleButton> tiles, ToggleButton selected) {
        for (ToggleButton tile : tiles) {
            assertEquals(tile == selected, tile.isSelected());
            assertEquals(1, tile.getOpacity(), 0.001, "Opaque tile surfaces must preserve their palette");
            assertEquals(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY, tile.getContentDisplay());
            var name = tile.getGraphic().lookup(".algo-node-name");
            assertEquals(tile == selected, name.isVisible(), tile.getText() + " name visibility");
            assertEquals(tile == selected ? 1 : 0, name.getOpacity(), 0.001, tile.getText() + " name opacity");
            assertEquals(tile == selected ? 14 : 22, name.getTranslateY(), 0.001);
            assertEquals(tile == selected ? -9 : 0, tile.getGraphic().lookup(".algo-icon").getTranslateY(), 0.001);
            assertFalse(tile.getAccessibleText().isBlank(), "Icon-only tiles must retain accessible names");
            assertNotNull(tile.getTooltip(), "Icon-only tiles must provide the algorithm name on hover");
            assertEquals(tile == selected ? 1.15 : 1.0, tile.getScaleX(), 0.001, tile.getText() + " scale X");
            assertEquals(tile.getScaleX(), tile.getScaleY(), 0.001, "Scaling must preserve proportions");
        }
    }

    private static void assertSummaryMotionSettled(Label... labels) {
        for (Label label : labels) {
            assertEquals(1.0, label.getOpacity(), 0.001, "Summary text must finish fully visible");
            assertEquals(0.0, label.getTranslateY(), 0.001, "Summary text must return to its layout position");
        }
    }

    @Test
    @DisplayName("OVERVIEW-NODES: Responsive stacking switches layout based on container width (< 820px)")
    void testResponsiveStacking() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/overview.fxml"));
                Parent root = loader.load();
                OverviewController controller = loader.getController();

                GridPane cardFeature = (GridPane) root.lookup("#cardFeature");
                VBox nodeField = (VBox) root.lookup("#nodeField");
                VBox detailPanel = (VBox) root.lookup("#detailPanel");

                // Wide desktop layout (>= 820px)
                controller.updateLayoutResponsiveness(1100.0);
                assertFalse(controller.isLayoutStacked(), "Wide desktop layout must not be stacked");
                assertEquals(2, cardFeature.getColumnConstraints().size(),
                        "Side-by-side feature card must have 2 columns (57% and 43%)");
                assertEquals(57.0, cardFeature.getColumnConstraints().get(0).getPercentWidth(), 0.01);
                assertEquals(43.0, cardFeature.getColumnConstraints().get(1).getPercentWidth(), 0.01);
                assertEquals(0, GridPane.getColumnIndex(nodeField));
                assertEquals(0, GridPane.getRowIndex(nodeField));
                assertEquals(1, GridPane.getColumnIndex(detailPanel));
                assertEquals(0, GridPane.getRowIndex(detailPanel));

                // Compact width below threshold (< 820px)
                controller.updateLayoutResponsiveness(700.0);
                assertTrue(controller.isLayoutStacked(), "Layout below 820px must be stacked vertically");
                assertEquals(1, cardFeature.getColumnConstraints().size(),
                        "Stacked feature card must have 1 column (100%)");
                assertEquals(100.0, cardFeature.getColumnConstraints().get(0).getPercentWidth(), 0.01);
                assertEquals(0, GridPane.getColumnIndex(nodeField));
                assertEquals(0, GridPane.getRowIndex(nodeField));
                assertEquals(0, GridPane.getColumnIndex(detailPanel));
                assertEquals(1, GridPane.getRowIndex(detailPanel));

                // Return to wide width
                controller.updateLayoutResponsiveness(850.0);
                assertFalse(controller.isLayoutStacked(), "Layout >= 820px must restore side-by-side arrangement");
                assertEquals(2, cardFeature.getColumnConstraints().size());

                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });

        future.get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("OVERVIEW-NODES: Real Add navigation transmits algorithm WITHOUT auto-calculation (initial & cached)")
    void testAlgorithmPropagationAndNoAutoCalculation() throws Exception {
        CompletableFuture<Object[]> mainFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                AppState.getInstance().resetForTesting();
                AppState.getInstance().setCurrentUser(new User("demouser", "", "Demo User", "other", null));
                AppState.getInstance().setCurrentTheme("light");

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                Scene scene = new Scene(root, 1366, 768);
                MainController mainCtrl = loader.getController();
                mainFuture.complete(new Object[]{mainCtrl, scene});
            } catch (Throwable t) {
                mainFuture.completeExceptionally(t);
            }
        });

        Object[] mainRes = mainFuture.get(5, TimeUnit.SECONDS);
        MainController mainController = (MainController) mainRes[0];
        Scene scene = (Scene) mainRes[1];

        try {
            // -------------------------------------------------------------------------
            // 1. Initial navigation to Graph from Overview with A* selected via Add button
            // -------------------------------------------------------------------------
            CompletableFuture<Void> initialGraphFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    mainController.showView("overview");
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();

                    ToggleButton btnAstar = (ToggleButton) scene.lookup("#btnNodeAstar");
                    Button btnAdd = (Button) scene.lookup("#btnAddAlgorithm");
                    assertNotNull(btnAstar, "A* node toggle must exist");
                    assertNotNull(btnAdd, "Add button must exist");

                    btnAstar.fire();
                    btnAdd.fire();

                    assertEquals("graph", AppState.getInstance().getCurrentView(),
                            "Add on graph algorithm must navigate to graph workspace");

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
            // 2. Initial navigation to CPU from Overview with Priority selected via Add button
            // -------------------------------------------------------------------------
            CompletableFuture<Void> initialCpuFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    mainController.showView("overview");
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();

                    ToggleButton btnPriority = (ToggleButton) scene.lookup("#btnNodePriority");
                    Button btnAdd = (Button) scene.lookup("#btnAddAlgorithm");
                    assertNotNull(btnPriority, "Priority node toggle must exist");

                    btnPriority.fire();
                    btnAdd.fire();

                    assertEquals("cpu", AppState.getInstance().getCurrentView(),
                            "Add on CPU algorithm must navigate to cpu workspace");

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
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();

                    ToggleButton btnDijkstra = (ToggleButton) scene.lookup("#btnNodeDijkstra");
                    Button btnAdd = (Button) scene.lookup("#btnAddAlgorithm");

                    btnDijkstra.fire();
                    btnAdd.fire();

                    GraphController cachedGc = (GraphController) mainController.getController("graph");
                    assertEquals("Dijkstra", cachedGc.getSelectedAlgorithm(),
                            "Cached GraphController must be updated to Dijkstra upon re-navigation");
                    assertNull(cachedGc.getActiveTask(),
                            "Cached GraphController must NOT have active task on re-navigation from overview");
                    assertFalse(cachedGc.isBusy(),
                            "Cached GraphController must not be busy on re-navigation from overview");

                    // Navigate to CPU with SRTF
                    mainController.showView("overview");
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();

                    ToggleButton btnSrtf = (ToggleButton) scene.lookup("#btnNodeSrtf");
                    btnSrtf.fire();
                    btnAdd.fire();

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
            // 4. Section 2 ("CHECK IT OUT") buttons navigate without altering existing selection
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
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();

                    Button btnRunItGraph = (Button) scene.lookup("#btnRunItGraph");
                    Button btnRunItCpu = (Button) scene.lookup("#btnRunItCpu");
                    assertNotNull(btnRunItGraph, "btnRunItGraph must exist");
                    assertNotNull(btnRunItCpu, "btnRunItCpu must exist");

                    btnRunItGraph.fire();
                    assertEquals("graph", AppState.getInstance().getCurrentView());
                    assertEquals("A*", gc.getSelectedAlgorithm(),
                            "Section 2 'CHECK IT OUT' button must not overwrite Graph screen's current algorithm");
                    assertNull(gc.getActiveTask(),
                            "Section 2 navigation must not submit calculation");

                    // Navigate from Overview Section 2 to CPU
                    mainController.showView("overview");
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();

                    btnRunItCpu.fire();
                    assertEquals("cpu", AppState.getInstance().getCurrentView());
                    assertEquals("MLFQ", cc.getSelectedAlgorithm(),
                            "Section 2 'CHECK IT OUT' button must not overwrite CPU screen's current algorithm");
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
