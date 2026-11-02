package com.algorithmstudio.controller;

import com.algorithmstudio.model.*;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.cpu.CpuComparisonService;
import com.algorithmstudio.service.cpu.CpuComparisonSnapshot;
import com.algorithmstudio.service.cpu.CpuSimulationSnapshot;
import com.algorithmstudio.service.cpu.CpuSimulationTrace;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.algorithmstudio.service.cpu.CpuSchedulingEngine;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verification test suite for CPU-MULTIWINDOW-01:
 * - Shell topbar tab bar integration beside "Lập lịch CPU"
 * - Initial 1 workspace, max 3 limit, + button disabled with explanatory tooltip on button/wrapper at 3
 * - Unique stable sequence naming (CPU 1, 2, 3... CPU 4 after close/reopen) avoiding duplicates
 * - In-place double-click rename (Enter saves, Escape cancels, rejects empty names)
 * - Child double click ignoring txtRename/btnClose; focus loss blur does not steal focus back
 * - Ellipsis and full tooltip for long titles; accessible keyboard navigation and focus
 * - At least one workspace always; close button hidden when only one
 * - Close active selects adjacent (right adjacent if available, left if closing last)
 * - Disposal of closed controller; safe rejection of delayed/stale callbacks; all 3 executors shutdown
 * - Shell teardown cleans all workspaces; guards against recreation after disposal
 * - Independent payload, algorithm, quantum, priority mode, MLFQ params, table metrics, and Gantt between workspaces
 * - Active controller routing (DatasetsController, Overview, getCpuController) with contract assertions
 * - Modal switch & creation guard (blocked while modal overlay active; safe initial bootstrap)
 * - Modal owner isolation: inactive controller cancel/dispose/session does NOT close another workspace's modal; stale modal callbacks safely dropped
 * - Narrow topbar layout bounds (960px & 1024px) with Trial badge, 3 long titles, theme toggle visible
 * - Navigation persistence across views without disk persistence
 */
public class CpuMultiwindowTest {

    private static final List<Throwable> uncaughtExceptions = new CopyOnWriteArrayList<>();
    private static Thread.UncaughtExceptionHandler previousHandler;

