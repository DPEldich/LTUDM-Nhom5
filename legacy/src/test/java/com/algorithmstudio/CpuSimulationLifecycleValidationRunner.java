package com.algorithmstudio;

import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.controller.CpuSimulationModalController;
import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.service.cpu.CpuSchedulingEngine;
import com.algorithmstudio.service.cpu.replay.CpuReplayState;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

/**
 * Lifecycle and Interruption Validation Runner for ANIM-CPU-03 (Step-by-Step CPU Simulation Modal).
 * Validates:
 * - Deterministic worker thread interruption across 6 close routes (header, footer, escape, main, navigation, hide).
 * - Future.cancel(true) and generation checks prevent stale late callbacks from contaminating new sessions.
 * - Idempotent cleanup: stops Timeline, closes session, nullifies trace/snapshot, clears queues/table/Gantt.
 * - Playing state immediately stopped and cancelled upon modal dismissal.
 * - Reopen freshness: captures latest input/configs, resets speed to default 1.0x, Frame 0 READY state.
 * - Default button suspension: main btnCpuRun default button suspended while modal active, Enter key does not trigger execution.
 * - Focus management: Escape key closes modal and returns focus to btnCpuSimulate.
 * - Normal reset / committed apply automatically invalidates existing active simulation modal.
 */
public final class CpuSimulationLifecycleValidationRunner extends Application {

    private Stage window;
    private Scene scene;
    private MainController main;
    private CpuController cpu;
    private int checks = 0;

    public static void main(String[] args) {
        Application.launch(CpuSimulationLifecycleValidationRunner.class, args);
    }

    @Override
    public void start(Stage stage) {
        Platform.setImplicitExit(false);
        this.window = stage;
        new Thread(() -> {
            try {
                runSuite();
                Platform.runLater(window::close);
                System.out.println("CPU_SIMULATION_LIFECYCLE_PASS checks=" + checks);
                Platform.exit();
                System.exit(0);
            } catch (Throwable t) {
                t.printStackTrace();
                Platform.runLater(window::close);
                System.exit(1);
            }
        }, "cpu-simulation-lifecycle-test").start();
    }

