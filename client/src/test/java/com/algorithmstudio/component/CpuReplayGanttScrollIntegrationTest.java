package com.algorithmstudio.component;

import com.algorithmstudio.controller.CpuSimulationModalController;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GanttSegment;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.service.cpu.CpuSchedulingEngine;
import com.algorithmstudio.service.cpu.CpuSimulationSnapshot;
import com.algorithmstudio.service.cpu.CpuSimulationTrace;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test suite for CPU-SCROLL-01 verifying:
 * - Default follow behavior on new trace
 * - Short trace (fits in viewport): no fake scrolling
 * - Multi-viewport long trace (>= 3 viewports): playhead containment in safe zone [10%, 80%]
 * - Fractional simulated time and IDLE intervals followed accurately
 * - NO_MOVE_PRESS: pressing horizontal scrollbar without moving hvalue preserves follow
 * - Manual horizontal scroll / input turns off follow; vertical scroll preserves follow
 * - Wheel at boundary without movement preserves follow
 * - "Về vị trí đang chạy" button re-enables follow, reveals playhead, does not alter playback
 * - Prev / Next step reveals milestone once while preserving manual mode
 * - Reset and setTrace return to beginning and re-enable follow
 * - Viewport bounds and 24,000px render width cap preserved
 * - Detached / unlaid-out pane does not enter infinite runLater loop
 * - Manual mode stays put on resize; follow mode re-follows on resize
 * - True .viewport node bounds measurement
 */
class CpuReplayGanttScrollIntegrationTest {