    private Stage testStage;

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
    void tearDown() throws Exception {
        try {
            assertTrue(uncaughtExceptions.isEmpty(), () -> "Detected unhandled exceptions: " + uncaughtExceptions);
        } finally {
            uncaughtExceptions.clear();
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
    }

    private static CpuSimulationTrace createValidSimulationTrace(String algorithm, String quantum) {
        try {
            CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.capture(
                    CpuController.DEFAULT_PAYLOAD, algorithm, quantum, "Lower number = higher priority", "2", "4", "8", "20"
            );
            return new CpuSchedulingEngine().scheduleWithTrace(snapshot);
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate valid simulation trace fixture", e);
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

    static class DummyAlgorithmClient implements AlgorithmClient {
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
            return new CpuResponse(request != null ? request.getAlgorithm() : "RR", 3, segments, metrics, 9.33, 13.5, 0.24, 25);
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

                // Inject dummy non-remote validation and algorithm client by default
                CpuWorkspaceManager cpuMgr = controller.getCpuWorkspaceManager();
                if (cpuMgr != null) {
                    cpuMgr.setControllerFactory(type -> {
                        if (type == CpuController.class) {
                            CpuController cc = new CpuController(new DummyAlgorithmClient());
                            cc.setSuppressAlertsForTesting(true);
                            cc.setValidationServiceForTesting(payload -> List.of());
                            return cc;
                        }
                        try {
                            return type.getDeclaredConstructor().newInstance();
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    });
                }
                GraphWorkspaceManager graphMgr = controller.getGraphWorkspaceManager();
                if (graphMgr != null) {
                    graphMgr.setControllerFactory(type -> {
                        if (type == GraphController.class) {
                            GraphController gc = new GraphController();
                            gc.setSuppressAlertsForTesting(true);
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
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                assertNotNull(mgr, "CpuWorkspaceManager must be initialized");

                // Initial: exactly 1 workspace
                assertEquals(1, mgr.getWorkspaces().size(), "Initial workspace count must be 1");
                CpuWorkspace ws1 = mgr.getActiveWorkspace();
                assertNotNull(ws1, "Active workspace must not be null");
                assertEquals("CPU 1", ws1.getTitle(), "Initial workspace title must be 'CPU 1'");
                assertTrue(ws1.getViewNode().isVisible(), "Initial workspace view must be visible");

                // Exactly 1 workspace -> close button must be hidden
                assertFalse(ws1.getCloseButton().isVisible(), "Close button must be hidden when only 1 workspace exists");
                assertFalse(mgr.getBtnAddWorkspace().isDisable(), "+ button must be enabled when count < 3");

                // Create second workspace
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null);
                assertNotNull(ws2);
                assertEquals(2, mgr.getWorkspaces().size());
                assertEquals("CPU 2", ws2.getTitle());
                assertTrue(ws1.getCloseButton().isVisible(), "Close button visible when count > 1");
                assertTrue(ws2.getCloseButton().isVisible());

                // Create third workspace
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws3 = mgr.createWorkspace(null);
                assertNotNull(ws3);
                assertEquals(3, mgr.getWorkspaces().size());
                assertEquals("CPU 3", ws3.getTitle());

                // At 3 workspaces: + button disabled with explanatory tooltip
                assertTrue(mgr.getBtnAddWorkspace().isDisable(), "+ button must be disabled at max 3 workspaces");
                assertNotNull(mgr.getBtnAddWorkspace().getTooltip());
                assertEquals("Tối đa 3 không gian làm việc đồng thời", mgr.getBtnAddWorkspace().getTooltip().getText());

                // Wrapper tooltip is installed for hover even while button is disabled
                Node wrapper = main.getBtnAddCpuWorkspaceWrapper();
                assertNotNull(wrapper, "Add button wrapper must exist");

                // Creating beyond 3 must return null and keep count at 3
                CpuWorkspace ws4 = mgr.createWorkspace(null);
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
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace(); // CPU 1

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null); // CPU 2

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws3 = mgr.createWorkspace(null); // CPU 3

                assertEquals("CPU 1", ws1.getTitle());
                assertEquals("CPU 2", ws2.getTitle());
                assertEquals("CPU 3", ws3.getTitle());

                // Close CPU 2
                mgr.closeWorkspace(ws2);
                assertEquals(2, mgr.getWorkspaces().size());

                // Reopen a workspace -> sequence must produce CPU 4, avoiding duplicate with CPU 2 or 3
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws4 = mgr.createWorkspace(null);
                assertNotNull(ws4);
                assertEquals("CPU 4", ws4.getTitle(), "Reopened workspace must receive monotonically unique sequence title 'CPU 4'");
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
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws = mgr.getActiveWorkspace();

                assertFalse(ws.isEditing());
                assertTrue(ws.getLblTitle().isVisible());
                assertFalse(ws.getTxtRename().isVisible());

                // Child double-click test: double-clicking close button must NOT start rename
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
                ws.getTxtRename().setText("Batch Compute");
                KeyEvent enterEvent = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
                ws.getTxtRename().fireEvent(enterEvent);

                assertFalse(ws.isEditing(), "Editing must end after Enter");
                assertEquals("Batch Compute", ws.getTitle(), "Title must update to 'Batch Compute'");
                assertEquals("Batch Compute", ws.getLblTitle().getText());
                assertEquals("Batch Compute", ws.getTooltip().getText(), "Tooltip must update");

                // Trigger rename, type empty name and Enter -> rejected, reverts to previous
                ws.startRename();
                ws.getTxtRename().setText("   ");
                ws.getTxtRename().fireEvent(enterEvent);
                assertFalse(ws.isEditing());
                assertEquals("Batch Compute", ws.getTitle(), "Empty name must be rejected; retains previous title");

                // Trigger rename, type new text and Escape -> cancelled, reverts
                ws.startRename();
                ws.getTxtRename().setText("Discarded Name");
                KeyEvent escEvent = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false);
                ws.getTxtRename().fireEvent(escEvent);
                assertFalse(ws.isEditing());
                assertEquals("Batch Compute", ws.getTitle(), "Escape must cancel edit and retain previous title");

                // Focus loss (blur) test: commits rename without stealing focus back to tabNode
                ws.startRename();
                ws.getTxtRename().setText("Blurred Workload");
                ws.commitRename(false);
                assertFalse(ws.isEditing());
                assertEquals("Blurred Workload", ws.getTitle(), "Blur must commit valid title");

                // Long name test: ellipsis and full tooltip
                String longName = "Extremely Long CPU High-Performance Multi-Core Scheduling Workload 2026";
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
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace();

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null);

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws3 = mgr.createWorkspace(null);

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
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace(); // index 0

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null); // index 1

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws3 = mgr.createWorkspace(null); // index 2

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
    @DisplayName("6. Disposal and stale callbacks with controlled client: queued success on closed workspace rejected, metrics unchanged, all 3 executors shutdown")
    void testDisposalAndStaleCallbacksWithControlledClient() throws Exception {
        MainController main = loadMainController();
        CountDownLatch solveEntered = new CountDownLatch(1);
        CountDownLatch solveRelease = new CountDownLatch(1);
        CountDownLatch fxEntered = new CountDownLatch(1);
        CountDownLatch fxRelease = new CountDownLatch(1);
        CountDownLatch workerTerminated = new CountDownLatch(1);

        CpuResponse delayedResponse = new CpuResponse(
                "RR",
                3,
                List.of(new GanttSegment("P99", 0, 99)),
                List.of(new ProcessMetric("P99", 0, 99, 1, 99, 0)),
                99.0,
                99.0,
                0.01,
                99
        );

        AlgorithmClient controlledClient = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) throws Exception {
                solveEntered.countDown();
                try {
                    solveRelease.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                } finally {
                    workerTerminated.countDown();
                }
                return delayedResponse;
            }
        };

        try {
            AtomicReference<String> baselineWs2Wait = new AtomicReference<>();
            AtomicReference<String> baselineWs1Wait = new AtomicReference<>();
            AtomicReference<CpuController> cc2Ref = new AtomicReference<>();
            AtomicReference<CpuController> cc1Ref = new AtomicReference<>();

            runOnFx(() -> {
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace();

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null);
                AppState.getInstance().clearSuppressCalculationOnNavigation();

                CpuController cc1 = ws1.getController();
                CpuController cc2 = ws2.getController();
                cc1Ref.set(cc1);
                cc2Ref.set(cc2);

                cc1.cancelPendingTasks();
                cc2.cancelPendingTasks();

                baselineWs1Wait.set(cc1.getValAvgWait().getText());
                baselineWs2Wait.set(cc2.getValAvgWait().getText());

                cc2.setValidationServiceForTesting(payload -> List.of());
                cc2.setAlgorithmClientForTesting(controlledClient);

                // Trigger execution on ws2
                cc2.getBtnCpuRun().fire();
                assertTrue(cc2.isBusy(), "Controller 2 must be busy while calculation in-flight");
            });

            // 1. Wait until background solver has entered scheduleCpu
            assertTrue(solveEntered.await(3, TimeUnit.SECONDS), "Worker must enter scheduleCpu");

            // 2. Block FX thread via latches; close ws2 inside held FX latch action before delivering queued result
            Platform.runLater(() -> {
                fxEntered.countDown();
                try {
                    fxRelease.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                // Close ws2 on FX BEFORE this latch task completes and the queued stale result is delivered
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws2 = mgr.getWorkspaces().stream()
                        .filter(w -> w.getController() == cc2Ref.get())
                        .findFirst().orElse(null);
                if (ws2 != null) {
                    mgr.closeWorkspace(ws2);
                }
            });
            assertTrue(fxEntered.await(3, TimeUnit.SECONDS), "FX thread must be paused");

            // 3. Release worker and wait Future.get off FX so success callback is QUEUED in FX queue
            solveRelease.countDown();
            Future<?> activeTask = cc2Ref.get().getActiveTask();
            assertNotNull(activeTask, "Active task must exist");
            activeTask.get(3, TimeUnit.SECONDS); // Worker finished; Platform.runLater is now queued on FX behind the blocker!

            // 4. Unpause FX: the blocking task will close ws2 and then finish, so the next queued task is the stale callback
            fxRelease.countDown();

            // 5. Drain FX queue
            runOnFx(() -> {});

            // 6. Assert captured CLOSED controller's metrics unchanged, surviving controller unchanged, ALL 3 executors shutdown
            CpuController closedCc2 = cc2Ref.get();
            CpuController survivingCc1 = cc1Ref.get();
            assertTrue(closedCc2.isExecutorShutdown(), "Closed workspace scheduling executor must be shut down");
            assertTrue(closedCc2.isComparisonExecutorShutdown(), "Closed workspace comparison executor must be shut down");
            assertTrue(closedCc2.isSimulationExecutorShutdown(), "Closed workspace simulation executor must be shut down");
            assertTrue(closedCc2.areAllExecutorsShutdown(), "All 3 executors must be shut down");
            assertTrue(closedCc2.isDisposed(), "Controller must be marked disposed");

            assertEquals(baselineWs2Wait.get(), closedCc2.getValAvgWait().getText(),
                    "Closed controller metric label must remain unchanged (not updated with 99)");
            assertEquals(baselineWs1Wait.get(), survivingCc1.getValAvgWait().getText(),
                    "Surviving workspace 1 must remain untouched");

            // Shell dispose cleans all workspaces and sets disposed guard
            runOnFx(() -> {
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                assertEquals(1, mgr.getWorkspaces().size(), "Only ws1 remains");
                main.disposePermanently();
                assertTrue(mgr.isDisposed(), "Manager must be marked disposed");
                assertEquals(0, mgr.getWorkspaces().size(), "All workspaces disposed");
                assertNull(main.getCpuController(), "getCpuController after disposal must return null");
            });
        } finally {
            solveRelease.countDown();
            fxRelease.countDown();
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("7. Independent workspaces state: scheduling in ws1 completes while ws2 active, payload/params/results/Gantt isolated")
    void testIndependentWorkspacesState() throws Exception {
        MainController main = loadMainController();
        CountDownLatch ws1StartLatch = new CountDownLatch(1);
        CountDownLatch ws1FinishLatch = new CountDownLatch(1);
        CountDownLatch ws1Entered = new CountDownLatch(1);

        CpuResponse ws1Response = new CpuResponse(
                "RR",
                4,
                List.of(
                        new GanttSegment("P1", 0, 4),
                        new GanttSegment("P2", 4, 6)
                ),
                List.of(
                        new ProcessMetric("P1", 0, 4, 1, 4, 0),
                        new ProcessMetric("P2", 2, 2, 2, 6, 2)
                ),
                1.0,
                5.0,
                0.33,
                6
        );

        AlgorithmClient ws1Client = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) throws Exception {
                ws1Entered.countDown();
                try {
                    ws1StartLatch.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                } finally {
                    ws1FinishLatch.countDown();
                }
                return ws1Response;
            }
        };

        try {
            AtomicReference<String> baselineWs2Wait = new AtomicReference<>();
            AtomicReference<CpuController> cc1Ref = new AtomicReference<>();
            runOnFx(() -> {
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace();

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null);
                AppState.getInstance().clearSuppressCalculationOnNavigation();

                CpuController cc1 = ws1.getController();
                CpuController cc2 = ws2.getController();
                cc1Ref.set(cc1);

                // Cancel pending tasks on both to establish clean baseline
                cc1.cancelPendingTasks();
                cc2.cancelPendingTasks();

                baselineWs2Wait.set(cc2.getValAvgWait().getText());

                cc1.setValidationServiceForTesting(payload -> List.of());
                cc1.setAlgorithmClientForTesting(ws1Client);

                // Configure ws1: custom quantum, trigger run
                cc1.setSelectedAlgorithm("RR");
                cc1.getTxtQuantum().setText("4");
                cc1.getBtnCpuRun().fire();
                assertTrue(cc1.isBusy(), "ws1 must be busy with solve");

                // Switch to ws2 while ws1 is solving in background
                mgr.selectWorkspace(ws2);
                assertSame(ws2, mgr.getActiveWorkspace());
                assertTrue(ws2.getViewNode().isVisible());
                assertFalse(ws1.getViewNode().isVisible());

                // Configure ws2: completely different state
                cc2.setSelectedAlgorithm("MLFQ");
                cc2.getTxtMlfqQ0().setText("5");
                cc2.getTxtMlfqQ1().setText("10");
                cc2.getTxtMlfqQ2().setText("20");
                cc2.getTxtMlfqBoost().setText("50");
                assertEquals(baselineWs2Wait.get(), cc2.getValAvgWait().getText(), "ws2 metrics must match baseline");

                // Ensure Gantt panes are distinct instances
                assertNotNull(cc1.getGanttChartPane());
                assertNotNull(cc2.getGanttChartPane());
                assertNotSame(cc1.getGanttChartPane(), cc2.getGanttChartPane(), "GanttChartPanes must be independent instances");
            });

            // Wait until ws1 solver is actively blocked inside scheduleCpu
            assertTrue(ws1Entered.await(3, TimeUnit.SECONDS), "ws1 worker must enter scheduleCpu");

            // Release ws1 solve latch
            ws1StartLatch.countDown();

            // Wait for ws1 solver worker task to finish off FX
            Future<?> activeTask = cc1Ref.get().getActiveTask();
            assertNotNull(activeTask, "ws1 activeTask must exist");
            activeTask.get(3, TimeUnit.SECONDS);

            // Drain FX queue and assert
            runOnFx(() -> {
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getWorkspaces().get(0);
                CpuWorkspace ws2 = mgr.getWorkspaces().get(1);

                CpuController cc1 = ws1.getController();
                CpuController cc2 = ws2.getController();

                // ws1 completed with wait metric 1.00 and makespan 6
                assertEquals("1.00", cc1.getValAvgWait().getText(), "ws1 avg wait must reflect completed schedule");
                assertEquals("6", cc1.getValMakespan().getText(), "ws1 makespan must reflect completed schedule");
                assertNotNull(cc1.getCurrentResponse(), "ws1 must have response");
                assertEquals(2, cc1.getCurrentResponse().getSegments().size());
                assertEquals(2, cc1.getCurrentResponse().getMetrics().size());
                assertEquals(6, cc1.getCurrentResponse().getMakespan());

                // Assert actual rendered Gantt children and timeline axis labels
                assertEquals(2, cc1.getGanttChartPane().getTrack().getChildren().size(),
                        "ws1 Gantt track must contain exactly 2 rendered segment blocks");
                assertFalse(cc1.getGanttChartPane().getTimelineAxis().getChildren().isEmpty(),
                        "ws1 timeline axis must contain time ruler ticks");
                assertEquals(2, cc1.getTableCpu().getItems().size(), "ws1 TableView must contain 2 process metric rows");
                assertEquals("P1", cc1.getTableCpu().getItems().get(0).getProcessName());
                assertEquals("P2", cc1.getTableCpu().getItems().get(1).getProcessName());
                assertEquals("RR", cc1.getSelectedAlgorithm());
                assertEquals("4", cc1.getTxtQuantum().getText());
                assertEquals("Lower number = higher priority", cc1.getCmbPriorityMode().getValue());

                // ws2 remains active and completely unchanged by ws1's solve
                assertSame(ws2, mgr.getActiveWorkspace());
                assertEquals(baselineWs2Wait.get(), cc2.getValAvgWait().getText(), "ws2 wait metric must remain unchanged at baseline");
                assertEquals("MLFQ", cc2.getSelectedAlgorithm(), "ws2 algorithm must remain MLFQ");
                assertEquals("5", cc2.getTxtMlfqQ0().getText(), "ws2 MLFQ Q0 must remain 5");
                assertEquals("10", cc2.getTxtMlfqQ1().getText(), "ws2 MLFQ Q1 must remain 10");
                assertEquals("20", cc2.getTxtMlfqQ2().getText(), "ws2 MLFQ Q2 must remain 20");
                assertEquals("50", cc2.getTxtMlfqBoost().getText(), "ws2 MLFQ Boost must remain 50");
                assertEquals("3", cc2.getTxtQuantum().getText(), "ws2 quantum must remain default 3");
                assertEquals("Lower number = higher priority", cc2.getCmbPriorityMode().getValue());
                assertEquals(0, cc2.getTableCpu().getItems().size(), "ws2 table must maintain its initial 0 process items before running");
                assertNull(cc2.getCurrentResponse(), "ws2 currentResponse must remain null");
                assertEquals(0, cc2.getGanttChartPane().getTrack().getChildren().size(),
                        "ws2 Gantt track must remain empty (no bleed from ws1)");
                assertEquals(0, cc2.getGanttChartPane().getTimelineAxis().getChildren().size(),
                        "ws2 timeline axis must remain empty");

                // Dataset apply affects active workspace only
                DatasetSummaryDto summary = new DatasetSummaryDto(
                        "ds-cpu-custom", null, "tester", false, "CPU", "Custom CPU Dataset", "Workload", "PUBLIC", 1, 0, "now", "now"
                );
                DatasetDetailDto customDataset = new DatasetDetailDto(
                        summary,
                        """
                        [
                          {"name":"PX","arrival":0,"burst":7,"priority":3},
                          {"name":"PY","arrival":2,"burst":5,"priority":1}
                        ]""",
                        Map.of(
                                "algorithm", "Priority",
                                "priorityMode", "Higher number = higher priority",
                                "quantum", 6,
                                "mlfqQ0", 7,
                                "mlfqQ1", 14,
                                "mlfqQ2", 28,
                                "mlfqBoost", 70
                        )
                );
                cc2.loadDataset(customDataset);

                // Assert cc2 updated
                assertEquals("Priority", cc2.getSelectedAlgorithm(), "cc2 algorithm updated to Priority");
                assertEquals("Higher number = higher priority", cc2.getCmbPriorityMode().getValue());
                assertEquals(2, cc2.getTableCpu().getItems().size(), "cc2 table has 2 processes after dataset load");
                assertEquals("PX", cc2.getTableCpu().getItems().get(0).getProcessName());

                // Assert cc1 remained completely untouched by cc2's dataset load
                assertEquals("RR", cc1.getSelectedAlgorithm(), "cc1 algorithm remains RR");
                assertEquals("4", cc1.getTxtQuantum().getText(), "cc1 quantum remains 4");
                assertEquals("1.00", cc1.getValAvgWait().getText(), "cc1 metrics unchanged");
                assertEquals(2, cc1.getTableCpu().getItems().size(), "cc1 table unchanged");
                assertEquals("P1", cc1.getTableCpu().getItems().get(0).getProcessName());
                assertEquals(2, cc1.getGanttChartPane().getTrack().getChildren().size(), "cc1 Gantt unchanged");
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
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace();

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null);

                // Make ws2 active
                mgr.selectWorkspace(ws2);
                assertSame(ws2.getController(), main.getCpuController(), "getCpuController must route to active workspace");
                assertSame(ws2.getController(), main.getController("cpu"), "getController('cpu') must route to active workspace");

                // Build a distinct CPU dataset detail DTO with custom processes
                DatasetSummaryDto summary = new DatasetSummaryDto(
                        "ds-cpu-1", null, "tester", false, "CPU", "Server Batch", "Workload", "PUBLIC", 1, 0, "now", "now"
                );
                String customPayload = """
                        [
                          {"name":"PX1","arrival":0,"burst":10,"priority":1},
                          {"name":"PX2","arrival":2,"burst":8,"priority":2}
                        ]""";
                DatasetDetailDto detail = new DatasetDetailDto(
                        summary,
                        customPayload,
                        Map.of("algorithm", "SJF", "quantum", 6, "priorityMode", "Higher number = higher priority")
                );

                // Dispatch dataset load to active workspace via main controller
                main.getCpuController().loadDataset(detail);

                // Verify active workspace (ws2) received the dataset
                CpuController cc2 = ws2.getController();
                assertTrue(cc2.getCpuPayload().contains("PX1") && cc2.getCpuPayload().contains("PX2"), "ws2 payload must contain dataset processes");
                assertEquals("SJF", cc2.getSelectedAlgorithm(), "ws2 algorithm must be SJF");

                // Verify inactive workspace (ws1) is COMPLETELY UNTOUCHED
                CpuController cc1 = ws1.getController();
                assertFalse(cc1.getCpuPayload().contains("PX1"), "ws1 payload must NOT contain dataset processes");
                assertNotEquals("SJF", cc1.getSelectedAlgorithm(), "ws1 algorithm must remain RR");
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
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace();

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null);

                mgr.selectWorkspace(ws1);
                assertSame(ws1, mgr.getActiveWorkspace());

                // Open modal
                main.openSharedInputModal("Modal Title", "Modal Subtitle", ws1.getController().getBtnAdvancedCpu());
                assertTrue(main.isWorkspaceSwitchBlocked(), "Switching blocked while modal open");
                assertTrue(mgr.getTabsBar().isDisable(), "Tabs bar disabled while modal open");

                // 1. Switching blocked
                mgr.selectWorkspace(ws2);
                assertSame(ws1, mgr.getActiveWorkspace(), "Select workspace must be blocked during modal");

                // 2. User creation blocked
                CpuWorkspace wsBlocked = mgr.createWorkspace("Should Fail");
                assertNull(wsBlocked, "createWorkspace must return null while modal is open");
                assertEquals(2, mgr.getWorkspaces().size(), "Workspace count must remain 2");

                // 3. Close blocked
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
    @DisplayName("10. Modal owner isolation: inactive controller cancel does NOT close another workspace's modal, stale results dropped")
    void testModalOwnerIsolationAndStaleModalCallbacks() throws Exception {
        MainController main = loadMainController();
        AtomicBoolean comp1Released = new AtomicBoolean(false);
        CountDownLatch comp1Entered = new CountDownLatch(1);
        CountDownLatch comp1Release = new CountDownLatch(1);
        CountDownLatch comp1WorkerDone = new CountDownLatch(1);

        CpuComparisonSnapshot snap1 = CpuComparisonSnapshot.capture(
                CpuController.DEFAULT_PAYLOAD, "3", "Lower number = higher priority", "2", "4", "8", "20"
        );
        List<CpuResponse> respList1 = List.of(
                new CpuResponse("FCFS", 3, List.of(), List.of(), 5.0, 10.0, 0.2, 20),
                new CpuResponse("SJF", 3, List.of(), List.of(), 4.0, 9.0, 0.2, 20),
                new CpuResponse("Priority", 3, List.of(), List.of(), 6.0, 11.0, 0.2, 20),
                new CpuResponse("RR", 3, List.of(), List.of(), 5.5, 10.5, 0.2, 20),
                new CpuResponse("SRTF", 3, List.of(), List.of(), 3.5, 8.5, 0.2, 20),
                new CpuResponse("MLFQ", 3, List.of(), List.of(), 4.5, 9.5, 0.2, 20)
        );
        CpuComparisonResult comp1Result = CpuComparisonResult.build(snap1, respList1);

        List<CpuResponse> respList2 = List.of(
                new CpuResponse("FCFS", 3, List.of(), List.of(), 2.0, 6.0, 0.5, 10),
                new CpuResponse("SJF", 3, List.of(), List.of(), 1.5, 5.5, 0.5, 10),
                new CpuResponse("Priority", 3, List.of(), List.of(), 3.0, 7.0, 0.5, 10),
                new CpuResponse("RR", 3, List.of(), List.of(), 2.5, 6.5, 0.5, 10),
                new CpuResponse("SRTF", 3, List.of(), List.of(), 1.0, 5.0, 0.5, 10),
                new CpuResponse("MLFQ", 3, List.of(), List.of(), 2.0, 6.0, 0.5, 10)
        );
        CpuComparisonResult comp2Result = CpuComparisonResult.build(snap1, respList2);

        CpuComparisonService controlledComparisonService = new CpuComparisonService() {
            @Override
            public CpuComparisonResult compare(CpuComparisonSnapshot snapshot) {
                return comp1Result;
            }

            @Override
            public CpuComparisonResult compare(CpuComparisonSnapshot snapshot, BooleanSupplier cancellationCheck) throws Exception {
                comp1Entered.countDown();
                try {
                    while (!comp1Released.get()) {
                        try {
                            comp1Release.await();
                        } catch (InterruptedException ignored) {
                            // Service latch ignores interruption UNTIL release
                        }
                    }
                    return comp1Result;
                } finally {
                    comp1WorkerDone.countDown();
                }
            }
        };

        try {
            AtomicReference<CpuController> cc1Ref = new AtomicReference<>();
            AtomicReference<CpuController> cc2Ref = new AtomicReference<>();
            AtomicReference<CpuComparisonModalController> modalRef = new AtomicReference<>();

            runOnFx(() -> {
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace();

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null);

                CpuController cc1 = ws1.getController();
                CpuController cc2 = ws2.getController();
                cc1Ref.set(cc1);
                cc2Ref.set(cc2);

                cc1.setComparisonServiceForTesting(controlledComparisonService);

                // ws1 opens comparison modal
                mgr.selectWorkspace(ws1);
                cc1.openCpuComparisonModal();
                assertTrue(main.isCpuComparisonModalActive(), "Comparison modal must be active");
                assertEquals(cc1, main.getCpuComparisonModalOwner(), "cc1 must be owner");

                CpuComparisonModalController modal = main.getCpuComparisonModalController();
                modalRef.set(modal);
                assertTrue(modal.isOwnedBy(cc1), "Modal must be owned by cc1");
            });

            // Wait until cc1 worker has entered compare()
            assertTrue(comp1Entered.await(3, TimeUnit.SECONDS), "Worker must enter compare");

            // Capture original task BEFORE close
            Future<?> originalTask1 = cc1Ref.get().getActiveComparisonTask();
            assertNotNull(originalTask1, "Original task 1 must not be null before close");

            // Close the modal from cc1
            runOnFx(() -> {
                main.closeModal();
                assertFalse(main.isCpuComparisonModalActive(), "Modal must be closed");
                assertNull(main.getCpuComparisonModalOwner(), "Owner must be null");

                // Now ws2 becomes active and opens comparison modal with fast instant service
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws2 = mgr.getWorkspaces().get(1);
                mgr.selectWorkspace(ws2);

                CpuController cc2 = cc2Ref.get();
                cc2.setComparisonServiceForTesting(new CpuComparisonService() {
                    @Override
                    public CpuComparisonResult compare(CpuComparisonSnapshot snapshot) {
                        return comp2Result;
                    }

                    @Override
                    public CpuComparisonResult compare(CpuComparisonSnapshot snapshot, BooleanSupplier cancellationCheck) {
                        return comp2Result;
                    }
                });

                cc2.openCpuComparisonModal();
                assertTrue(main.isCpuComparisonModalActive(), "Modal must be active for ws2");
                assertEquals(cc2, main.getCpuComparisonModalOwner(), "cc2 must be owner");
                assertTrue(modalRef.get().isOwnedBy(cc2), "Modal must now be owned by cc2");
            });

            // Wait for ws2 comparison task to complete
            Future<?> activeComp2 = cc2Ref.get().getActiveComparisonTask();
            if (activeComp2 != null) {
                activeComp2.get(3, TimeUnit.SECONDS);
            }
            runOnFx(() -> {});

            // Assert modal 2 is ready before release
            runOnFx(() -> {
                assertTrue(main.isCpuComparisonModalActive());
                assertEquals(cc2Ref.get(), main.getCpuComparisonModalOwner(), "Modal owner must be cc2 before release");
                assertNotNull(modalRef.get().getCurrentResult(), "Modal must have ws2 result");
                assertSame(modalRef.get().getCurrentResult(), main.getCpuComparisonModalController().getCurrentResult());
            });

            // Release cc1's delayed worker now that modal is owned by cc2
            assertEquals(cc2Ref.get(), main.getCpuComparisonModalOwner(), "Modal owner must be cc2 at release");
            comp1Released.set(true);
            comp1Release.countDown();

            // Await workerDone after modal2 ready; do NOT swallow timeout!
            assertTrue(comp1WorkerDone.await(5, TimeUnit.SECONDS), "Worker 1 must finish after release");

            try {
                originalTask1.get(2, TimeUnit.SECONDS);
            } catch (Exception ignored) {}

            // Drain FX queue
            runOnFx(() -> {});

            // Verify: Modal result belongs to cc2 (not cc1), and inactive controller (cc1) cancelling/disposing must NOT close cc2's modal
            runOnFx(() -> {
                assertTrue(main.isCpuComparisonModalActive(), "cc2 modal must still be active");
                assertEquals(cc2Ref.get(), main.getCpuComparisonModalOwner());
                assertSame(modalRef.get().getCurrentResult(), main.getCpuComparisonModalController().getCurrentResult());
                assertNotNull(modalRef.get().getCurrentResult(), "cc2 result must not be null");
                assertSame(comp2Result, modalRef.get().getCurrentResult(), "Modal result must be comp2Result");
                assertNotSame(comp1Result, modalRef.get().getCurrentResult(), "Modal result must not be comp1Result");
                assertEquals(2.0, modalRef.get().getCurrentResult().getEntry("FCFS").getAvgWait(), 0.001);
                assertEquals(5.0, comp1Result.getEntry("FCFS").getAvgWait(), 0.001);

                // Trigger cancelPendingTasks or dispose on cc1
                cc1Ref.get().cancelPendingTasks();
                assertTrue(main.isCpuComparisonModalActive(), "cc1 cancelPendingTasks must NOT close cc2 modal");

                // Even dispose on cc1 must not close cc2 modal
                cc1Ref.get().dispose();
                assertTrue(main.isCpuComparisonModalActive(), "cc1 dispose must NOT close cc2 modal");

                main.closeModal();
            });
        } finally {
            comp1Released.set(true);
            comp1Release.countDown();
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("11. Navigation persistence: leaving CPU to Graph/Overview and returning retains workspaces and active selection")
    void testNavigationPersistence() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace();

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null);

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws3 = mgr.createWorkspace(null);

                // Select ws2
                mgr.selectWorkspace(ws2);
                assertSame(ws2, mgr.getActiveWorkspace());
                assertTrue(mgr.getTabsBar().isVisible(), "Tabs bar visible in CPU navigation");

                // Navigate to Graph
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("graph");
                assertFalse(mgr.getTabsBar().isVisible(), "CPU tabs bar must be hidden in Graph navigation");
                assertFalse(mgr.getCpuContainer().isVisible(), "CPU workspaces container hidden in Graph navigation");

                // Open workspaces and selected workspace retained in memory
                assertEquals(3, mgr.getWorkspaces().size(), "All 3 workspaces retained in memory");
                assertSame(ws2, mgr.getActiveWorkspace(), "Selected workspace retained in memory");

                // Navigate back to CPU
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                assertTrue(mgr.getTabsBar().isVisible(), "Tabs bar restored in CPU navigation");
                assertTrue(mgr.getCpuContainer().isVisible(), "CPU container restored in CPU navigation");

                // Same workspaces and active selection intact
                assertEquals(3, mgr.getWorkspaces().size());
                assertSame(ws2, mgr.getActiveWorkspace(), "ws2 still active on returning to CPU");
                assertTrue(ws2.getViewNode().isVisible(), "ws2 view visible");
                assertFalse(ws1.getViewNode().isVisible());
                assertFalse(ws3.getViewNode().isVisible());
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("12. Narrow topbar layout bounds (960px & 1024px) with Trial badge, 3 long titles, theme toggle visible & tab focus")
    void testNarrowTopbarLayoutAndVisibleFocus() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                // Enter Trial to show Trial badge
                AppState.getInstance().enterTrial();
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();

                CpuWorkspace ws1 = mgr.getActiveWorkspace();
                ws1.setTitle("Workload Batch High-Priority 2026");

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace("Interactive Time-Sharing Server Cluster");

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws3 = mgr.createWorkspace("Real-Time Telemetry Processing Engine");

                // Test at both 1024px and 960px narrow viewports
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
                    for (CpuWorkspace ws : mgr.getWorkspaces()) {
                        assertTrue(ws.getTabNode().isVisible());
                        assertTrue(ws.getCloseButton().isVisible());
                        assertTrue(ws.getCloseButton().getBoundsInParent().getMaxX() <= ws.getTabNode().getWidth() + 1.0,
                                "Close button must be bounded within tab node");
                    }
                }

                // Visible focus styling test for active tab
                ws1.setActive(true);
                assertTrue(ws1.getTabNode().isFocusTraversable(), "Active tab must be focus traversable");
                ws1.getTabNode().requestFocus();
                assertTrue(ws1.getTabNode().getStyleClass().contains("cpu-tab-active"), "Active tab has cpu-tab-active class");
                assertTrue(ws1.getTabNode().isFocused(), "Active tab node is focused");
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("13. Simulation modal owner isolation: inactive cc1 cancelPendingTasks/setupDefaultState/dispose must NOT close/cancel/reset ws2 modal")
    void testSimulationModalOwnerIsolationAndNoCrossWorkspaceCancellation() throws Exception {
        MainController main = loadMainController();
        CountDownLatch ws2SimLatch = new CountDownLatch(1);
        CpuSimulationTrace ws2Trace = createValidSimulationTrace("RR", "3");

        try {
            AtomicReference<CpuController> cc1Ref = new AtomicReference<>();
            AtomicReference<CpuController> cc2Ref = new AtomicReference<>();
            AtomicReference<CpuSimulationModalController> simModalRef = new AtomicReference<>();

            runOnFx(() -> {
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace();

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null);

                CpuController cc1 = ws1.getController();
                CpuController cc2 = ws2.getController();
                cc1Ref.set(cc1);
                cc2Ref.set(cc2);

                cc2.setSimulationTraceProviderForTesting(snapshot -> {
                    ws2SimLatch.countDown();
                    return ws2Trace;
                });

                // ws2 opens simulation modal
                mgr.selectWorkspace(ws2);
                cc2.openCpuSimulationModal();

                assertTrue(main.isCpuSimulationModalActive(), "ws2 simulation modal must be active");
                assertEquals(cc2, main.getCpuSimulationModalOwner(), "Modal owner must be cc2");

                CpuSimulationModalController simModal = main.getCpuSimulationModalController();
                assertNotNull(simModal);
                assertTrue(simModal.isOwnedBy(cc2));
                simModalRef.set(simModal);
            });

            assertTrue(ws2SimLatch.await(3, TimeUnit.SECONDS), "ws2 simulation trace generation must be invoked");
            Future<?> activeTask = cc2Ref.get().getActiveSimulationTask();
            if (activeTask != null) {
                activeTask.get(3, TimeUnit.SECONDS);
            }
            runOnFx(() -> {});

            runOnFx(() -> {
                CpuController cc1 = cc1Ref.get();
                CpuController cc2 = cc2Ref.get();
                CpuSimulationModalController simModal = simModalRef.get();

                // Assert actual modal getSession nonnull + readyView visible/session trace and meaningful current frame after delivery
                assertNotNull(simModal.getSession(), "Replay session must not be null");
                assertNotNull(simModal.getReadyScrollPane(), "Ready view scroll pane must exist");
                assertTrue(simModal.getReadyScrollPane().isVisible(), "Ready view must be visible");
                assertNotNull(simModal.getCurrentTrace(), "Current trace must not be null");
                assertTrue(simModal.getCurrentTrace().getFrameCount() > 0, "Current trace must have frames");
                assertNotNull(simModal.getSession().getView(), "Replay view must not be null");
                assertEquals(0, simModal.getSession().getCurrentFrameIndex(), "Session must be initialized at frame 0");

                // Capture state before inactive controller operations
                Object ownerBefore = simModal.getOwner();
                CpuSimulationTrace traceBefore = simModal.getCurrentTrace();
                CpuSimulationSnapshot snapBefore = simModal.getCurrentSnapshot();
                assertEquals(cc2, ownerBefore);

                // 1. Inactive cc1 calls setupDefaultState() -> MUST NOT close ws2 modal
                cc1.setupDefaultState();
                assertTrue(main.isCpuSimulationModalActive(), "cc1 setupDefaultState must NOT close ws2 modal");
                assertSame(ownerBefore, simModal.getOwner());
                assertSame(traceBefore, simModal.getCurrentTrace());
                assertSame(snapBefore, simModal.getCurrentSnapshot());
                assertNotNull(simModal.getSession());
                assertTrue(simModal.getReadyScrollPane().isVisible());

                // 2. Inactive cc1 calls cancelPendingTasks() on FX -> MUST NOT close ws2 modal
                cc1.cancelPendingTasks();
                assertTrue(main.isCpuSimulationModalActive(), "cc1 cancelPendingTasks on FX must NOT close ws2 modal");
                assertSame(ownerBefore, simModal.getOwner());
                assertSame(traceBefore, simModal.getCurrentTrace());
                assertNotNull(simModal.getSession());
                assertTrue(simModal.getReadyScrollPane().isVisible());
            });

            // 3. Off-FX inactive cancel while cc1 is STILL LIVE before dispose!
            // Assert ws2 modal session/trace/future remain intact
            CompletableFuture.runAsync(() -> cc1Ref.get().cancelPendingTasks()).get(2, TimeUnit.SECONDS);
            runOnFx(() -> {});
            runOnFx(() -> {
                CpuSimulationModalController simModal = simModalRef.get();
                assertTrue(main.isCpuSimulationModalActive(), "cc1 off-FX cancelPendingTasks queued action must NOT close ws2 modal");
                assertEquals(cc2Ref.get(), simModal.getOwner());
                assertNotNull(simModal.getCurrentTrace());
                assertNotNull(simModal.getSession());
                assertTrue(simModal.getReadyScrollPane().isVisible());
            });

            // 4. Inactive cc1 calls dispose() -> MUST NOT close ws2 modal
            runOnFx(() -> {
                CpuController cc1 = cc1Ref.get();
                CpuSimulationModalController simModal = simModalRef.get();
                cc1.dispose();
                assertTrue(main.isCpuSimulationModalActive(), "cc1 dispose must NOT close ws2 modal");
                assertEquals(cc2Ref.get(), simModal.getOwner());
                assertNotNull(simModal.getCurrentTrace());
                assertNotNull(simModal.getSession());
                assertTrue(simModal.getReadyScrollPane().isVisible());

                // 5. Active cc2 (the owner) cancels -> MUST close modal
                cc2Ref.get().cancelPendingTasks();
                assertFalse(main.isCpuSimulationModalActive(), "cc2 cancelPendingTasks MUST close cc2 modal");
                assertNull(main.getCpuSimulationModalOwner(), "Owner must be cleared on close");
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("14. Real stale simulation result after modal reused by ws2: cc1 delayed trace does not overwrite ws2 trace/snapshot")
    void testRealStaleSimulationResultAfterModalReusedByWs2() throws Exception {
        MainController main = loadMainController();
        AtomicBoolean cc1SimReleased = new AtomicBoolean(false);
        CountDownLatch cc1SimEntered = new CountDownLatch(1);
        CountDownLatch cc1SimRelease = new CountDownLatch(1);
        CountDownLatch cc1SimWorkerDone = new CountDownLatch(1);

        CpuSimulationTrace ws1Trace = createValidSimulationTrace("FCFS", "3");
        CpuSimulationTrace ws2Trace = createValidSimulationTrace("RR", "4");

        try {
            AtomicReference<CpuController> cc1Ref = new AtomicReference<>();
            AtomicReference<CpuController> cc2Ref = new AtomicReference<>();
            AtomicReference<CpuSimulationModalController> modalRef = new AtomicReference<>();
            AtomicReference<Future<?>> task1Ref = new AtomicReference<>();

            runOnFx(() -> {
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace();

                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                CpuWorkspace ws2 = mgr.createWorkspace(null);

                CpuController cc1 = ws1.getController();
                CpuController cc2 = ws2.getController();
                cc1Ref.set(cc1);
                cc2Ref.set(cc2);

                cc1.setSelectedAlgorithm("FCFS");

                cc1.setSimulationTraceProviderForTesting(snapshot -> {
                    cc1SimEntered.countDown();
                    try {
                        while (!cc1SimReleased.get()) {
                            try {
                                cc1SimRelease.await();
                            } catch (InterruptedException ignored) {
                                // Service latch ignores interruption UNTIL release
                            }
                        }
                        return ws1Trace;
                    } finally {
                        cc1SimWorkerDone.countDown();
                    }
                });

                // ws1 opens modal with slow worker
                mgr.selectWorkspace(ws1);
                cc1.openCpuSimulationModal();
                assertTrue(main.isCpuSimulationModalActive());
                assertEquals(cc1, main.getCpuSimulationModalOwner());
                modalRef.set(main.getCpuSimulationModalController());
            });

            // Wait until cc1 worker has entered simulation generation
            assertTrue(cc1SimEntered.await(3, TimeUnit.SECONDS), "cc1 simulation worker must enter generateTrace");

            // Capture original task BEFORE close
            Future<?> originalTask1 = cc1Ref.get().getActiveSimulationTask();
            assertNotNull(originalTask1, "Original task 1 must not be null before close");
            task1Ref.set(originalTask1);

            // Close modal while cc1 task is still computing
            runOnFx(() -> {
                main.closeModal();
                assertFalse(main.isCpuSimulationModalActive());

                // ws2 now becomes active and opens simulation modal with fast result
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                mgr.selectWorkspace(mgr.getWorkspaces().get(1));
                CpuController cc2 = cc2Ref.get();
                cc2.setSelectedAlgorithm("RR");
                cc2.getTxtQuantum().setText("4");
                cc2.setSimulationTraceProviderForTesting(snapshot -> ws2Trace);
                cc2.openCpuSimulationModal();

                assertTrue(main.isCpuSimulationModalActive());
                assertEquals(cc2, main.getCpuSimulationModalOwner());
                assertTrue(modalRef.get().isOwnedBy(cc2));
            });

            // Drain ws2 simulation task
            Future<?> activeTask2 = cc2Ref.get().getActiveSimulationTask();
            if (activeTask2 != null) {
                activeTask2.get(3, TimeUnit.SECONDS);
            }
            runOnFx(() -> {
                CpuSimulationModalController modal = modalRef.get();
                assertSame(ws2Trace, modal.getCurrentTrace(), "ws2 trace must be delivered");
                assertNotNull(modal.getSession(), "ws2 session must not be null");
                assertNotNull(modal.getReadyScrollPane(), "Ready view must exist");
                assertTrue(modal.getReadyScrollPane().isVisible(), "Ready view must be visible");
                assertEquals(0, modal.getSession().getCurrentFrameIndex());
                assertNotNull(modal.getCurrentSnapshot());
                assertEquals("RR", modal.getCurrentSnapshot().getAlgorithm());
            });

            // Release cc1 delayed worker now that modal belongs to cc2
            // Test controlled result must arrive after owner change (assert owner at release)
            assertEquals(cc2Ref.get(), main.getCpuSimulationModalOwner(), "Modal owner must be cc2 at release");
            cc1SimReleased.set(true);
            cc1SimRelease.countDown();

            assertTrue(cc1SimWorkerDone.await(5, TimeUnit.SECONDS), "cc1 simulation worker must complete after release");

            try {
                originalTask1.get(2, TimeUnit.SECONDS);
            } catch (Exception ignored) {}

            // Drain FX queue
            runOnFx(() -> {});

            // Assert: Modal trace and snapshot STILL belong to ws2! cc1's delayed result did NOT overwrite!
            runOnFx(() -> {
                CpuSimulationModalController modal = modalRef.get();
                assertTrue(main.isCpuSimulationModalActive());
                assertEquals(cc2Ref.get(), main.getCpuSimulationModalOwner());
                assertSame(ws2Trace, modal.getCurrentTrace(), "Delayed cc1 trace must NOT overwrite ws2 modal trace");
                assertNotNull(modal.getSession(), "Session must still belong to ws2");
                assertTrue(modal.getReadyScrollPane().isVisible());
                assertEquals("RR", modal.getCurrentSnapshot().getAlgorithm());
                assertNotEquals("FCFS", modal.getCurrentSnapshot().getAlgorithm(), "Snapshot must not belong to ws1");
                main.closeModal();
            });
        } finally {
            cc1SimReleased.set(true);
            cc1SimRelease.countDown();
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("15. Queued stale scheduling success while newer request active leaves newer busy and future intact")
    void testQueuedStaleSchedulingSuccessWhileNewerRequestActiveLeavesNewerBusyAndFutureIntact() throws Exception {
        CountDownLatch req1Entered = new CountDownLatch(1);
        CountDownLatch req1Release = new CountDownLatch(1);
        CountDownLatch fxEntered = new CountDownLatch(1);
        CountDownLatch fxRelease = new CountDownLatch(1);

        CpuResponse req1Response = new CpuResponse(
                "RR", 3,
                List.of(new GanttSegment("P1", 0, 10)),
                List.of(new ProcessMetric("P1", 0, 10, 1, 10, 0)),
                0.0, 10.0, 0.1, 10
        );

        AlgorithmClient controlledClient = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) throws Exception {
                req1Entered.countDown();
                assertTrue(req1Release.await(5, TimeUnit.SECONDS));
                return req1Response;
            }
        };

        MainController main = loadMainController();
        try {
            AtomicReference<CpuController> ccRef = new AtomicReference<>();
            AtomicReference<String> baselineAvgWait = new AtomicReference<>();

            runOnFx(() -> {
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws = mgr.getActiveWorkspace();
                CpuController cc = ws.getController();
                ccRef.set(cc);

                cc.cancelPendingTasks();
                baselineAvgWait.set(cc.getValAvgWait().getText());
                cc.setValidationServiceForTesting(payload -> List.of());
                cc.setAlgorithmClientForTesting(controlledClient);

                // Trigger request 1
                cc.getBtnCpuRun().fire();
                assertTrue(cc.isBusy());
            });

            // 1. Wait until worker enters scheduleCpu
            assertTrue(req1Entered.await(3, TimeUnit.SECONDS));

            // 2. Pause FX queue
            Platform.runLater(() -> {
                fxEntered.countDown();
                try {
                    fxRelease.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(fxEntered.await(3, TimeUnit.SECONDS));

            // 3. Release request 1 worker and await its future off-FX so Platform.runLater is QUEUED behind blocker
            req1Release.countDown();
            Future<?> activeTask = ccRef.get().getActiveTask();
            assertNotNull(activeTask);
            activeTask.get(3, TimeUnit.SECONDS);

            // 4. While stale request 1 is waiting on FX queue: simulate newer in-flight request 2
            // Increment executionVersion, set busy = true, set activeTask = req2Future
            CpuController cc = ccRef.get();
            var execField = CpuController.class.getDeclaredField("executionVersion");
            execField.setAccessible(true);
            var ver = (java.util.concurrent.atomic.AtomicLong) execField.get(cc);
            ver.incrementAndGet();

            var busyField = CpuController.class.getDeclaredField("busy");
            busyField.setAccessible(true);
            busyField.set(cc, true);

            CompletableFuture<Void> req2Future = new CompletableFuture<>();
            var taskField = CpuController.class.getDeclaredField("activeTask");
            taskField.setAccessible(true);
            taskField.set(cc, req2Future);

            // 5. Unpause FX queue to let stale request 1 execute
            fxRelease.countDown();

            // 6. Drain FX queue
            runOnFx(() -> {});

            // 7. Verify stale request 1 DID NOT clear request 2's busy or activeTask, and DID NOT update UI
            assertTrue(cc.isBusy(), "Stale success must not clear active busy state of newer request");
            assertSame(req2Future, cc.getActiveTask(), "Stale success must not clear activeTask of newer request");
            assertEquals(baselineAvgWait.get(), cc.getValAvgWait().getText(), "Stale success must not update UI");
        } finally {
            req1Release.countDown();
            fxRelease.countDown();
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("16. Lifecycle: all 3 executors shutdown, dispose idempotency, manager disposed guard, generation listener unhooked")
    void testLifecycleIdempotencyAndListenerRemoval() throws Exception {
        MainController main = loadMainController();
        try {
            AtomicReference<CpuController> cc1Ref = new AtomicReference<>();
            AtomicReference<CpuWorkspaceManager> mgrRef = new AtomicReference<>();

            runOnFx(() -> {
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                mgrRef.set(mgr);
                CpuWorkspace ws1 = mgr.getActiveWorkspace();
                cc1Ref.set(ws1.getController());
            });

            CpuController cc1 = cc1Ref.get();
            CpuWorkspaceManager mgr = mgrRef.get();

            // 1. First dispose call
            runOnFx(cc1::dispose);
            assertTrue(cc1.isDisposed(), "Controller must be disposed");
            assertTrue(cc1.isExecutorShutdown(), "Scheduling executor must be shutdown");
            assertTrue(cc1.isComparisonExecutorShutdown(), "Comparison executor must be shutdown");
            assertTrue(cc1.isSimulationExecutorShutdown(), "Simulation executor must be shutdown");
            assertTrue(cc1.areAllExecutorsShutdown(), "All 3 executors must be shutdown");

            // 2. Second dispose call -> idempotent without error or repeating side-effects
            assertDoesNotThrow(() -> runOnFx(cc1::dispose), "Repeated dispose must be idempotent");
            assertTrue(cc1.isDisposed());

            // 3. Generation / Navigation listeners unhooked: executionVersion unchanged
            long ver = cc1.getExecutionVersion();
            runOnFx(() -> {
                cc1.cancelPendingTasks();
                AppState.getInstance().navigateTo("graph");
                AppState.getInstance().navigateTo("overview");
                ClientSessionCoordinator.getInstance().enterTrial();
            });
            assertEquals(ver, cc1.getExecutionVersion(), "Disposed controller executionVersion must remain unchanged after events");

            // 4. Manager dispose guard prevents re-creation
            runOnFx(() -> {
                mgr.disposeAll();
                assertTrue(mgr.isDisposed(), "Manager must be marked disposed");
                assertEquals(0, mgr.getWorkspaces().size(), "Workspaces must be cleared");

                // Creation attempted after disposal must return null
                CpuWorkspace wsRecreate = mgr.createWorkspace("CPU Recreate");
                assertNull(wsRecreate, "createWorkspace must return null after disposal");
                mgr.ensureInitialWorkspace();
                assertEquals(0, mgr.getWorkspaces().size(), "ensureInitialWorkspace must not create workspaces after disposal");
            });
        } finally {
            runOnFx(main::disposePermanently);
        }
    }

    @Test
    @DisplayName("17. Modal one-arg overloads assign active CPU controller as owner, and Trial prompt behavior preserved")
    void testModalOneArgOverloadsAssignActiveOwner() throws Exception {
        MainController main = loadMainController();
        try {
            runOnFx(() -> {
                AppState.getInstance().setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                CpuWorkspace ws1 = mgr.getActiveWorkspace();
                CpuController cc1 = ws1.getController();

                // Test one-arg openCpuComparisonModal
                CpuComparisonModalController compModal = main.openCpuComparisonModal(cc1.getBtnCpuCompare());
                assertNotNull(compModal);
                assertEquals(cc1, main.getCpuComparisonModalOwner(), "One-arg openCpuComparisonModal must assign active CPU controller as owner");
                assertTrue(compModal.isOwnedBy(cc1));
                assertTrue(main.isCpuComparisonModalActiveFor(cc1));
                assertFalse(main.isCpuComparisonModalActiveFor(new Object()), "Other candidate must NOT match modal owner");
                main.closeModal();

                // Test one-arg openCpuSimulationModal
                CpuSimulationModalController simModal = main.openCpuSimulationModal(cc1.getBtnCpuSimulate());
                assertNotNull(simModal);
                assertEquals(cc1, main.getCpuSimulationModalOwner(), "One-arg openCpuSimulationModal must assign active CPU controller as owner");
                assertTrue(simModal.isOwnedBy(cc1));
                assertTrue(main.isCpuSimulationModalActiveFor(cc1));
                assertFalse(main.isCpuSimulationModalActiveFor(new Object()), "Other candidate must NOT match modal owner");
                main.closeModal();

                // Test Trial mode prompt behavior: Trial mode must block opening simulation modal and return null
                AppState.getInstance().enterTrial();
                Platform.runLater(com.algorithmstudio.util.TrialLockHelper::closeActiveDialog);
                CpuSimulationModalController trialSimModal = main.openCpuSimulationModal(cc1.getBtnCpuSimulate());
                assertNull(trialSimModal, "Simulation modal must return null in Trial mode");
                assertFalse(main.isCpuSimulationModalActive(), "Simulation modal must not become active in Trial mode");
                com.algorithmstudio.util.TrialLockHelper.closeActiveDialog();
            });
        } finally {
            runOnFx(() -> {
                com.algorithmstudio.util.TrialLockHelper.closeActiveDialog();
                AppState.getInstance().resetForTesting();
                AppState.getInstance().setCurrentUser(new User("tester", "pass", "Test User", "other", null));
                main.disposePermanently();
            });
        }
    }
}