    private void runSuite() throws Exception {
        // 1. Initialize Application Shell and navigate to CPU Workspace
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(), 1366, 768);
                main = loader.getController();
                ThemeManager.setScene(scene);
                window.setScene(scene);
                window.show();
                main.showView("cpu");
                cpu = (CpuController) main.getController("cpu");
                cpu.setSuppressAlertsForTesting(true);
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });

        await(() -> !cpu.isBusy());
        CpuResponse[] baselineResult = {null};
        fx(() -> baselineResult[0] = cpu.getCurrentResponse());
        require(baselineResult[0] != null, "Main CPU baseline response ready");

        // 2. Validate All 6 Close Routes with Injected Latch Interruption
        for (String route : new String[]{"header", "footer", "escape", "main", "navigation", "hide"}) {
            CountDownLatch started = new CountDownLatch(1);
            CountDownLatch interrupted = new CountDownLatch(1);

            fx(() -> {
                cpu.setSimulationTraceProviderForTesting(snapshot -> {
                    started.countDown();
                    try {
                        new CountDownLatch(1).await();
                    } catch (InterruptedException expected) {
                        interrupted.countDown();
                        throw expected;
                    }
                    throw new AssertionError("Unreachable trace generator release");
                });

                cpu.getBtnCpuSimulate().fire();
                require(main.isCpuSimulationModalActive(), route + ": overlay active");
                CpuSimulationModalController modal = main.getCpuSimulationModalController();
                require(modal != null, route + ": modal controller non-null");
                require(modal.getLoadingView().isVisible(), route + ": loading view immediate");
                require(modal.getCurrentTrace() == null, route + ": prior trace cleared");
                require(modal.getCurrentSnapshot() == null, route + ": prior snapshot cleared");
            });

            require(started.await(3, TimeUnit.SECONDS), route + ": worker entered injected blocked trace generator");

            // Validate Keyboard Trap in Loading View
            fx(() -> {
                CpuSimulationModalController modal = main.getCpuSimulationModalController();
                require(scene.getFocusOwner() == modal.getBtnCloseHeader(), route + ": initial loading focus is header close button");

                // TAB moves focus to footer close button
                Event.fireEvent(scene.getFocusOwner(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false));
                require(scene.getFocusOwner() == modal.getBtnModalClose(), route + ": loading TAB reaches footer close");

                // Shift+TAB returns focus to header close button
                Event.fireEvent(scene.getFocusOwner(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, true, false, false, false));
                require(scene.getFocusOwner() == modal.getBtnCloseHeader(), route + ": Shift+TAB returns to header close");

                // Default Enter key must NOT trigger background CPU execution
                long beforeVer = cpu.getExecutionVersion();
                Event.fireEvent(scene.getRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
                require(cpu.getExecutionVersion() == beforeVer, route + ": background Enter cannot trigger CPU scheduling");
            });

            // Trigger the Dismissal Route
            Future<?>[] future = {null};
            long[] genBefore = {0};

            fx(() -> {
                future[0] = cpu.getActiveSimulationTask();
                genBefore[0] = cpu.getSimulationGeneration();
                CpuSimulationModalController modal = main.getCpuSimulationModalController();

                switch (route) {
                    case "header" -> modal.getBtnCloseHeader().fire();
                    case "footer" -> modal.getBtnModalClose().fire();
                    case "escape" -> Event.fireEvent(modal.getModalRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
                    case "navigation" -> main.showView("graph");
                    case "hide" -> window.hide();
                    default -> main.closeModal();
                }
            });

            // Blocked worker must receive InterruptedException
            require(interrupted.await(3, TimeUnit.SECONDS), route + ": close route interrupts blocked worker without latch release");

            // Post-close Invariant Checks
            fx(() -> {
                require(future[0].isCancelled(), route + ": worker Future cancelled");
                require(cpu.getSimulationGeneration() > genBefore[0], route + ": simulation generation incremented to invalidate stale callbacks");
                require(!main.isCpuSimulationModalActive(), route + ": simulation modal overlay no longer active");
                require(cpu.getCurrentResponse() == baselineResult[0], route + ": main CPU result untouched");

                if (!window.isShowing()) {
                    window.show();
                }
                if ("navigation".equals(route)) {
                    main.showView("cpu");
                }

                // Restore real trace provider
                cpu.setSimulationTraceProviderForTesting(s -> new CpuSchedulingEngine().scheduleWithTrace(s));
            });
        }

        // 3. Test Playing State Timeline Interruption on Close
        fx(() -> {
            cpu.setSelectedAlgorithm("RR");
            cpu.getTxtQuantum().setText("3");
            cpu.getBtnCpuSimulate().fire();
        });

        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            require(modal.getSession().getState() == CpuReplayState.READY, "Replay session starts in READY");

            // Start playback
            modal.getBtnPlayPause().fire();
            require(modal.getSession().getState() == CpuReplayState.PLAYING, "State transitions to PLAYING");
            require(modal.getPlaybackTimeline().getStatus() == javafx.animation.Animation.Status.RUNNING, "Timeline is RUNNING");

            // Close modal while playing
            modal.getBtnCloseHeader().fire();
            require(!main.isCpuSimulationModalActive(), "Modal closed while PLAYING");
            require(modal.isCancelled(), "Modal marked cancelled");
            require(modal.getPlaybackTimeline().getStatus() == javafx.animation.Animation.Status.STOPPED, "Timeline STOPPED immediately on close");
            require(modal.getSession() == null, "Session closed and disposed");
            require(modal.getCurrentTrace() == null, "Trace nullified on dispose");
            require(modal.getCurrentSnapshot() == null, "Snapshot nullified on dispose");
        });

        // 4. Test Reopen Freshness & Default Speed 1.0x
        fx(() -> {
            // Update main config
            cpu.setSelectedAlgorithm("RR");
            cpu.getTxtQuantum().setText("5");
            cpu.getBtnCpuSimulate().fire();
        });

        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            require(modal.getCurrentSnapshot().getQuantum() == 5, "Reopened modal captures updated quantum 5");
            require("1.0×".equals(modal.getCmbSpeed().getValue()), "Speed combobox defaults to 1.0x on fresh open");
            require(modal.getSession().getState() == CpuReplayState.READY, "Reopened session is at Frame 0 READY state without autoplay");
            main.closeModal();
            cpu.getTxtQuantum().setText("3");
        });

        // 5. Test Focus Return to Trigger Button on Escape Dismissal
        fx(() -> {
            cpu.getBtnCpuSimulate().requestFocus();
            require(scene.getFocusOwner() == cpu.getBtnCpuSimulate(), "Trigger button has initial focus");
            cpu.getBtnCpuSimulate().fire();
        });

        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            Event.fireEvent(modal.getModalRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            require(!main.isCpuSimulationModalActive(), "Escape dismissed modal");
        });

        // Wait for Platform.runLater focus return
        await(() -> scene.getFocusOwner() == cpu.getBtnCpuSimulate());
        fx(() -> {
            require(scene.getFocusOwner() == cpu.getBtnCpuSimulate(), "Focus successfully returned to btnCpuSimulate after Escape");
        });

        // 6. Test Modal Invalidation on Main Reset / Apply
        fx(() -> {
            cpu.getBtnCpuSimulate().fire();
        });

        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            require(main.isCpuSimulationModalActive(), "Modal active before main reset");
            cpu.triggerReset();
            require(!main.isCpuSimulationModalActive(), "triggerReset() automatically dismissed simulation modal");
        });

        await(() -> !cpu.isBusy());

        fx(() -> {
            cpu.getBtnCpuSimulate().fire();
        });

        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            require(main.isCpuSimulationModalActive(), "Modal active before simulateApplyModal");
            cpu.simulateApplyModal(cpu.getCpuPayload(), false);
            require(!main.isCpuSimulationModalActive(), "simulateApplyModal() automatically dismissed simulation modal");
        });

        // Final verification
        require(checks >= 35, "Verified at least 35 critical lifecycle invariants (actual: " + checks + ")");
    }

    private void require(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError("Lifecycle Assertion Failed: " + description);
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
        while (System.currentTimeMillis() - start < 5000) {
            CompletableFuture<Boolean> future = new CompletableFuture<>();
            Platform.runLater(() -> future.complete(condition.getAsBoolean()));
            if (future.get(1, TimeUnit.SECONDS)) {
                return;
            }
            Thread.sleep(50);
        }
        throw new TimeoutException("Condition was not met within 5 seconds");
    }
}
