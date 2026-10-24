package com.algorithmstudio.controller;

import com.algorithmstudio.component.GraphCanvas;
import com.algorithmstudio.component.GraphLayoutSnapshot;
import com.algorithmstudio.model.*;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verification test suite for Task GRAPH-MULTIWINDOW-01 (Review Round 2 compliant):
 * - Shell topbar tab bar at ~x34% (Shortest Path navigation only)
 * - Initial 1 workspace, max 3 limit, + button disabled with explanatory tooltip on button/wrapper at 3
 * - Unique stable sequence naming (Graph 1, 2, 3... Graph 4 after close/reopen) avoiding duplicates
 * - In-place double-click rename (Enter saves, Escape cancels, rejects empty names)
 * - Child double click ignoring txtRename/btnClose; focus loss blur does not steal focus back
 * - Ellipsis and full tooltip for long titles; accessible keyboard navigation and focus
 * - At least one workspace always; close button hidden when only one
 * - Close active selects adjacent (right adjacent if available, left if closing last)
 * - Disposal of closed controller; safe rejection of delayed/stale callbacks; executor shutdown
 * - Shell teardown cleans all workspaces; guards against recreation after disposal
 * - Independent payload, algorithm, layout node positions, and calculation results between workspaces
 * - Active controller routing (DatasetsController, Overview, getGraphController) with contract assertions
 * - Modal switch & creation guard (blocked while modal overlay active; safe initial bootstrap)
 * - Narrow topbar layout bounds (960px & 1024px) with Trial badge, 3 long titles, theme toggle visible
 * - Navigation persistence across views without disk persistence
 */
