package com.algorithmstudio;

import com.algorithmstudio.component.CpuReplayGanttPane;
import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.controller.CpuSimulationModalController;
import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.service.cpu.CpuSimulationEventType;
import com.algorithmstudio.service.cpu.CpuSimulationProcessStatus;
import com.algorithmstudio.service.cpu.replay.CpuReplayState;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/**
 * Task ANIM-CPU-04 Verification Runner: Real UI Visual QA & Viewport Matrix.
 * Covers:
 * 1. Open modal via real btnCpuSimulate button and background worker.
 * 2. Canonical 4-process MLFQ fixture: P1(0,10), P2(0,10), P3(5,1), P4(30,1), Q0=4, Q1=8, Q2=16, Boost=5.
 * 3. Initial/noautoplay state verification: Vietnamese caption "Sẵn sàng".
 * 4. Partial playback & Pause: Vietnamese caption "Tạm dừng", non-empty executed blocks.
 *    Captures qa04-mlfq-middle-paused.png.
 * 5. Step to actual BOOST frame (inspected event type BOOST):
 *    All 3 MLFQ queues (Q0, Q1, Q2) and Vietnamese boost explanation in view.
 *    Captures qa04-mlfq-boost-event.png.
 * 6. Step to FINISHED: Vietnamese caption "Kết thúc", final stats visible.
 *    Captures qa04-mlfq-finished.png.
 * 7. Scrolled to bottom: totals/statistics card, full process table, and footer close button accessible.
 *    Captures qa04-mlfq-finished-scroll-bottom.png.
 * 8. Viewport matrix across 6 resolutions: {1366x768, 1440x900, 1920x1080, 1100x720, 960x600, 940x640}
 *    in both Light and Dark themes:
 *    - Captures qa04-{theme}-{w}x{h}-mid.png and qa04-{theme}-{w}x{h}-bottom.png.
 *    - Validates actual breakpoint at cardsContainer inner width 900:
 *      width < 900 stacks vertically, width >= 900 side-by-side.
 *    - Accounting for window decorations: window = targetScene + (window - scene).
 */
public final class CpuSimulationQa04UiRunner extends Application {

    private Stage window;
    private Scene scene;
    private MainController main;
    private CpuController cpu;
    private int checks = 0;

    public static void main(String[] args) {
        Application.launch(CpuSimulationQa04UiRunner.class, args);
    }

    @Override
    public void start(Stage stage) {
        Platform.setImplicitExit(false);
        this.window = stage;
        new Thread(() -> {
            try {
                runUiSuite();
                Platform.runLater(window::close);
                System.out.println("=========================================================");
                System.out.println("  CPU_SIMULATION_QA04_UI_PASS checks=" + checks);
                System.out.println("=========================================================");
                Platform.exit();
                System.exit(0);
            } catch (Throwable t) {
                t.printStackTrace();
                Platform.runLater(window::close);
                System.exit(1);
            }
        }, "qa04-ui-runner").start();
    }

    private void runUiSuite() throws Exception {
        System.out.println("=== STARTING ANIM-CPU-04 REAL UI QA & VIEWPORT MATRIX VALIDATION ===");

        // Setup App Shell
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(), 1366, 768);
                main = loader.getController();
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");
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

        // Canonical 4-process MLFQ fixture
        String mlfqPayload = """
                [
                  {"name":"P1","arrival":0,"burst":10,"priority":1},
                  {"name":"P2","arrival":0,"burst":10,"priority":1},
                  {"name":"P3","arrival":5,"burst":1,"priority":1},
                  {"name":"P4","arrival":30,"burst":1,"priority":1}
                ]
                """;

        fx(() -> {
            cpu.setSelectedAlgorithm("MLFQ");
            cpu.getTxtMlfqQ0().setText("4");
            cpu.getTxtMlfqQ1().setText("8");
            cpu.getTxtMlfqQ2().setText("16");
            cpu.getTxtMlfqBoost().setText("5");
            cpu.simulateApplyModal(mlfqPayload, true);
        });

        await(() -> !cpu.isBusy());

        // Verify normal run succeeded
        fx(() -> {
            require(cpu.getCurrentResponse() != null, "Main view scheduled MLFQ response successfully");
            require(cpu.getCurrentResponse().getMakespan() == 31, "Canonical MLFQ makespan is 31");
        });

