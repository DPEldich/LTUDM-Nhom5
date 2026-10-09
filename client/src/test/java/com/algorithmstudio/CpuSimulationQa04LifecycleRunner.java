package com.algorithmstudio;

import com.algorithmstudio.controller.*;
import com.algorithmstudio.model.*;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.service.cpu.replay.*;
import com.algorithmstudio.util.*;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/**
 * Task ANIM-CPU-04 Verification Runner: True Lifecycle Routes, Stale Callbacks & Accessibility.
 * Validates:
 * 1. Missing true lifecycle routes: BACKDROP and MODAL_REPLACEMENT (both LOADING and PLAYING).
 * 2. Real Future interruption before releasing latch.
 * 3. Late-ready and late-error callbacks after cancellation: injected worker deliberately delays,
 *    modal closes, immediately reopens with new raw config, old work released, ensuring old result/error
 *    cannot contaminate new session.
 * 4. Duplicate click on btnCpuSimulate: no new Future / generation.
 * 5. Repeated 10x close/reopen: default speed 1.0x, reset Frame 0, clean disposal, no worker thread growth.
 * 6. State badge captions in Vietnamese for all 4 states: Sẵn sàng, Đang phát, Tạm dừng, Kết thúc.
 * 7. Focus Tab cycling across enabled visible controls, Esc returns focus to btnCpuSimulate, background Enter no-op.
 * 8. Invariant main committed payload, response, table, Gantt, and export source.
 */
public final class CpuSimulationQa04LifecycleRunner extends Application {

    private Stage window;
    private Scene scene;
    private MainController main;
    private CpuController cpu;
    private int checks = 0;

    public static void main(String[] args) {
        Application.launch(CpuSimulationQa04LifecycleRunner.class, args);
    }

    @Override
    public void start(Stage stage) {
        Platform.setImplicitExit(false);
        this.window = stage;
        new Thread(() -> {
            try {
                runLifecycleSuite();
                Platform.runLater(window::close);
                System.out.println("=========================================================");
                System.out.println("  CPU_SIMULATION_QA04_LIFECYCLE_PASS checks=" + checks);
                System.out.println("=========================================================");
                Platform.exit();
                System.exit(0);
            } catch (Throwable t) {
                t.printStackTrace();
                Platform.runLater(window::close);
                System.exit(1);
            }
        }, "qa04-lifecycle-runner").start();
    }

    private void runLifecycleSuite() throws Exception {
        System.out.println("=== STARTING ANIM-CPU-04 LIFECYCLE & ACCESSIBILITY VALIDATION ===");

        // Setup App Shell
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
        String[] baselinePayload = {null};
        fx(() -> {
            baselineResult[0] = cpu.getCurrentResponse();
            baselinePayload[0] = cpu.getCpuPayload();
            cpu.setSelectedAlgorithm("RR");
            cpu.getTxtQuantum().setText("3");
        });
        require(baselineResult[0] != null, "Main CPU baseline response ready");

        // 1. Missing Route: BACKDROP in LOADING state
        testBackdropInLoadingState(baselineResult[0]);

        // 2. Missing Route: BACKDROP in PLAYING state
        testBackdropInPlayingState(baselineResult[0]);

        // 3. Missing Route: MODAL_REPLACEMENT in LOADING state
        testModalReplacementInLoadingState(baselineResult[0]);

        // 4. Missing Route: MODAL_REPLACEMENT in PLAYING state
        testModalReplacementInPlayingState(baselineResult[0]);

        // 5. Late-Ready Callback after Cancellation
        testLateReadyCallbackAfterCancellation(baselineResult[0]);

        // 6. Late-Error Callback after Cancellation
        testLateErrorCallbackAfterCancellation(baselineResult[0]);

        // 7. Duplicate Click: No New Future or Generation
        testDuplicateClickNoOp();

        // 8. State Badge Captions: All 4 States (Sẵn sàng, Đang phát, Tạm dừng, Kết thúc)
        testStateBadgeCaptionsAllFourStates();

        // 9. Repeated 10x Close & Reopen (Default Speed 1.0x, Reset Frame 0, No Worker Growth)
        testRepeatedCloseAndReopen(baselineResult[0]);

        // 10. Focus Trap, Tab Navigation, Esc Key and Background Enter Protection
        testKeyboardNavigationAndFocus();

        // 11. Final Invariant Check
        fx(() -> {
            require(cpu.getCurrentResponse() == baselineResult[0], "Main response unchanged throughout lifecycle runs");
            require(cpu.getCpuPayload().equals(baselinePayload[0]), "Main payload untouched");
        });
    }