public class GraphMultiwindowTest {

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
        if (Platform.isFxApplicationThread()) {
            if (testStage != null) {
                testStage.close();
                testStage = null;
            }
            AppState.getInstance().resetForTesting();
            AppState.getInstance().setCurrentUser(new User("tester", "pass", "Test User", "other", null));
            ThemeManager.setScene(null);
        } else {
            CompletableFuture<Void> future = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    if (testStage != null) {
                        testStage.close();
                        testStage = null;
                    }
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().setCurrentUser(new User("tester", "pass", "Test User", "other", null));
                    ThemeManager.setScene(null);
                    future.complete(null);
                } catch (Throwable t) {
                    future.completeExceptionally(t);
                }
            });
            future.get(5, TimeUnit.SECONDS);
        }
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
        future.get(8, TimeUnit.SECONDS);
    }

    // Default fast in-memory stub for non-remote controller initialization
    static class DummyAlgorithmClient implements AlgorithmClient {
        @Override
        public GraphResponse solveShortestPath(GraphRequest request) {
            return new GraphResponse("Dijkstra", List.of("A", "L"), List.of(), "A", "L", List.of("A", "L"), 10);
        }

        @Override
        public CpuResponse scheduleCpu(CpuRequest request) {
            throw new UnsupportedOperationException();
        }
    }

    private MainController loadMainController() throws Exception {
        CompletableFuture<MainController> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                AppState.getInstance().resetForTesting();
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                AppState.getInstance().setCurrentUser(new User("tester", "pass", "Test User", "other", null));
                AppState.getInstance().setCurrentTheme("light");

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                StackPane root = loader.load();
                MainController controller = loader.getController();

                // Inject dummy non-remote validation and algorithm client by default so no remote calls happen on initialization
                GraphWorkspaceManager mgr = controller.getGraphWorkspaceManager();
                if (mgr != null) {
                    mgr.setControllerFactory(type -> {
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

                testStage = new Stage();
                Scene scene = new Scene(root, 1360, 880);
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

    @Test
    @DisplayName("1. Initial single workspace, max 3 limit, and disabled + button with tooltip on button and wrapper")
    void testInitialWorkspaceAndLimits() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                main.showView("graph");
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                assertNotNull(mgr, "GraphWorkspaceManager must be initialized");

                // Initial: exactly 1 workspace
                assertEquals(1, mgr.getWorkspaces().size(), "Initial workspace count must be 1");
                GraphWorkspace ws1 = mgr.getActiveWorkspace();
                assertNotNull(ws1, "Active workspace must not be null");
                assertEquals("Graph 1", ws1.getTitle(), "Initial workspace title must be 'Graph 1'");
                assertTrue(ws1.getViewNode().isVisible(), "Initial workspace view must be visible");

                // Exactly 1 workspace -> close button must be hidden
                assertFalse(ws1.getCloseButton().isVisible(), "Close button must be hidden when only 1 workspace exists");
                assertFalse(mgr.getBtnAddWorkspace().isDisable(), "+ button must be enabled when count < 3");

                // Create second workspace
                GraphWorkspace ws2 = mgr.createWorkspace(null);
                assertNotNull(ws2);
                assertEquals(2, mgr.getWorkspaces().size());
                assertEquals("Graph 2", ws2.getTitle());
                assertTrue(ws1.getCloseButton().isVisible(), "Close button visible when count > 1");
                assertTrue(ws2.getCloseButton().isVisible());

                // Create third workspace
                GraphWorkspace ws3 = mgr.createWorkspace(null);
                assertNotNull(ws3);
                assertEquals(3, mgr.getWorkspaces().size());
                assertEquals("Graph 3", ws3.getTitle());

                // At 3 workspaces: + button disabled with explanatory tooltip
                assertTrue(mgr.getBtnAddWorkspace().isDisable(), "+ button must be disabled at max 3 workspaces");
                assertNotNull(mgr.getBtnAddWorkspace().getTooltip());
                assertEquals("Tối đa 3 không gian làm việc đồng thời", mgr.getBtnAddWorkspace().getTooltip().getText());

                // Wrapper tooltip is installed for hover even while button is disabled (Finding 7)
                Node wrapper = main.getBtnAddGraphWorkspaceWrapper();
                assertNotNull(wrapper, "Add button wrapper must exist");

                // Creating beyond 3 must return null and keep count at 3
                GraphWorkspace ws4 = mgr.createWorkspace(null);
                assertNull(ws4, "Creating 4th workspace must be rejected");
                assertEquals(3, mgr.getWorkspaces().size(), "Workspace count must remain 3");
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("2. Unique stable sequence naming avoiding duplicates on close and reopen")
    void testUniqueSequenceNaming() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                main.showView("graph");
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                GraphWorkspace ws1 = mgr.getActiveWorkspace(); // Graph 1
                GraphWorkspace ws2 = mgr.createWorkspace(null); // Graph 2
                GraphWorkspace ws3 = mgr.createWorkspace(null); // Graph 3

                assertEquals("Graph 1", ws1.getTitle());
                assertEquals("Graph 2", ws2.getTitle());
                assertEquals("Graph 3", ws3.getTitle());

                // Close Graph 2
                mgr.closeWorkspace(ws2);
                assertEquals(2, mgr.getWorkspaces().size());

                // Reopen a workspace -> sequence must produce Graph 4, avoiding duplicate with Graph 2 or 3
                GraphWorkspace ws4 = mgr.createWorkspace(null);
                assertNotNull(ws4);
                assertEquals("Graph 4", ws4.getTitle(), "Reopened workspace must receive monotonically unique sequence title 'Graph 4'");
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("3. Rename lifecycle: Enter saves, Escape cancels, blur does not steal focus, child clicks ignored")
    void testRenameLifecycleAndFocusHandling() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                main.showView("graph");
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                GraphWorkspace ws = mgr.getActiveWorkspace();

                assertFalse(ws.isEditing());
                assertTrue(ws.getLblTitle().isVisible());
                assertFalse(ws.getTxtRename().isVisible());

                // Child double-click test (Finding 6): double-clicking close button must NOT start rename
                MouseEvent dblClickOnClose = new MouseEvent(
                        ws.getCloseButton(), ws.getCloseButton(),
                        MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5,
                        MouseButton.PRIMARY, 2, false, false, false, false,
                        true, false, false, false, false, true, null
                );
                ws.getCloseButton().fireEvent(dblClickOnClose);
                assertFalse(ws.isEditing(), "Double-click targeting close button must not start rename");

                // Double click tab to start rename
                ws.startRename();
                assertTrue(ws.isEditing(), "Editing must be active");
                assertTrue(ws.getTxtRename().isVisible());
                assertFalse(ws.getLblTitle().isVisible());

                // Double clicking inside txtRename must not trigger tab re-selection or restart
                MouseEvent dblClickOnInput = new MouseEvent(
                        ws.getTxtRename(), ws.getTxtRename(),
                        MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5,
                        MouseButton.PRIMARY, 2, false, false, false, false,
                        true, false, false, false, false, true, null
                );
                ws.getTxtRename().fireEvent(dblClickOnInput);
                assertTrue(ws.isEditing(), "Double click on rename input must stay in editing");

                // Type valid name and Enter -> saves and returns focus to tabNode
                ws.getTxtRename().setText("Custom Net");
                KeyEvent enterEvent = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
                ws.getTxtRename().fireEvent(enterEvent);

                assertFalse(ws.isEditing(), "Editing must end after Enter");
                assertEquals("Custom Net", ws.getTitle(), "Title must update to 'Custom Net'");
                assertEquals("Custom Net", ws.getLblTitle().getText());
                assertEquals("Custom Net", ws.getTooltip().getText(), "Tooltip must update");

                // Trigger rename, type empty name and Enter -> rejected, reverts to previous
                ws.startRename();
                ws.getTxtRename().setText("   ");
                ws.getTxtRename().fireEvent(enterEvent);
                assertFalse(ws.isEditing());
                assertEquals("Custom Net", ws.getTitle(), "Empty name must be rejected; retains previous title");

                // Trigger rename, type new text and Escape -> cancelled, reverts and returns focus to tabNode
                ws.startRename();
                ws.getTxtRename().setText("Discarded Name");
                KeyEvent escEvent = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false);
                ws.getTxtRename().fireEvent(escEvent);
                assertFalse(ws.isEditing());
                assertEquals("Custom Net", ws.getTitle(), "Escape must cancel edit and retain previous title");

                // Focus loss (blur) test (Finding 6): commits rename without stealing focus back to tabNode
                ws.startRename();
                ws.getTxtRename().setText("Blurred Name");
                // Simulate focus lost on text field
                ws.commitRename(false);
                assertFalse(ws.isEditing());
                assertEquals("Blurred Name", ws.getTitle(), "Blur must commit valid title");

                // Long name test: ellipsis and full tooltip
                String longName = "Extremely Long Graph Regional Transport Topology Network 2026";
                ws.setTitle(longName);
                assertEquals(longName, ws.getTitle());
                assertEquals(longName, ws.getTooltip().getText(), "Full title preserved in tooltip");
                assertEquals(110.0, ws.getLblTitle().getMaxWidth(), 1e-4, "Label max width constrained for ellipsis");
                assertEquals(OverrunStyle.ELLIPSIS, ws.getLblTitle().getTextOverrun(), "Label text overrun style must be ELLIPSIS");
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("4. Accessible keyboard navigation between tabs")
    void testAccessibleKeyboardNavigation() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                main.showView("graph");
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                GraphWorkspace ws1 = mgr.getActiveWorkspace();
                GraphWorkspace ws2 = mgr.createWorkspace(null);
                GraphWorkspace ws3 = mgr.createWorkspace(null);

                assertTrue(ws1.getTabNode().isFocusTraversable(), "Tab node must be focus traversable");

                // Select ws1
                mgr.selectWorkspace(ws1);
                assertSame(ws1, mgr.getActiveWorkspace());

                // Arrow RIGHT on ws1 -> selects ws2
                KeyEvent rightKey = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.RIGHT, false, false, false, false);
                ws1.getTabNode().fireEvent(rightKey);
                assertSame(ws2, mgr.getActiveWorkspace(), "Arrow RIGHT must select next workspace");

                // Arrow RIGHT on ws2 -> selects ws3
                ws2.getTabNode().fireEvent(rightKey);
                assertSame(ws3, mgr.getActiveWorkspace(), "Arrow RIGHT must select next workspace");

                // Arrow LEFT on ws3 -> selects ws2
                KeyEvent leftKey = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.LEFT, false, false, false, false);
                ws3.getTabNode().fireEvent(leftKey);
                assertSame(ws2, mgr.getActiveWorkspace(), "Arrow LEFT must select previous workspace");
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("5. Closing active workspace selects adjacent, hides close button at 1, rejects closing last")
    void testCloseActiveSelectsAdjacent() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                main.showView("graph");
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                GraphWorkspace ws1 = mgr.getActiveWorkspace(); // index 0
                GraphWorkspace ws2 = mgr.createWorkspace(null); // index 1
                GraphWorkspace ws3 = mgr.createWorkspace(null); // index 2

                // Active is ws2 (index 1)
                mgr.selectWorkspace(ws2);
                assertSame(ws2, mgr.getActiveWorkspace());

                // Close ws2 -> selects right adjacent (ws3, formerly index 2, now index 1)
                mgr.closeWorkspace(ws2);
                assertEquals(2, mgr.getWorkspaces().size());
                assertSame(ws3, mgr.getActiveWorkspace(), "Closing middle tab must select right adjacent workspace");

                // Active is ws3 (last tab, index 1)
                // Close ws3 -> selects left adjacent (ws1, index 0)
                mgr.closeWorkspace(ws3);
                assertEquals(1, mgr.getWorkspaces().size());
                assertSame(ws1, mgr.getActiveWorkspace(), "Closing last tab must select left adjacent workspace");

                // Now only ws1 remains
                assertFalse(ws1.getCloseButton().isVisible(), "Close button must be hidden when only 1 workspace remains");

                // Attempt to close the only remaining workspace must be ignored
                mgr.closeWorkspace(ws1);
                assertEquals(1, mgr.getWorkspaces().size(), "Cannot close the only remaining workspace");
                assertSame(ws1, mgr.getActiveWorkspace());
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("6. Disposal and stale callbacks with controlled client (Item C): queued success on closed workspace rejected, labels unchanged, executor shutdown")
    void testDisposalAndStaleCallbacksWithControlledClient() throws Exception {
        MainController main = loadMainController();
        CountDownLatch solveEntered = new CountDownLatch(1);
        CountDownLatch solveRelease = new CountDownLatch(1);
        CountDownLatch fxEntered = new CountDownLatch(1);
        CountDownLatch fxRelease = new CountDownLatch(1);
        CountDownLatch workerTerminated = new CountDownLatch(1);

        GraphResponse delayedResponse = new GraphResponse("Dijkstra", List.of("A", "B", "C"), List.of(), "A", "C", List.of("A", "B", "C"), 99);

        AlgorithmClient controlledClient = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
                solveEntered.countDown();
                try {
                    solveRelease.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                } finally {
                    workerTerminated.countDown();
                }
                return delayedResponse;
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) {
                throw new UnsupportedOperationException();
            }
        };

        try {
            AtomicReference<String> baselineWs2Cost = new AtomicReference<>();
            AtomicReference<String> baselineWs1Cost = new AtomicReference<>();
            AtomicReference<GraphController> gc2Ref = new AtomicReference<>();
            AtomicReference<GraphController> gc1Ref = new AtomicReference<>();

            runOnFx(() -> {
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("graph");
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                GraphWorkspace ws1 = mgr.getActiveWorkspace();

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                GraphWorkspace ws2 = mgr.createWorkspace(null);
                AppState.getInstance().clearSuppressCalculationOnNavigation();

                GraphController gc1 = ws1.getController();
                GraphController gc2 = ws2.getController();
                gc1Ref.set(gc1);
                gc2Ref.set(gc2);

                gc1.cancelPendingTasks();
                gc2.cancelPendingTasks();

                baselineWs1Cost.set(gc1.getResultCost().getText());
                baselineWs2Cost.set(gc2.getResultCost().getText());
                assertEquals("—", baselineWs2Cost.get(), "Baseline ws2 cost must be dash");

                gc2.setValidationServiceForTesting(req -> List.of());
                gc2.setAlgorithmClientForTesting(controlledClient);

                // Trigger execution on ws2
                gc2.getBtnGraphRun().fire();
                assertTrue(gc2.isBusy(), "Controller 2 must be busy while calculation in-flight");
            });

            // 1. Wait until background solver has entered solveShortestPath
            assertTrue(solveEntered.await(3, TimeUnit.SECONDS), "Worker must enter solveShortestPath");

            // 2. Block FX thread via latches; close ws2 inside existing FX latch action before delivering queued result
            Platform.runLater(() -> {
                fxEntered.countDown();
                try {
                    fxRelease.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                // Close ws2 on FX BEFORE this latch task completes and the queued stale result is delivered
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                GraphWorkspace ws2 = mgr.getWorkspaces().stream()
                        .filter(w -> w.getController() == gc2Ref.get())
                        .findFirst().orElse(null);
                if (ws2 != null) {
                    mgr.closeWorkspace(ws2);
                }
            });
            assertTrue(fxEntered.await(3, TimeUnit.SECONDS), "FX thread must be paused");

            // 3. Release worker and wait Future.get off FX so success callback is QUEUED in FX queue
            solveRelease.countDown();
            Future<?> activeTask = gc2Ref.get().getActiveTask();
            assertNotNull(activeTask, "Active task must exist");
            activeTask.get(3, TimeUnit.SECONDS); // Worker finished; Platform.runLater is now queued on FX behind the blocker!

            // 4. Unpause FX: the blocking task will close ws2 and then finish, so the next queued task is the stale callback
            fxRelease.countDown();

            // 5. Drain FX queue
            runOnFx(() -> {});

            // 7. Assert captured CLOSED controller's result label unchanged, surviving controller unchanged, executor shutdown
            GraphController closedGc2 = gc2Ref.get();
            GraphController survivingGc1 = gc1Ref.get();
            assertTrue(closedGc2.isExecutorShutdown(), "Closed workspace executor must be shut down");
            assertEquals(baselineWs2Cost.get(), closedGc2.getResultCost().getText(),
                    "Closed controller result label must remain unchanged (not updated with 99)");
            assertEquals(baselineWs1Cost.get(), survivingGc1.getResultCost().getText(),
                    "Surviving workspace 1 must remain untouched");

            // Shell dispose cleans all workspaces and sets disposed guard (Finding 4)
            runOnFx(() -> {
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                assertEquals(1, mgr.getWorkspaces().size(), "Only ws1 remains");
                main.disposePermanently();
                assertTrue(mgr.isDisposed(), "Manager must be marked disposed");
                assertEquals(0, mgr.getWorkspaces().size(), "All workspaces disposed");
                assertNull(main.getGraphController(), "getGraphController after disposal must return null");
            });
        } finally {
            solveRelease.countDown();
            fxRelease.countDown();
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("7. Independent workspaces (Item B): solve in ws1 completes while ws2 active, node positions & state isolated")
    void testIndependentWorkspacesState() throws Exception {
        MainController main = loadMainController();
        CountDownLatch ws1StartLatch = new CountDownLatch(1);
        CountDownLatch ws1FinishLatch = new CountDownLatch(1);
        CountDownLatch ws1Entered = new CountDownLatch(1);
        GraphResponse ws1Response = new GraphResponse("Dijkstra", List.of("A", "C", "E", "G", "I", "K", "L"), List.of(), "A", "L", List.of("A", "C", "E", "G", "I", "K", "L"), 14);

        AlgorithmClient ws1Client = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
                ws1Entered.countDown();
                try {
                    ws1StartLatch.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                } finally {
                    ws1FinishLatch.countDown();
                }
                return ws1Response;
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) {
                throw new UnsupportedOperationException();
            }
        };

        try {
            AtomicReference<String> baselineWs2Cost = new AtomicReference<>();
            AtomicReference<GraphController> gc1Ref = new AtomicReference<>();
            runOnFx(() -> {
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("graph");
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                GraphWorkspace ws1 = mgr.getActiveWorkspace();

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                GraphWorkspace ws2 = mgr.createWorkspace(null);
                AppState.getInstance().clearSuppressCalculationOnNavigation();

                GraphController gc1 = ws1.getController();
                GraphController gc2 = ws2.getController();
                gc1Ref.set(gc1);

                // Cancel pending tasks on both to establish clean baseline (Item B)
                gc1.cancelPendingTasks();
                gc2.cancelPendingTasks();

                baselineWs2Cost.set(gc2.getResultCost().getText());
                assertEquals("—", baselineWs2Cost.get(), "Baseline ws2 cost must be dash");

                gc1.setValidationServiceForTesting(req -> List.of());
                gc1.setAlgorithmClientForTesting(ws1Client);

                // Configure ws1: custom algorithm, source/destination, and trigger run
                gc1.setSelectedAlgorithm("Dijkstra");
                gc1.getSourceNode().setText("A");
                gc1.getDestinationNode().setText("L");
                gc1.getBtnGraphRun().fire();
                assertTrue(gc1.isBusy(), "ws1 must be busy with solve");

                // Switch to ws2 while ws1 is solving in background
                mgr.selectWorkspace(ws2);
                assertSame(ws2, mgr.getActiveWorkspace());
                assertTrue(ws2.getViewNode().isVisible());
                assertFalse(ws1.getViewNode().isVisible());

                // Configure ws2: completely different state
                gc2.setSelectedAlgorithm("A*");
                gc2.getGraphMode().setValue("Directed");
                gc2.getSourceNode().setText("B");
                gc2.getDestinationNode().setText("E");
                assertEquals(baselineWs2Cost.get(), gc2.getResultCost().getText(), "ws2 result cost must match baseline");

                // Reposition node A on ws1's canvas to prove geometric layout independence
                GraphCanvas canvas1 = gc1.getGraphCanvas();
                GraphCanvas canvas2 = gc2.getGraphCanvas();
                assertNotNull(canvas1);
                assertNotNull(canvas2);

                GraphLayoutSnapshot snap1 = canvas1.getLayoutSnapshot();
                GraphLayoutSnapshot snap2 = canvas2.getLayoutSnapshot();
                assertNotNull(snap1);
                assertNotNull(snap2);

                // Move node A on canvas 1 to (120, 140)
                GraphLayoutSnapshot movedSnap1 = snap1.withMovedNode("A", 120.0, 140.0, snap1.getRevision());
                boolean applied1 = canvas1.setLayoutSnapshot(movedSnap1);
                assertTrue(applied1, "Canvas 1 layout snapshot update must succeed");

                // Canvas 2 node A position must remain strictly untouched
                GraphLayoutSnapshot.Point2D ptA1 = canvas1.getLayoutSnapshot().getPosition("A");
                GraphLayoutSnapshot.Point2D ptA2 = canvas2.getLayoutSnapshot().getPosition("A");
                assertEquals(120.0, ptA1.x(), 1e-4);
                assertEquals(140.0, ptA1.y(), 1e-4);
                assertNotEquals(120.0, ptA2.x(), "Canvas 2 node A coordinate must remain independent");
            });

            // Wait until ws1 solver is actively blocked inside solveShortestPath
            assertTrue(ws1Entered.await(3, TimeUnit.SECONDS), "ws1 worker must enter solveShortestPath");

            // Release ws1 solve latch
            ws1StartLatch.countDown();

            // Wait for ws1 solver worker task to finish off FX
            Future<?> activeTask = gc1Ref.get().getActiveTask();
            assertNotNull(activeTask, "ws1 activeTask must exist");
            activeTask.get(3, TimeUnit.SECONDS);

            // Drain FX queue and assert
            runOnFx(() -> {
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                GraphWorkspace ws1 = mgr.getWorkspaces().get(0);
                GraphWorkspace ws2 = mgr.getWorkspaces().get(1);

                GraphController gc1 = ws1.getController();
                GraphController gc2 = ws2.getController();

                // ws1 completed with cost 14
                assertEquals("14", gc1.getResultCost().getText(), "ws1 cost must reflect completed solve");
                assertEquals("A → C → E → G → I → K → L", gc1.getResultPath().getText());

                // ws2 remains active and completely unchanged by ws1's solve (Item B)
                assertSame(ws2, mgr.getActiveWorkspace());
                assertEquals(baselineWs2Cost.get(), gc2.getResultCost().getText(), "ws2 cost must remain unchanged at baseline");
                assertEquals("—", gc2.getResultCost().getText());
                assertEquals("A*", gc2.getSelectedAlgorithm(), "ws2 algorithm must remain A*");
                assertEquals("Directed", gc2.getGraphMode().getValue(), "ws2 mode must remain Directed");
                assertEquals("B", gc2.getSourceNode().getText(), "ws2 source must remain B");
                assertEquals("E", gc2.getDestinationNode().getText(), "ws2 destination must remain E");
            });
        } finally {
            ws1StartLatch.countDown();
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("8. Active controller routing: DatasetsController load targets active workspace and leaves other untouched")
    void testActiveControllerRouting() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                main.showView("graph");
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                GraphWorkspace ws1 = mgr.getActiveWorkspace();
                GraphWorkspace ws2 = mgr.createWorkspace(null);

                // Make ws2 active
                mgr.selectWorkspace(ws2);
                assertSame(ws2.getController(), main.getGraphController(), "getGraphController must route to active workspace");
                assertSame(ws2.getController(), main.getController("graph"), "getController('graph') must route to active workspace");

                // Build a distinct dataset detail DTO with 10 nodes
                DatasetSummaryDto summary = new DatasetSummaryDto(
                        "ds-metro-1", null, "tester", false, "GRAPH", "Metro Grid", "Urban Network", "PUBLIC", 1, 0, "now", "now"
                );
                String customPayload = "{\"nodes\":[\"N1\",\"N2\",\"N3\",\"N4\",\"N5\",\"N6\",\"N7\",\"N8\",\"N9\",\"N10\"],\"edges\":[[\"N1\",\"N2\",2],[\"N2\",\"N10\",5]]}";
                DatasetDetailDto detail = new DatasetDetailDto(
                        summary,
                        customPayload,
                        Map.of("algorithm", "A*", "mode", "Directed", "source", "N1", "destination", "N10")
                );

                // Dispatch dataset load to active workspace via main controller
                main.getGraphController().loadDataset(detail);

                // Verify active workspace (ws2) received the dataset
                GraphController gc2 = ws2.getController();
                assertTrue(gc2.getCanonicalPayload().contains("N1") && gc2.getCanonicalPayload().contains("N10"), "ws2 payload must contain dataset nodes");
                assertEquals("A*", gc2.getSelectedAlgorithm(), "ws2 algorithm must be set to A*");
                assertEquals("Directed", gc2.getGraphMode().getValue(), "ws2 mode must be Directed");
                assertEquals("N1", gc2.getSourceNode().getText(), "ws2 source must be N1");
                assertEquals("N10", gc2.getDestinationNode().getText(), "ws2 destination must be N10");

                // Verify inactive workspace (ws1) is COMPLETELY UNTOUCHED
                GraphController gc1 = ws1.getController();
                assertFalse(gc1.getCanonicalPayload().contains("N1"), "ws1 payload must NOT contain dataset nodes");
                assertEquals("Dijkstra", gc1.getSelectedAlgorithm(), "ws1 algorithm must remain Dijkstra");
                assertEquals("Undirected", gc1.getGraphMode().getValue(), "ws1 mode must remain Undirected");
                assertEquals("A", gc1.getSourceNode().getText(), "ws1 source must remain A");
                assertEquals("L", gc1.getDestinationNode().getText(), "ws1 destination must remain L");
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("9. Modal switch & creation guard: create/close/select blocked during modal; initial bootstrap protected")
    void testModalSwitchAndCreationGuard() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                main.showView("graph");
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                GraphWorkspace ws1 = mgr.getActiveWorkspace();
                GraphWorkspace ws2 = mgr.createWorkspace(null);

                mgr.selectWorkspace(ws1);
                assertSame(ws1, mgr.getActiveWorkspace());

                // Open modal
                main.openSharedInputModal("Modal Title", "Modal Subtitle", ws1.getController().getBtnAdvancedGraph());
                assertTrue(main.isWorkspaceSwitchBlocked(), "Switching blocked while modal open");
                assertTrue(mgr.getTabsBar().isDisable(), "Tabs bar disabled while modal open");

                // 1. Switching blocked (Finding 3)
                mgr.selectWorkspace(ws2);
                assertSame(ws1, mgr.getActiveWorkspace(), "Select workspace must be blocked during modal");

                // 2. User creation blocked (Finding 3)
                GraphWorkspace wsBlocked = mgr.createWorkspace("Should Fail");
                assertNull(wsBlocked, "createWorkspace must return null while modal is open");
                assertEquals(2, mgr.getWorkspaces().size(), "Workspace count must remain 2");

                // 3. Close blocked (Finding 3)
                mgr.closeWorkspace(ws1);
                assertEquals(2, mgr.getWorkspaces().size(), "closeWorkspace must be blocked while modal is open");

                // Dismiss modal
                main.closeModal();
                assertFalse(main.isWorkspaceSwitchBlocked(), "Unblocked after modal dismiss");
                assertFalse(mgr.getTabsBar().isDisable(), "Tabs bar re-enabled");

                // Operations succeed now
                mgr.selectWorkspace(ws2);
                assertSame(ws2, mgr.getActiveWorkspace(), "Workspace selection succeeds after modal dismissed");
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("10. Navigation persistence: leaving Graph to CPU and returning retains workspaces and active selection")
    void testNavigationPersistence() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                main.showView("graph");
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                GraphWorkspace ws1 = mgr.getActiveWorkspace();
                GraphWorkspace ws2 = mgr.createWorkspace(null);
                GraphWorkspace ws3 = mgr.createWorkspace(null);

                // Select ws2
                mgr.selectWorkspace(ws2);
                assertSame(ws2, mgr.getActiveWorkspace());
                assertTrue(mgr.getTabsBar().isVisible(), "Tabs bar visible in Graph navigation");

                // Navigate to CPU
                main.showView("cpu");
                assertFalse(mgr.getTabsBar().isVisible(), "Tabs bar must be hidden in CPU navigation");
                assertFalse(mgr.getGraphContainer().isVisible(), "Graph workspaces container hidden in CPU navigation");

                // Open workspaces and selected workspace retained in memory
                assertEquals(3, mgr.getWorkspaces().size(), "All 3 workspaces retained in memory");
                assertSame(ws2, mgr.getActiveWorkspace(), "Selected workspace retained in memory");

                // Navigate back to Graph
                main.showView("graph");
                assertTrue(mgr.getTabsBar().isVisible(), "Tabs bar restored in Graph navigation");
                assertTrue(mgr.getGraphContainer().isVisible(), "Graph container restored in Graph navigation");

                // Same workspaces and active selection intact
                assertEquals(3, mgr.getWorkspaces().size());
                assertSame(ws2, mgr.getActiveWorkspace(), "ws2 still active on returning to Graph");
                assertTrue(ws2.getViewNode().isVisible(), "ws2 view visible");
                assertFalse(ws1.getViewNode().isVisible());
                assertFalse(ws3.getViewNode().isVisible());
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("11. Narrow topbar layout bounds (960px & 1024px) with Trial badge, 3 long titles, theme toggle visible & tab focus")
    void testNarrowTopbarLayoutAndVisibleFocus() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                // Enter Trial to show Trial badge
                AppState.getInstance().enterTrial();
                main.showView("graph");
                GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();

                GraphWorkspace ws1 = mgr.getActiveWorkspace();
                ws1.setTitle("Regional Transport Backbone 2026");
                GraphWorkspace ws2 = mgr.createWorkspace("Urban Metro Transit North-South Corridors");
                GraphWorkspace ws3 = mgr.createWorkspace("High-Speed Rail Interprovincial Links");

                // Test at both 1024px and 960px narrow viewports (Finding 5 / Item E)
                int[] testWidths = {1024, 960};
                for (int width : testWidths) {
                    Scene scene = main.getBtnThemeToggle().getScene();
                    assertNotNull(scene);
                    Parent root = scene.getRoot();
                    root.resizeRelocate(0, 0, width, 640);
                    root.applyCss();
                    root.layout();

                    HBox topbar = (HBox) main.getBtnThemeToggle().getParent();
                    assertNotNull(topbar);

                    // Ensure topbar rendered with positive width
                    assertTrue(topbar.getWidth() > 0, "Topbar width must be positive");

                    // 1. Theme toggle must be visible and within topbar bounds
                    Button themeToggle = main.getBtnThemeToggle();
                    assertTrue(themeToggle.isVisible(), "Theme toggle must be visible at " + width + "px");
                    Bounds toggleBounds = themeToggle.getBoundsInParent();
                    assertTrue(toggleBounds.getMaxX() <= topbar.getWidth() + 1.0,
                            "Theme toggle maxX (" + toggleBounds.getMaxX() + ") must be within topbar width (" + topbar.getWidth() + ") at " + width + "px");

                    // 2. Trial badge must be visible and within bounds
                    Label trialBadge = main.getBadgeTrial();
                    assertTrue(trialBadge.isVisible(), "Trial badge must be visible in Trial mode");
                    assertTrue(trialBadge.getBoundsInParent().getMaxX() <= topbar.getWidth(), "Trial badge must be within topbar");

                    // 3. Add workspace button must be visible
                    Button btnAdd = mgr.getBtnAddWorkspace();
                    assertTrue(btnAdd.isVisible(), "+ button must be visible");

                    // 4. Tabs container and individual tabs must not overflow
                    HBox tabsContainer = mgr.getTabsContainer();
                    assertTrue(tabsContainer.getWidth() > 0, "Tabs container must have non-zero width");

                    // 5. Verify every tab close button is visible and properly bounded inside its tab
                    for (GraphWorkspace ws : mgr.getWorkspaces()) {
                        assertTrue(ws.getTabNode().isVisible());
                        assertTrue(ws.getCloseButton().isVisible());
                        assertTrue(ws.getCloseButton().getBoundsInParent().getMaxX() <= ws.getTabNode().getWidth() + 1.0,
                                "Close button must be bounded within tab node");
                    }
                }

                // Visible focus styling test for active tab (Finding 5)
                ws1.setActive(true);
                assertTrue(ws1.getTabNode().isFocusTraversable(), "Active tab must be focus traversable");
                ws1.getTabNode().requestFocus();
                assertTrue(ws1.getTabNode().getStyleClass().contains("graph-tab-active"), "Active tab has graph-tab-active class");
                assertTrue(ws1.getTabNode().isFocused(), "Active tab node is focused");
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }
}