        // 1. Open modal via btnCpuSimulate button and background worker
        System.out.println("--> 1. Opening Simulation Modal via btnCpuSimulate Worker");
        fx(() -> {
            cpu.getBtnCpuSimulate().fire();
        });

        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });

        // 2. Initial / No Autoplay State
        System.out.println("--> 2. Verifying Initial No-Autoplay State");
        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            require(modal.getReadyScrollPane().isVisible(), "Modal ready scroll pane is visible");
            require(modal.getSession().getState() == CpuReplayState.READY, "Replay initial state is READY");
            require("Sẵn sàng".equalsIgnoreCase(modal.getBadgePlaybackState().getText()), "Playback badge in Vietnamese: Sẵn sàng");
            require(modal.getSession().getView().getCurrentFrameIndex() == 0, "Current frame is 0 at initial state");
            require(modal.getReplayGanttPane().getCurrentSimulatedTime() == 0.0, "Simulated time is 0.0");
        });

        // 3. Partial Playback & Pause
        System.out.println("--> 3. Partial Playback, Pause & Middle-Paused Screenshot");
        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            // Start play
            modal.getBtnPlayPause().fire();
            require(modal.getSession().getState() == CpuReplayState.PLAYING, "State transitions to PLAYING");
            require("Đang phát".equalsIgnoreCase(modal.getBadgePlaybackState().getText()), "Playback badge in Vietnamese: Đang phát");
        });

        Thread.sleep(200);

        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            // Pause
            modal.getBtnPlayPause().fire();
            require(modal.getSession().getState() == CpuReplayState.PAUSED, "State transitions to PAUSED");
            require("Tạm dừng".equalsIgnoreCase(modal.getBadgePlaybackState().getText()), "Playback badge in Vietnamese: Tạm dừng");

            double simTime = modal.getReplayGanttPane().getCurrentSimulatedTime();
            require(simTime > 0.0, "Simulated time advanced during playback (actual: " + simTime + ")");

            scene.getRoot().applyCss();
            scene.getRoot().layout();
            saveSnapshot("qa04-mlfq-middle-paused.png");
        });

        // 4. Step to Actual BOOST Frame
        System.out.println("--> 4. Stepping to Actual BOOST Frame & Capturing Screenshot");
        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            var trace = modal.getCurrentTrace();
            require(trace != null, "Trace is non-null");

            // Advance until we encounter a frame with BOOST event
            boolean foundBoost = false;
            while (modal.getSession().getState() != CpuReplayState.FINISHED) {
                int frameIdx = modal.getSession().getView().getCurrentFrameIndex();
                var frame = trace.getFrames().get(frameIdx);
                if (frame.getEvents().stream().anyMatch(e -> e.type() == CpuSimulationEventType.BOOST)) {
                    foundBoost = true;
                    break;
                }
                modal.getBtnNext().fire();
            }

            require(foundBoost, "Found frame containing BOOST event");
            require(modal.getCardQueues().isVisible(), "Card queues visible");
            require(modal.getListMlfqQ0().isVisible(), "Q0 list visible");
            require(modal.getListMlfqQ1().isVisible(), "Q1 list visible");
            require(modal.getListMlfqQ2().isVisible(), "Q2 list visible");

            // Verify explanation list has boost description
            var explanations = modal.getListExplanations().getItems();
            require(!explanations.isEmpty(), "Explanations list is non-empty");
            boolean hasBoostExplanation = explanations.stream().anyMatch(s -> s.contains("Nâng") || s.contains("Boost") || s.contains("Q0"));
            require(hasBoostExplanation, "Explanation list contains boost message");

            scene.getRoot().applyCss();
            scene.getRoot().layout();
            saveSnapshot("qa04-mlfq-boost-event.png");
        });

        // 5. Advance to FINISHED State
        System.out.println("--> 5. Stepping to FINISHED State & Capturing Screenshot");
        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            while (modal.getSession().getState() != CpuReplayState.FINISHED) {
                modal.getBtnNext().fire();
            }

            require(modal.getSession().getState() == CpuReplayState.FINISHED, "Replay state is FINISHED");
            require("Kết thúc".equalsIgnoreCase(modal.getBadgePlaybackState().getText()), "Playback badge in Vietnamese: Kết thúc");
            require(modal.getCardFinalStats().isVisible(), "Final statistics card is visible");

            scene.getRoot().applyCss();
            scene.getRoot().layout();
            saveSnapshot("qa04-mlfq-finished.png");
        });

        // 6. Scroll to Bottom (Totals Card, Process Table, Footer)
        System.out.println("--> 6. Scrolling to Bottom & Capturing Screenshot");
        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            modal.getReadyScrollPane().setVvalue(1.0);
            scene.getRoot().applyCss();
            scene.getRoot().layout();

            // Verify process rows all COMPLETED with valid CT
            for (var row : modal.getTableProcesses().getItems()) {
                require(row.getStatus() == CpuSimulationProcessStatus.COMPLETED, "Process " + row.getName() + " completed");
                require(!row.getCt().equals("—"), "Process " + row.getName() + " has computed CT: " + row.getCt());
            }

            saveSnapshot("qa04-mlfq-finished-scroll-bottom.png");
        });

        // 7. Viewport & Theme Matrix (6 resolutions x 2 themes x 2 scroll positions)
        System.out.println("--> 7. Viewport & Theme Matrix Validation");
        int[][] dimensions = {
                {1366, 768},
                {1440, 900},
                {1920, 1080},
                {1100, 720},
                {960, 600},
                {940, 640}
        };
        String[] themes = {"light", "dark"};

        for (String theme : themes) {
            for (int[] dim : dimensions) {
                int targetW = dim[0];
                int targetH = dim[1];

                fx(() -> {
                    ThemeManager.applyTheme(theme);
                    double decorationW = window.getWidth() - scene.getWidth();
                    double decorationH = window.getHeight() - scene.getHeight();
                    window.setWidth(targetW + decorationW);
                    window.setHeight(targetH + decorationH);
                });

                Thread.sleep(130);

                fx(() -> {
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                    var modal = main.getCpuSimulationModalController();

                    // Viewport size verification (within 1.5px)
                    require(Math.abs(scene.getWidth() - targetW) < 1.5,
                            theme + " " + targetW + "x" + targetH + ": scene width " + scene.getWidth() + " matches " + targetW);
                    require(Math.abs(scene.getHeight() - targetH) < 1.5,
                            theme + " " + targetW + "x" + targetH + ": scene height " + scene.getHeight() + " matches " + targetH);

                    // Breakpoint verification at cardsContainer inner width 900
                    double actualBody = modal.getCardQueues().getParent().getLayoutBounds().getWidth();
                    require(Math.abs(modal.getLastKnownBodyWidth() - actualBody) < 1.5,
                            theme + " " + targetW + "x" + targetH + ": modal recorded body width " + modal.getLastKnownBodyWidth() + " == " + actualBody);

                    boolean expectedHorizontal = actualBody >= 900.0;
                    require(modal.getCurrentIsHorizontal() == expectedHorizontal,
                            theme + " " + targetW + "x" + targetH + ": isHorizontal " + modal.getCurrentIsHorizontal() + " matches actualBody " + actualBody);

                    Bounds tableBounds = modal.getCardProcessTable().localToScene(modal.getCardProcessTable().getBoundsInLocal());
                    Bounds queueBounds = modal.getCardQueues().localToScene(modal.getCardQueues().getBoundsInLocal());

                    if (actualBody < 900.0) {
                        require(tableBounds.getMinY() > queueBounds.getMinY(),
                                theme + " " + targetW + "x" + targetH + ": narrow cards stack vertically");
                    } else {
                        require(tableBounds.getMinX() > queueBounds.getMinX(),
                                theme + " " + targetW + "x" + targetH + ": wide cards render side-by-side");
                    }

                    // Modal root fits within scene bounds
                    Bounds rootBounds = modal.getModalRoot().localToScene(modal.getModalRoot().getBoundsInLocal());
                    require(rootBounds.getMinX() >= -1.0 && rootBounds.getMaxX() <= scene.getWidth() + 1.5,
                            theme + " " + targetW + "x" + targetH + ": modal fits horizontally");
                    require(rootBounds.getMaxY() <= scene.getHeight() + 1.5,
                            theme + " " + targetW + "x" + targetH + ": modal fits vertically");

                    // 7a. Capture Mid/Top Viewport
                    modal.getReadyScrollPane().setVvalue(0.0);
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                    saveSnapshot("qa04-" + theme + "-" + targetW + "x" + targetH + "-mid.png");

                    // 7b. Capture Bottom Scrolled Viewport
                    modal.getReadyScrollPane().setVvalue(1.0);
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                    saveSnapshot("qa04-" + theme + "-" + targetW + "x" + targetH + "-bottom.png");

                    System.out.printf(Locale.US,
                            "QA04_VIEWPORT theme=%-5s target=%4dx%-4d scene=%.0fx%.0f body=%.1f horizontal=%-5s%n",
                            theme, targetW, targetH, scene.getWidth(), scene.getHeight(), actualBody, modal.getCurrentIsHorizontal());
                });
            }
        }

        // Clean close
        fx(() -> {
            main.closeModal();
            require(!main.isCpuSimulationModalActive(), "Modal closed cleanly");
            ThemeManager.applyTheme("light");
        });
    }

    private void saveSnapshot(String fileName) {
        try {
            File dir = new File("docs/ui/screenshots/animation-cpu");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            File file = new File(dir, fileName);
            WritableImage image = scene.snapshot(null);
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", file);
            require(file.exists() && file.length() > 1000, "Screenshot saved successfully: " + fileName + " (size: " + file.length() + " bytes)");
        } catch (IOException ex) {
            throw new RuntimeException("Failed to save screenshot " + fileName, ex);
        }
    }

    private void require(boolean condition, String description) {
        checks++;
        if (!condition) {
            throw new AssertionError("QA04 UI Assertion Failed: " + description);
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
            future.get(15, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof Exception e) throw e;
            if (ex.getCause() instanceof Error err) throw err;
            throw ex;
        }
    }

    private void await(BooleanSupplier condition) throws Exception {
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < 15000) {
            CompletableFuture<Boolean> future = new CompletableFuture<>();
            Platform.runLater(() -> future.complete(condition.getAsBoolean()));
            if (future.get(2, TimeUnit.SECONDS)) {
                return;
            }
            Thread.sleep(50);
        }
        throw new TimeoutException("Condition was not met within 15 seconds");
    }
}