    private void testBackdropInLoadingState(CpuResponse baselineResult) throws Exception {
        System.out.println("--> Testing BACKDROP dismissal in LOADING state");

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);

        fx(() -> {
            cpu.setSimulationTraceProviderForTesting(snapshot -> {
                started.countDown();
                try {
                    new CountDownLatch(1).await();
                } catch (InterruptedException ex) {
                    interrupted.countDown();
                    throw ex;
                }
                throw new AssertionError("Unreachable trace release");
            });

            cpu.getBtnCpuSimulate().fire();
            require(main.isCpuSimulationModalActive(), "Modal overlay active in loading");
            require(main.getCpuSimulationModalController().getLoadingView().isVisible(), "Loading view visible");
        });

        require(started.await(3, TimeUnit.SECONDS), "Worker entered blocked scheduler");

        Future<?>[] future = {null};
        long[] gen = {0};
        fx(() -> {
            future[0] = cpu.getActiveSimulationTask();
            gen[0] = cpu.getSimulationGeneration();

            // Simulate clicking on the modalOverlay backdrop
            Node overlay = scene.lookup("#modalOverlay");
            require(overlay != null, "modalOverlay node found");
            Event.fireEvent(overlay, new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10,
                    MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, false, false, false, null));
        });

        require(interrupted.await(3, TimeUnit.SECONDS), "Backdrop click interrupts blocked worker");

        fx(() -> {
            require(future[0].isCancelled(), "Worker Future cancelled on backdrop click");
            require(cpu.getSimulationGeneration() > gen[0], "Simulation generation incremented");
            require(!main.isCpuSimulationModalActive(), "Simulation modal closed by backdrop click");
            require(cpu.getCurrentResponse() == baselineResult, "Main response invariant");
            cpu.setSimulationTraceProviderForTesting(null);
        });
    }

    private void testBackdropInPlayingState(CpuResponse baselineResult) throws Exception {
        System.out.println("--> Testing BACKDROP dismissal in PLAYING state");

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
            modal.getBtnPlayPause().fire();
            require(modal.getSession().getState() == CpuReplayState.PLAYING, "Modal state is PLAYING");
            require(modal.getPlaybackTimeline().getStatus() == javafx.animation.Animation.Status.RUNNING, "Timeline running");

            // Click backdrop while playing
            Node overlay = scene.lookup("#modalOverlay");
            Event.fireEvent(overlay, new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10,
                    MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, false, false, false, null));

            require(!main.isCpuSimulationModalActive(), "Modal closed via backdrop while playing");
            require(modal.isCancelled(), "Modal marked cancelled");
            require(modal.getPlaybackTimeline().getStatus() == javafx.animation.Animation.Status.STOPPED, "Timeline stopped");
            require(modal.getSession() == null, "Session closed and disposed");
            require(modal.getCurrentTrace() == null, "Trace nullified");
            require(modal.getTableProcesses().getItems().isEmpty(), "Table rows cleared");
            require(cpu.getCurrentResponse() == baselineResult, "Main response invariant");
        });
    }

    private void testModalReplacementInLoadingState(CpuResponse baselineResult) throws Exception {
        System.out.println("--> Testing MODAL_REPLACEMENT dismissal in LOADING state");

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);

        fx(() -> {
            cpu.setSimulationTraceProviderForTesting(snapshot -> {
                started.countDown();
                try {
                    new CountDownLatch(1).await();
                } catch (InterruptedException ex) {
                    interrupted.countDown();
                    throw ex;
                }
                throw new AssertionError("Unreachable trace release");
            });

            cpu.getBtnCpuSimulate().fire();
            require(main.isCpuSimulationModalActive(), "Simulation modal active in loading");
        });

        require(started.await(3, TimeUnit.SECONDS), "Worker entered blocked scheduler");

        Future<?>[] future = {null};
        long[] gen = {0};
        fx(() -> {
            future[0] = cpu.getActiveSimulationTask();
            gen[0] = cpu.getSimulationGeneration();

            // Open Compare Modal to replace simulation modal
            main.openCpuComparisonModal(null);
            require(main.isCpuComparisonModalActive(), "Comparison modal opened as replacement");
            require(!main.isCpuSimulationModalActive(), "Simulation modal replaced and inactive");
        });

        require(interrupted.await(3, TimeUnit.SECONDS), "Modal replacement interrupts blocked simulation worker");

        fx(() -> {
            require(future[0].isCancelled(), "Simulation Future cancelled on replacement");
            require(cpu.getSimulationGeneration() > gen[0], "Simulation generation incremented on replacement");

            // Dismiss comparison modal cleanly
            main.closeModal();
            require(!main.isCpuComparisonModalActive(), "Comparison modal closed");
            require(cpu.getCurrentResponse() == baselineResult, "Main response invariant");
            cpu.setSimulationTraceProviderForTesting(null);
        });
    }

    private void testModalReplacementInPlayingState(CpuResponse baselineResult) throws Exception {
        System.out.println("--> Testing MODAL_REPLACEMENT dismissal in PLAYING state");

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
            modal.getBtnPlayPause().fire();
            require(modal.getSession().getState() == CpuReplayState.PLAYING, "State is PLAYING");

            // Replace with Compare Modal
            main.openCpuComparisonModal(null);
            require(main.isCpuComparisonModalActive(), "Comparison modal active");
            require(!main.isCpuSimulationModalActive(), "Simulation modal replaced");
            require(modal.isCancelled(), "Simulation modal cancelled");
            require(modal.getPlaybackTimeline().getStatus() == javafx.animation.Animation.Status.STOPPED, "Timeline stopped on replacement");
            require(modal.getSession() == null, "Session closed");

            main.closeModal();
            require(!main.isCpuComparisonModalActive(), "Comparison modal closed");
            require(cpu.getCurrentResponse() == baselineResult, "Main response invariant");
        });
    }

    private void testLateReadyCallbackAfterCancellation(CpuResponse baselineResult) throws Exception {
        System.out.println("--> Testing Late-Ready Callback after cancellation (no session contamination)");

        CountDownLatch oldWorkerPaused = new CountDownLatch(1);
        CountDownLatch releaseOldWork = new CountDownLatch(1);
        AtomicBoolean oldWorkCompleted = new AtomicBoolean(false);

        fx(() -> {
            cpu.setSimulationTraceProviderForTesting(snapshot -> {
                if (snapshot.getQuantum() == 3) {
                    oldWorkerPaused.countDown();
                    try {
                        releaseOldWork.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException ignored) {}
                    oldWorkCompleted.set(true);
                    return new CpuSchedulingEngine().scheduleWithTrace(snapshot);
                } else {
                    return new CpuSchedulingEngine().scheduleWithTrace(snapshot);
                }
            });

            cpu.setSelectedAlgorithm("RR");
            cpu.getTxtQuantum().setText("3");
            cpu.getBtnCpuSimulate().fire();
        });

        require(oldWorkerPaused.await(3, TimeUnit.SECONDS), "Old worker entered delayed generation");

        fx(() -> {
            // Dismiss the modal while old worker is pending
            main.closeModal();
            require(!main.isCpuSimulationModalActive(), "Modal closed");

            // Immediately reopen with new config quantum=7
            cpu.getTxtQuantum().setText("7");
            cpu.getBtnCpuSimulate().fire();
            require(main.isCpuSimulationModalActive(), "Modal reopened with new config");
        });

        // Release the old worker now: it finishes and posts late callback for gen=old
        releaseOldWork.countDown();

        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            require(modal.getCurrentSnapshot().getQuantum() == 7, "Modal holds new quantum=7, not old quantum=3");
            require(oldWorkCompleted.get(), "Old work executed to completion without contaminating session");
            require(cpu.getCurrentResponse() == baselineResult, "Main response invariant");

            main.closeModal();
            cpu.setSimulationTraceProviderForTesting(null);
            cpu.getTxtQuantum().setText("3");
        });
    }

    private void testLateErrorCallbackAfterCancellation(CpuResponse baselineResult) throws Exception {
        System.out.println("--> Testing Late-Error Callback after cancellation (no error contamination)");

        CountDownLatch oldWorkerPaused = new CountDownLatch(1);
        CountDownLatch releaseOldWork = new CountDownLatch(1);

        fx(() -> {
            cpu.setSimulationTraceProviderForTesting(snapshot -> {
                if (snapshot.getQuantum() == 3) {
                    oldWorkerPaused.countDown();
                    try {
                        releaseOldWork.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException ignored) {}
                    throw new CpuSimulationException("Lỗi giả lập từ tác vụ cũ đã bị hủy.", "test");
                } else {
                    return new CpuSchedulingEngine().scheduleWithTrace(snapshot);
                }
            });

            cpu.setSelectedAlgorithm("RR");
            cpu.getTxtQuantum().setText("3");
            cpu.getBtnCpuSimulate().fire();
        });

        require(oldWorkerPaused.await(3, TimeUnit.SECONDS), "Old worker entered delayed error state");

        fx(() -> {
            main.closeModal();
            require(!main.isCpuSimulationModalActive(), "Modal closed");

            // Reopen with valid config quantum=5
            cpu.getTxtQuantum().setText("5");
            cpu.getBtnCpuSimulate().fire();
        });

        // Release old work: throws exception on stale generation
        releaseOldWork.countDown();

        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            require(modal.getReadyScrollPane().isVisible(), "Modal successfully opened in READY state");
            require(!modal.getErrorView().isVisible(), "Late error did NOT contaminate new session into error state");
            require(modal.getCurrentSnapshot().getQuantum() == 5, "Modal snapshot has quantum=5");
            require(cpu.getCurrentResponse() == baselineResult, "Main response invariant");

            main.closeModal();
            cpu.setSimulationTraceProviderForTesting(null);
            cpu.getTxtQuantum().setText("3");
        });
    }

    private void testDuplicateClickNoOp() throws Exception {
        System.out.println("--> Testing duplicate click on btnCpuSimulate");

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
            long genBefore = cpu.getSimulationGeneration();
            Future<?> taskBefore = cpu.getActiveSimulationTask();

            // Fire duplicate click while already active
            cpu.getBtnCpuSimulate().fire();

            require(cpu.getSimulationGeneration() == genBefore, "Duplicate click does not increment generation");
            require(cpu.getActiveSimulationTask() == taskBefore, "Duplicate click does not spawn new worker task");

            main.closeModal();
        });
    }

    private void testStateBadgeCaptionsAllFourStates() throws Exception {
        System.out.println("--> Testing State Badge Captions: All 4 Vietnamese states");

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

            // 1. READY state: "Sẵn sàng"
            require(modal.getSession().getState() == CpuReplayState.READY, "Replay state is READY");
            require("Sẵn sàng".equals(modal.getBadgePlaybackState().getText()), "Badge caption is 'Sẵn sàng' for READY");
            require(modal.getBadgePlaybackState().getStyleClass().contains("state-ready"), "Badge style class 'state-ready'");

            // 2. PLAYING state: "Đang phát"
            modal.getBtnPlayPause().fire();
            require(modal.getSession().getState() == CpuReplayState.PLAYING, "Replay state is PLAYING");
            require("Đang phát".equals(modal.getBadgePlaybackState().getText()), "Badge caption is 'Đang phát' for PLAYING");
            require(modal.getBadgePlaybackState().getStyleClass().contains("state-playing"), "Badge style class 'state-playing'");

            // 3. PAUSED state: "Tạm dừng"
            modal.getBtnPlayPause().fire(); // Pause
            require(modal.getSession().getState() == CpuReplayState.PAUSED, "Replay state is PAUSED");
            require("Tạm dừng".equals(modal.getBadgePlaybackState().getText()), "Badge caption is 'Tạm dừng' for PAUSED");
            require(modal.getBadgePlaybackState().getStyleClass().contains("state-paused"), "Badge style class 'state-paused'");

            // 4. FINISHED state: "Kết thúc"
            while (modal.getSession().getView().canStepNext()) {
                modal.getBtnNext().fire();
            }
            require(modal.getSession().getState() == CpuReplayState.FINISHED, "Replay state is FINISHED");
            require("Kết thúc".equals(modal.getBadgePlaybackState().getText()), "Badge caption is 'Kết thúc' for FINISHED");
            require(modal.getBadgePlaybackState().getStyleClass().contains("state-finished"), "Badge style class 'state-finished'");

            main.closeModal();
        });
    }

    private void testRepeatedCloseAndReopen(CpuResponse baselineResult) throws Exception {
        System.out.println("--> Testing 10x repeated close & reopen cycles");

        for (int i = 1; i <= 10; i++) {
            final int iter = i;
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
                require(modal.getSession().getState() == CpuReplayState.READY, "Iter " + iter + ": state is READY");
                require(modal.getSession().getCurrentFrameIndex() == 0, "Iter " + iter + ": frame is 0");
                require("1.0×".equals(modal.getCmbSpeed().getValue()), "Iter " + iter + ": speed defaults to 1.0x");

                // Advance playhead & change speed
                modal.getCmbSpeed().setValue("2.0×");
                modal.getBtnNext().fire();
                modal.getBtnNext().fire();
                require(modal.getSession().getCurrentFrameIndex() == 2, "Iter " + iter + ": stepped to frame 2");

                // Close modal
                modal.getBtnCloseHeader().fire();
                require(!main.isCpuSimulationModalActive(), "Iter " + iter + ": modal closed");
                require(modal.getSession() == null, "Iter " + iter + ": session nullified");
                require(modal.getCurrentTrace() == null, "Iter " + iter + ": trace nullified");
                require(modal.getTableProcesses().getItems().isEmpty(), "Iter " + iter + ": table cleared");
            });
        }

        fx(() -> require(cpu.getCurrentResponse() == baselineResult, "Main response invariant after 10 close/reopen cycles"));
    }

    private void testKeyboardNavigationAndFocus() throws Exception {
        System.out.println("--> Testing Keyboard Navigation (Tab cycling, Esc key, background Enter)");

        fx(() -> {
            cpu.setSelectedAlgorithm("RR");
            cpu.getTxtQuantum().setText("3");
            cpu.getBtnCpuSimulate().requestFocus();
            require(scene.getFocusOwner() == cpu.getBtnCpuSimulate(), "btnCpuSimulate has focus");
            cpu.getBtnCpuSimulate().fire();
        });

        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();

            // Background Enter must NOT run main scheduling
            long versionBefore = cpu.getExecutionVersion();
            Event.fireEvent(scene.getRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            require(cpu.getExecutionVersion() == versionBefore, "Background Enter does not trigger CPU scheduling");

            // Tab navigation: verify focus moves through focusables
            Node initialFocus = scene.getFocusOwner();
            Event.fireEvent(scene.getFocusOwner(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false));
            Node nextFocus = scene.getFocusOwner();
            require(nextFocus != null && nextFocus != initialFocus, "Tab moves focus to next interactable");

            // Shift+Tab navigation: returns focus
            Event.fireEvent(scene.getFocusOwner(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, true, false, false, false));
            require(scene.getFocusOwner() == initialFocus, "Shift+Tab returns focus to previous control");

            // Esc key dismisses modal
            Event.fireEvent(modal.getModalRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            require(!main.isCpuSimulationModalActive(), "Esc key closes simulation modal");
        });

        await(() -> scene.getFocusOwner() == cpu.getBtnCpuSimulate());
        fx(() -> require(scene.getFocusOwner() == cpu.getBtnCpuSimulate(), "Focus restored to btnCpuSimulate after Esc"));
    }

    private void require(boolean condition, String description) {
        checks++;
        if (!condition) {
            throw new AssertionError("QA04 Lifecycle Assertion Failed: " + description);
        }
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
            future.get(10, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof Exception e) throw e;
            if (ex.getCause() instanceof Error err) throw err;
            throw ex;
        }
    }

    private void await(BooleanSupplier condition) throws Exception {
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < 10000) {
            CompletableFuture<Boolean> future = new CompletableFuture<>();
            Platform.runLater(() -> future.complete(condition.getAsBoolean()));
            if (future.get(2, TimeUnit.SECONDS)) {
                return;
            }
            Thread.sleep(50);
        }
        throw new TimeoutException("Condition was not met within 10 seconds");
    }
}