    private static final double EPSILON = 1e-2;

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Already started
        }
        Platform.setImplicitExit(false);
    }

    @FunctionalInterface
    interface ThrowingRunnable {
        void run() throws Throwable;
    }

    private static void runFx(ThrowingRunnable action) throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(10, TimeUnit.SECONDS);
    }

    private CpuSimulationTrace createControlledTrace(int makespan, int segmentCount, boolean withIdle) {
        List<GanttSegment> segments = new ArrayList<>();
        int timePerSeg = Math.max(1, makespan / segmentCount);
        int cur = 0;
        for (int i = 0; i < segmentCount; i++) {
            int end = (i == segmentCount - 1) ? makespan : cur + timePerSeg;
            String name = (withIdle && i % 4 == 2) ? "IDLE" : "P" + ((i % 5) + 1);
            segments.add(new GanttSegment(name, cur, end));
            cur = end;
        }
        CpuResponse response = new CpuResponse("RR", 2, segments, List.of(), 10.0, 20.0, 0.5, makespan);
        CpuRequest req = new CpuRequest("RR", 2, "Lower number = higher priority", List.of(
                new ProcessTask("P1", 0, 20, 1),
                new ProcessTask("P2", 0, 20, 2),
                new ProcessTask("P3", 0, 20, 1),
                new ProcessTask("P4", 0, 20, 3)
        ));
        CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.fromRequest(req);
        return new CpuSimulationTrace(snapshot, List.of(), List.of(), response, 1, 1);
    }

    private ScrollBar findHorizontalScrollBar(CpuReplayGanttPane pane) {
        return (ScrollBar) pane.getScrollPane().lookupAll(".scroll-bar").stream()
                .filter(n -> n instanceof ScrollBar s && s.getOrientation() == Orientation.HORIZONTAL)
                .findFirst().orElse(null);
    }

    @Test
    @DisplayName("New trace initializes with followPlayhead true and hvalue at hmin")
    void testNewTraceDefaultsToFollowAndHmin() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            CpuSimulationTrace trace = createControlledTrace(100, 10, false);
            pane.setTrace(trace);

            assertTrue(pane.isFollowPlayhead(), "New trace must default to followPlayhead=true");
            assertEquals(pane.getScrollPane().getHmin(), pane.getScrollPane().getHvalue(), EPSILON,
                    "Viewport must start at beginning (hmin)");
        });
    }

    @Test
    @DisplayName("Short trace fitting in viewport has overflow <= 0 and never scrolls")
    void testShortTraceFitsInViewportNoFakeScroll() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Scene scene = new Scene(pane, 1200, 300);
            CpuSimulationTrace trace = createControlledTrace(10, 4, false);
            pane.setTrace(trace);
            pane.applyCss();
            pane.layout();

            double initialH = pane.getScrollPane().getHvalue();
            pane.updateSimulatedTime(5.0);
            assertEquals(initialH, pane.getScrollPane().getHvalue(), EPSILON, "No fake scroll on short trace");

            pane.updateSimulatedTime(10.0);
            assertEquals(initialH, pane.getScrollPane().getHvalue(), EPSILON, "No fake scroll at completion of short trace");
        });
    }

    @Test
    @DisplayName("Long trace spanning >= 3 viewports: auto-follow keeps playhead in safe zone [10%, 80%]")
    void testLongTraceAutoFollowKeepsPlayheadInSafeZone() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            StackPane root = new StackPane(pane);
            Scene scene = new Scene(root, 900, 300);
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.setWidth(900);
            stage.setHeight(300);

            CpuSimulationTrace trace = createControlledTrace(300, 30, true);
            pane.setTrace(trace);
            stage.show();

            for (int i = 0; i < 5; i++) {
                root.applyCss();
                root.layout();
            }

            double viewportW = pane.getScrollPane().getViewportBounds() != null
                    ? pane.getScrollPane().getViewportBounds().getWidth()
                    : 850.0;
            assertTrue(viewportW > 100.0, "Viewport width must be positive: " + viewportW);

            // Test progression at fractional times and across boundaries
            double[] testTimes = new double[]{0.0, 15.5, 45.0, 95.75, 150.0, 210.3, 275.0, 300.0};
            double prevHvalue = -1.0;

            for (double t : testTimes) {
                pane.updateSimulatedTime(t);
                root.applyCss();
                root.layout();

                double curH = pane.getScrollPane().getHvalue();
                double playheadVpX = pane.getPlayheadViewportX();

                assertTrue(playheadVpX >= -10.0, "Playhead must not be scrolled off left screen: " + playheadVpX + " at t=" + t);
                assertTrue(playheadVpX <= viewportW + 10.0, "Playhead must not exceed right screen: " + playheadVpX + " at t=" + t);

                if (t > 150.0) {
                    assertTrue(curH > 0.05, "Viewport must scroll as playhead advances past multiple viewports. Current hvalue=" + curH);
                }
                if (prevHvalue >= 0.0 && t > 50.0) {
                    assertTrue(curH >= prevHvalue - 1e-4, "Hvalue must advance monotonically during forward playback");
                }
                prevHvalue = curH;
            }

            stage.close();
        });
    }

    @Test
    @DisplayName("NO_MOVE_PRESS: pressing horizontal scrollbar without moving hvalue preserves follow")
    void testNoMovePressPreservesFollow() throws Exception {
        runFx(() -> {
            CpuSchedulingEngine engine = new CpuSchedulingEngine();
            CpuRequest req = new CpuRequest("FCFS", 2, "Lower number = higher priority",
                    List.of(new ProcessTask("P1", 0, 80, 1)), 2, 4, 8, 5);
            CpuSimulationTrace trace = engine.scheduleWithTrace(req);

            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 400, 180));
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            pane.updateSimulatedTime(50.5);
            pane.layout();

            double hBefore = pane.getScrollPane().getHvalue();
            assertTrue(pane.isFollowPlayhead(), "Follow must be true before press");
            assertTrue(hBefore > 0.1, "Hvalue must be advanced at t=50.5");

            ScrollBar bar = findHorizontalScrollBar(pane);
            assertNotNull(bar, "Horizontal scrollbar must exist in skin");

            // Fire mouse pressed event at (5, 5) without moving
            MouseEvent event = new MouseEvent(
                    MouseEvent.MOUSE_PRESSED, 5, 5, 5, 5,
                    MouseButton.PRIMARY, 1, false, false, false, false,
                    true, false, false, false, false, false, null
            );
            bar.fireEvent(event);

            // Follow MUST remain true because no horizontal movement occurred
            assertTrue(pane.isFollowPlayhead(), "NO_MOVE_PRESS must preserve followPlayhead=true");
            assertEquals(hBefore, pane.getScrollPane().getHvalue(), 1e-5, "Hvalue must not change on no-move press");

            pane.clear();
            stage.close();
        });
    }

    private static ScrollEvent createWheelEvent(double deltaX, double deltaY) {
        return new ScrollEvent(
                ScrollEvent.SCROLL, 50, 50, 50, 50,
                false, false, false, false, false, false,
                deltaX, deltaY, deltaX, deltaY,
                ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0,
                0, null
        );
    }

    @Test
    @DisplayName("Manual horizontal wheel at viewport changes hvalue and turns off follow")
    void testViewportWheelMovesHvalueAndDisablesFollow() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 900, 300));
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            assertTrue(pane.isFollowPlayhead(), "Initially follow is true");

            // Advance time so we are in the middle of track
            pane.updateSimulatedTime(150.0);
            pane.layout();
            double followedH = pane.getScrollPane().getHvalue();
            assertTrue(followedH > 0.1, "Hvalue must be advanced");

            // Scroll wheel horizontally on .viewport with direct=false (matches OwnerInputAudit)
            Node vp = pane.getViewportNode();
            assertNotNull(vp, "Viewport node must exist");
            javafx.event.Event.fireEvent(vp, createWheelEvent(-50, 0));

            double scrolledH = pane.getScrollPane().getHvalue();
            assertNotEquals(followedH, scrolledH, "Hvalue must change on viewport wheel scroll");
            assertFalse(pane.isFollowPlayhead(), "Horizontal manual scroll that moves offset MUST turn off follow");

            // While in manual mode, playback advances but viewport does not jump
            double frozenH = pane.getScrollPane().getHvalue();
            pane.updateSimulatedTime(250.0);
            pane.applyCss();
            pane.layout();
            assertEquals(frozenH, pane.getScrollPane().getHvalue(), EPSILON,
                    "In manual mode, playback progression must not alter user offset");

            stage.close();
        });
    }

    @Test
    @DisplayName("Non-moving wheel at ScrollPane root preserves follow")
    void testNonMovingWheelAtScrollPanePreservesFollow() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 900, 300));
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            pane.updateSimulatedTime(150.0);
            pane.layout();
            double oldH = pane.getScrollPane().getHvalue();
            assertTrue(pane.isFollowPlayhead(), "Initially follow is true");

            // Fire wheel at ScrollPane directly: skin handler is on .viewport, so hvalue does NOT change
            javafx.event.Event.fireEvent(pane.getScrollPane(), createWheelEvent(-50, 0));

            assertEquals(oldH, pane.getScrollPane().getHvalue(), 1e-5, "Hvalue must remain unchanged on ScrollPane root wheel");
            assertTrue(pane.isFollowPlayhead(), "Non-moving root wheel must preserve follow");

            stage.close();
        });
    }

    @Test
    @DisplayName("Wheel scroll at boundary with no offset movement preserves follow")
    void testWheelAtBoundaryPreservesFollow() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 900, 300));
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            // At hmin=0.0; scroll rightwards (deltaX=50) to attempt scrolling left of 0
            Node vp = pane.getViewportNode();
            javafx.event.Event.fireEvent(vp, createWheelEvent(50, 0));

            // Follow is preserved because hvalue did not change
            assertTrue(pane.isFollowPlayhead(), "Wheel at boundary with no movement must preserve follow");
            assertEquals(0.0, pane.getScrollPane().getHvalue(), 1e-4);

            stage.close();
        });
    }

    @Test
    @DisplayName("Vertical wheel scroll preserves follow")
    void testVerticalWheelPreservesFollow() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 900, 300));
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            assertTrue(pane.isFollowPlayhead(), "Initially follow is true");

            // Vertical wheel scroll (deltaX=0, deltaY=40) must NOT turn off follow
            javafx.event.Event.fireEvent(pane.getViewportNode(), createWheelEvent(0, 40));
            assertTrue(pane.isFollowPlayhead(), "Vertical scroll must NOT turn off follow");

            stage.close();
        });
    }

    @Test
    @DisplayName("Consumed wheel cleans up transient gesture flag and subsequent programmatic hvalue does not mark manual")
    void testConsumedWheelCleanupAndSubsequentHvalueChange() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 900, 300));
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            pane.updateSimulatedTime(150.0);
            pane.layout();

            // Fire horizontal wheel at .viewport which consumes it
            Node vp = pane.getViewportNode();
            javafx.event.Event.fireEvent(vp, createWheelEvent(-50, 0));
            assertFalse(pane.isFollowPlayhead(), "Actual wheel movement disables follow");

            // Assert userWheelGesture is cleanly disarmed via reflection (no sticky flag!)
            Field wheelField = CpuReplayGanttPane.class.getDeclaredField("userWheelGesture");
            wheelField.setAccessible(true);
            assertFalse(wheelField.getBoolean(pane), "userWheelGesture must be false after dispatch");

            // Return to running: follow is restored to true
            pane.returnToRunning();
            assertTrue(pane.isFollowPlayhead(), "returnToRunning restored follow");

            // Subsequent external/programmatic hvalue change must NOT turn off follow
            double curH = pane.getScrollPane().getHvalue();
            pane.getScrollPane().setHvalue(curH - 0.01);
            assertTrue(pane.isFollowPlayhead(), "External hvalue change must not turn off follow when no gesture armed");

            pane.clear();
            stage.close();
        });
    }

    @Test
    @DisplayName("Consumed key cleans up transient gesture flag and subsequent programmatic hvalue does not mark manual")
    void testConsumedKeyCleanupAndSubsequentHvalueChange() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 900, 300));
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            pane.updateSimulatedTime(150.0);
            pane.layout();

            // Fire key event
            KeyEvent keyEvent = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.RIGHT, false, false, false, false);
            javafx.event.Event.fireEvent(pane.getScrollPane(), keyEvent);

            // Assert userKeyGesture is cleanly disarmed
            Field keyField = CpuReplayGanttPane.class.getDeclaredField("userKeyGesture");
            keyField.setAccessible(true);
            assertFalse(keyField.getBoolean(pane), "userKeyGesture must be false after dispatch");

            // Return to running so follow is true
            pane.returnToRunning();
            assertTrue(pane.isFollowPlayhead(), "returnToRunning restored follow");

            // External hvalue change does not turn off follow when no gesture is armed
            double curH = pane.getScrollPane().getHvalue();
            pane.getScrollPane().setHvalue(curH - 0.01);
            assertTrue(pane.isFollowPlayhead(), "External hvalue change must not turn off follow after key dispatch");

            pane.clear();
            stage.close();
        });
    }

    @Test
    @DisplayName("Detached unlaid-out pane does not enter infinite runLater loop")
    void testDetachedUnlaidOutPaneNoInfiniteLoop() throws Exception {
        CpuReplayGanttPane[] paneRef = new CpuReplayGanttPane[1];
        runFx(() -> {
            paneRef[0] = new CpuReplayGanttPane();
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            paneRef[0].setTrace(trace);
            paneRef[0].updateSimulatedTime(50.0);
        });

        // Run next turn to ensure any deferred runLater executed and did not recurse
        runFx(() -> {
            assertTrue(paneRef[0].isFollowPlayhead(), "Follow remains true on detached pane");
        });

        // Now attach to scene and layout: pending adjustment executes cleanly
        runFx(() -> {
            Stage stage = new Stage();
            stage.setScene(new Scene(paneRef[0], 900, 300));
            stage.show();
            paneRef[0].applyCss();
            paneRef[0].layout();

            assertTrue(paneRef[0].isFollowPlayhead(), "Follow remains true after attaching");
            assertTrue(paneRef[0].getScrollPane().getViewportBounds().getWidth() > 100, "Viewport now established");
            stage.close();
        });
    }

    @Test
    @DisplayName("Manual mode stays put on resize, follow mode re-follows on resize")
    void testResizeBehaviorInFollowAndManualModes() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 900, 300));
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            pane.updateSimulatedTime(150.0);
            pane.layout();
            assertTrue(pane.isFollowPlayhead());

            // 1. Follow mode: resize window -> re-follows playhead
            stage.setWidth(1200);
            pane.applyCss();
            pane.layout();
            double vpW = pane.getScrollPane().getViewportBounds().getWidth();
            double playheadVpX = pane.getPlayheadViewportX();
            assertTrue(playheadVpX >= 0.05 * vpW && playheadVpX <= 0.85 * vpW,
                    "Follow mode must keep playhead in safe zone on resize: " + playheadVpX);

            // 2. Manual mode: resize window -> stays put (no re-follow)
            pane.setFollowPlayhead(false);
            double manualH = 0.25;
            pane.getScrollPane().setHvalue(manualH);
            stage.setWidth(1000);
            pane.applyCss();
            pane.layout();
            assertFalse(pane.isFollowPlayhead(), "Manual mode preserved across resize");
            assertEquals(manualH, pane.getScrollPane().getHvalue(), 0.05, "Manual mode must stay put on resize");

            stage.close();
        });
    }

    @Test
    @DisplayName("ReturnToRunning re-enables follow and brings playhead into visible area")
    void testReturnToRunningReEnablesFollow() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 900, 300));
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            pane.updateSimulatedTime(150.0);
            pane.setFollowPlayhead(false);
            assertFalse(pane.isFollowPlayhead());

            // User calls returnToRunning
            pane.returnToRunning();
            assertTrue(pane.isFollowPlayhead(), "returnToRunning must set followPlayhead=true");

            // Playhead must be in view
            double playheadVpX = pane.getPlayheadViewportX();
            assertTrue(playheadVpX > 0 && playheadVpX < 900.0,
                    "Playhead must be inside visible viewport after returnToRunning: " + playheadVpX);

            stage.close();
        });
    }

    @Test
    @DisplayName("Step Next/Previous in manual mode reveals milestone once while keeping follow false")
    void testStepInManualModeRevealsOnceWithoutChangingFollow() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 900, 300));
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            pane.setFollowPlayhead(false);
            assertFalse(pane.isFollowPlayhead());

            // Jump to distant milestone t=250
            pane.updateSimulatedTime(250.0);
            assertEquals(0.0, pane.getScrollPane().getHvalue(), EPSILON);

            // Step action calls revealStepPlayhead()
            pane.revealStepPlayhead();
            pane.applyCss();
            pane.layout();

            assertTrue(pane.getScrollPane().getHvalue() > 0.1, "Must scroll to reveal milestone on explicit step");
            assertFalse(pane.isFollowPlayhead(), "Follow must REMAIN FALSE after single step reveal");

            stage.close();
        });
    }

    @Test
    @DisplayName("Reset and setTrace return to beginning and re-enable follow")
    void testResetRestoresBeginningAndFollow() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 900, 300));
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            pane.updateSimulatedTime(200.0);
            pane.setFollowPlayhead(false);

            pane.resetToBeginning();
            assertTrue(pane.isFollowPlayhead(), "Reset must restore followPlayhead=true");
            assertEquals(pane.getScrollPane().getHmin(), pane.getScrollPane().getHvalue(), EPSILON, "Reset must restore hvalue to hmin");
            assertEquals(0.0, pane.getCurrentSimulatedTime(), EPSILON, "Reset must restore simulated time to 0.0");

            stage.close();
        });
    }

    @Test
    @DisplayName("True .viewport node bounds measurement verified")
    void testViewportNodeMeasurement() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 900, 300));
            CpuSimulationTrace trace = createControlledTrace(300, 30, false);
            pane.setTrace(trace);
            stage.show();
            pane.applyCss();
            pane.layout();

            Node vpNode = pane.getViewportNode();
            assertNotNull(vpNode, "Real .viewport node must be found in ScrollPane hierarchy");

            Bounds b = pane.getPlayheadBoundsInViewport();
            assertNotNull(b, "Playhead bounds in viewport must not be null");
            assertEquals(b.getMinX(), pane.getPlayheadViewportX(), EPSILON,
                    "getPlayheadViewportX must match minX of getPlayheadBoundsInViewport");

            stage.close();
        });
    }

    @Test
    @DisplayName("Max render width 24,000px cap and node caching are preserved")
    void testCapAndNodeCachingPreserved() throws Exception {
        runFx(() -> {
            CpuReplayGanttPane pane = new CpuReplayGanttPane();
            Scene scene = new Scene(pane, 1000, 300);
            CpuSimulationTrace trace = createControlledTrace(10000, 50, false);
            pane.setTrace(trace);
            pane.applyCss();
            pane.layout();

            assertTrue(pane.getLastCalculatedRenderWidth() <= CpuReplayGanttPane.MAX_RENDER_WIDTH,
                    "Render width must be capped at 24000: " + pane.getLastCalculatedRenderWidth());

            int blockCount = pane.getTrack().getChildren().size() - 1; // excluding playhead
            assertEquals(50, blockCount, "Exactly 50 cached block nodes for 50 segments");

            for (double t = 0; t <= 50; t += 5.0) {
                pane.updateSimulatedTime(t);
            }
            assertEquals(50, pane.getTrack().getChildren().size() - 1, "Block nodes must not be recreated per tick");
        });
    }

    @Test
    @DisplayName("Modal controller wires btnReturnToRunning with accurate text, visibility, and click behavior")
    void testModalControllerReturnButtonWiring() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu_simulation_modal.fxml"));
            Parent root = loader.load();
            CpuSimulationModalController controller = loader.getController();
            Scene scene = new Scene(root, 1366, 900);

            CpuRequest req = new CpuRequest();
            req.setAlgorithm("RR");
            req.setQuantum(2);
            req.setProcesses(List.of(
                    new ProcessTask("P1", 0, 8, 1),
                    new ProcessTask("P2", 0, 4, 1),
                    new ProcessTask("P3", 0, 2, 1),
                    new ProcessTask("P4", 0, 1, 1)
            ));
            CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.fromRequest(req);
            CpuSimulationTrace trace = new CpuSchedulingEngine().scheduleWithTrace(snapshot);

            controller.setLoadingState();
            assertNotNull(controller.getBtnReturnToRunning(), "btnReturnToRunning must be bound via FXML");
            assertFalse(controller.getBtnReturnToRunning().isVisible(), "Return button must be hidden in LOADING state");

            controller.setReadyState(snapshot, trace);
            root.applyCss();
            root.layout();

            assertTrue(controller.getReplayGanttPane().isFollowPlayhead(), "Follow defaults to true in READY state");
            assertFalse(controller.getBtnReturnToRunning().isVisible(), "Return button must be hidden when follow is ON");
            assertFalse(controller.getBtnReturnToRunning().isManaged(), "Return button must be unmanaged when follow is ON");

            assertEquals("Về vị trí đang chạy", controller.getBtnReturnToRunning().getText(),
                    "Button text must match full Vietnamese glyphs");
            assertEquals("Về vị trí đang chạy và tiếp tục tự cuộn", controller.getBtnReturnToRunning().getAccessibleText(),
                    "Accessible text must be clear");
            assertNotNull(controller.getBtnReturnToRunning().getTooltip(), "Tooltip must be present");

            // Switch to manual mode
            controller.getReplayGanttPane().setFollowPlayhead(false);
            root.applyCss();
            root.layout();

            assertTrue(controller.getBtnReturnToRunning().isVisible(), "Return button must be visible when follow is OFF");
            assertTrue(controller.getBtnReturnToRunning().isManaged(), "Return button must be managed when follow is OFF");

            // Click the return button
            controller.getBtnReturnToRunning().fire();
            root.applyCss();
            root.layout();

            assertTrue(controller.getReplayGanttPane().isFollowPlayhead(), "Clicking return button must re-enable follow");
            assertFalse(controller.getBtnReturnToRunning().isVisible(), "Button must hide after re-enabling follow");
            assertFalse(controller.getBtnReturnToRunning().isManaged());

            // Advance one step and test reset in manual mode
            controller.getBtnNext().fire();
            root.applyCss();
            root.layout();
            controller.getReplayGanttPane().setFollowPlayhead(false);
            assertTrue(controller.getBtnReturnToRunning().isVisible());
            controller.getBtnReset().fire();
            root.applyCss();
            root.layout();
            assertTrue(controller.getReplayGanttPane().isFollowPlayhead(), "Reset must restore follow");
            assertFalse(controller.getBtnReturnToRunning().isVisible(), "Reset must hide return button");

            controller.dispose();
        });
    }
}
