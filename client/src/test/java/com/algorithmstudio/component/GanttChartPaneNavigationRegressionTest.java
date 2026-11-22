package com.algorithmstudio.component;

import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GanttSegment;
import com.algorithmstudio.model.ProcessMetric;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression & visual geometry test suite for CPU-GANTT-NEXT-01:
 * - Single-click NEXT scrolls to exact actual rendered start boundary of the next segment
 * - Repeated process occurrences in RR/MLFQ are stepped individually
 * - Shared time ruler moves 1:1 with execution blocks
 * - Native rapid double-click overrides/cancels single-step and jumps to exact hmax
 * - Manual scroll (wheel / hvalue) followed by NEXT advances from current viewport left edge
 * - Button disables on no data, empty/cleared data, fitting content, and end of scroll;
 *   re-enables on scroll back, narrow resize, and new schedule render
 * - Empty/cleared render resets navigation and scroll position
 * - Scrollbar and panning preserved
 * - Keyboard accessibility (focusTraversable, Space/Enter, Vietnamese tooltip & accessible text)
 * - Light & Dark glassmorphism styling, constant dimensions on hover/pressed/focused/disabled,
 *   and zero overlap with blocks, ruler ticks, or bottom horizontal scrollbar
 */
class GanttChartPaneNavigationRegressionTest {

    private static final double EPS = 1e-3;
    private static final double GEOM_TOL = 2.0;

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
        future.get(15, TimeUnit.SECONDS);
    }

    private static File getScreenshotDir() {
        File cwdClientTarget = new File("client/target/gantt-next-01");
        File localTarget = new File("target/gantt-next-01");
        File dir = new File("client/pom.xml").exists() ? cwdClientTarget : localTarget;
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IllegalStateException("Could not create screenshot directory: " + dir.getAbsolutePath());
        }
        return dir;
    }

    private static CpuResponse createRrScheduleWithRepeatedProcesses() {
        List<GanttSegment> segments = List.of(
                new GanttSegment("P1", 0, 3),
                new GanttSegment("P2", 3, 6),
                new GanttSegment("P3", 6, 9),
                new GanttSegment("IDLE", 9, 11),
                new GanttSegment("P1", 11, 14),
                new GanttSegment("P3", 14, 17),
                new GanttSegment("P4", 17, 20),
                new GanttSegment("P1", 20, 22),
                new GanttSegment("P2", 22, 25),
                new GanttSegment("P4", 25, 28)
        );
        List<ProcessMetric> metrics = List.of(
                new ProcessMetric("P1", 0, 8, 1, 22, 14),
                new ProcessMetric("P2", 1, 6, 2, 25, 18),
                new ProcessMetric("P3", 2, 6, 1, 17, 9),
                new ProcessMetric("P4", 4, 6, 3, 28, 18)
        );
        return new CpuResponse("RR", 3, segments, metrics, 14.75, 23.0, 0.14, 28);
    }

    private static CpuResponse createShortFittingSchedule() {
        List<GanttSegment> segments = List.of(
                new GanttSegment("P1", 0, 2),
                new GanttSegment("P2", 2, 4)
        );
        List<ProcessMetric> metrics = List.of(
                new ProcessMetric("P1", 0, 2, 1, 2, 0),
                new ProcessMetric("P2", 2, 2, 2, 4, 0)
        );
        return new CpuResponse("FCFS", 3, segments, metrics, 0.0, 3.0, 0.5, 4);
    }

    private static void pulseLayout(Parent root) {
        root.applyCss();
        root.layout();
        root.applyCss();
    }

    private static void firePrimaryMouseClick(Node target, int clickCount) {
        target.fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, 16, 16, 16, 16,
                MouseButton.PRIMARY, clickCount, false, false, false, false,
                true, false, false, true, false, false, null));
        target.fireEvent(new MouseEvent(MouseEvent.MOUSE_RELEASED, 16, 16, 16, 16,
                MouseButton.PRIMARY, clickCount, false, false, false, false,
                false, false, false, true, false, false, null));
        target.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 16, 16, 16, 16,
                MouseButton.PRIMARY, clickCount, false, false, false, false,
                false, false, false, true, false, false, null));
    }

    private static ScrollBar findHorizontalScrollBar(ScrollPane scrollPane) {
        for (Node n : scrollPane.lookupAll(".scroll-bar")) {
            if (n instanceof ScrollBar sb && sb.getOrientation() == Orientation.HORIZONTAL) {
                return sb;
            }
        }
        return null;
    }

    private static void savePng(Scene scene, String name) throws IOException {
        File out = new File(getScreenshotDir(), name);
        WritableImage img = scene.snapshot(null);
        assertTrue(ImageIO.write(SwingFXUtils.fromFXImage(img, null), "png", out),
                "Failed writing PNG: " + out.getAbsolutePath());
    }

    private static void assertViewportLeftMatchesSegment(GanttChartPane pane, int segIndex, String context) {
        Node vp = pane.getScrollPane().lookup(".viewport");
        assertNotNull(vp, "Viewport node must exist");
        Bounds vpScene = vp.localToScene(vp.getBoundsInLocal());
        Node block = pane.getTrack().getChildren().get(segIndex);
        Node tick = pane.getTimelineAxis().getChildren().get(segIndex);
        Bounds blockScene = block.localToScene(block.getBoundsInLocal());
        Bounds tickScene = tick.localToScene(tick.getBoundsInLocal());

        assertEquals(vpScene.getMinX(), blockScene.getMinX(), GEOM_TOL,
                context + ": segment " + segIndex + " start must align with viewport left edge");
        assertEquals(vpScene.getMinX(), tickScene.getMinX(), GEOM_TOL,
                context + ": ruler tick " + segIndex + " must move with block to viewport left edge");
    }

    @Test
    @DisplayName("Single-click NEXT steps through actual boundaries including repeated process labels and moves shared ruler")
    void testSingleClickActualBoundaryAndRepeatedLabels() throws Exception {
        runFx(() -> {
            GanttChartPane pane = new GanttChartPane();
            StackPane root = new StackPane(pane);
            Scene scene = new Scene(root, 620, 200);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            try {
                CpuResponse rr = createRrScheduleWithRepeatedProcesses();
                pane.renderGantt(rr);
                pulseLayout(root);

                Button btnNext = pane.getNextButton();
                assertNotNull(btnNext);
                assertFalse(btnNext.isDisable(), "Overflowing schedule must enable NEXT button");
                assertEquals(pane.getScrollPane().getHmin(), pane.getScrollPane().getHvalue(), EPS);

                // Click 1 -> Segment 1 (P2: 3-6)
                firePrimaryMouseClick(btnNext, 1);
                pulseLayout(root);
                assertViewportLeftMatchesSegment(pane, 1, "Click 1 (P2 3-6)");

                // Click 2 -> Segment 2 (P3: 6-9)
                firePrimaryMouseClick(btnNext, 1);
                pulseLayout(root);
                assertViewportLeftMatchesSegment(pane, 2, "Click 2 (P3 6-9)");

                // Click 3 -> Segment 3 (IDLE: 9-11)
                firePrimaryMouseClick(btnNext, 1);
                pulseLayout(root);
                assertViewportLeftMatchesSegment(pane, 3, "Click 3 (IDLE 9-11)");

                // Click 4 -> Segment 4 (repeated P1: 11-14)
                firePrimaryMouseClick(btnNext, 1);
                pulseLayout(root);
                assertViewportLeftMatchesSegment(pane, 4, "Click 4 (repeated P1 11-14)");

                // Click 5 -> Segment 5 (repeated P3: 14-17)
                btnNext.fire();
                pulseLayout(root);
                assertViewportLeftMatchesSegment(pane, 5, "Click 5 via fire() (repeated P3 14-17)");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    @DisplayName("Rapid native double-click cancels/overrides single navigation and jumps to exact hmax")
    void testRapidNativeDoubleClickJumpsToHmax() throws Exception {
        runFx(() -> {
            GanttChartPane pane = new GanttChartPane();
            StackPane root = new StackPane(pane);
            Scene scene = new Scene(root, 620, 200);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            try {
                pane.renderGantt(createRrScheduleWithRepeatedProcesses());
                pulseLayout(root);

                Button btnNext = pane.getNextButton();
                ScrollPane sp = pane.getScrollPane();
                assertFalse(btnNext.isDisable());

                // Rapid native double-click sequence: click 1 then click 2
                firePrimaryMouseClick(btnNext, 1);
                firePrimaryMouseClick(btnNext, 2);
                pulseLayout(root);

                assertEquals(sp.getHmax(), sp.getHvalue(), 1e-5,
                        "Rapid double-click must jump all the way to exact hmax");
                assertTrue(btnNext.isDisable(), "Button must disable after reaching rightmost scroll position");

                // Re-render and verify synthetic clickCount=2 MouseEvent directly from middle position
                pane.renderGantt(createRrScheduleWithRepeatedProcesses());
                pulseLayout(root);
                firePrimaryMouseClick(btnNext, 1);
                pulseLayout(root);
                assertTrue(sp.getHvalue() > sp.getHmin() && sp.getHvalue() < sp.getHmax());

                btnNext.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 16, 16, 16, 16,
                        MouseButton.PRIMARY, 2, false, false, false, false,
                        false, false, false, true, false, false, null));
                pulseLayout(root);
                assertEquals(sp.getHmax(), sp.getHvalue(), 1e-5, "Direct double-click event must jump to hmax");
                assertTrue(btnNext.isDisable());
            } finally {
                stage.close();
            }
        });
    }

    @Test
    @DisplayName("Aborted second press (leave/disarm + outside release without CLICKED) keeps Enter/Space/fire working")
    void testAbortedSecondClickDoesNotStallKeyboardOrProgrammaticNavigation() throws Exception {
        runFx(() -> {
            GanttChartPane pane = new GanttChartPane();
            StackPane root = new StackPane(pane);
            Scene scene = new Scene(root, 620, 200);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            try {
                pane.renderGantt(createRrScheduleWithRepeatedProcesses());
                pulseLayout(root);

                Button btnNext = pane.getNextButton();
                ScrollPane sp = pane.getScrollPane();

                // Click 1 advances to Segment 1
                firePrimaryMouseClick(btnNext, 1);
                pulseLayout(root);
                assertViewportLeftMatchesSegment(pane, 1, "Initial click before aborted second press");
                double hAfterFirstClick = sp.getHvalue();

                // Start second press (clickCount=2), leave & drag outside to disarm, release outside without CLICKED
                btnNext.fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, 16, 16, 16, 16,
                        MouseButton.PRIMARY, 2, false, false, false, false,
                        true, false, false, true, false, false, null));
                btnNext.fireEvent(new MouseEvent(MouseEvent.MOUSE_EXITED, -20, -20, -20, -20,
                        MouseButton.PRIMARY, 2, false, false, false, false,
                        true, false, false, false, false, false, null));
                btnNext.fireEvent(new MouseEvent(MouseEvent.MOUSE_DRAGGED, -20, -20, -20, -20,
                        MouseButton.PRIMARY, 2, false, false, false, false,
                        true, false, false, false, false, false, null));
                btnNext.fireEvent(new MouseEvent(MouseEvent.MOUSE_RELEASED, -20, -20, -20, -20,
                        MouseButton.PRIMARY, 2, false, false, false, false,
                        false, false, false, false, false, false, null));
                pulseLayout(root);

                assertEquals(hAfterFirstClick, sp.getHvalue(), EPS,
                        "Aborted second click must not advance or jump to end");
                assertFalse(btnNext.isPressed(), "Outside release must clear pressed state");
                assertFalse(btnNext.isDisable(), "Button must remain enabled");

                // Keyboard Enter must still advance to Segment 2
                btnNext.requestFocus();
                pulseLayout(root);
                btnNext.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
                pulseLayout(root);
                assertViewportLeftMatchesSegment(pane, 2, "Keyboard Enter after aborted second click");

                // Keyboard Space (press + release) must advance to Segment 3
                btnNext.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, " ", " ", KeyCode.SPACE, false, false, false, false));
                btnNext.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, " ", " ", KeyCode.SPACE, false, false, false, false));
                pulseLayout(root);
                assertViewportLeftMatchesSegment(pane, 3, "Keyboard Space after aborted second click");

                // Programmatic fire() must advance to Segment 4
                btnNext.fire();
                pulseLayout(root);
                assertViewportLeftMatchesSegment(pane, 4, "Programmatic fire() after aborted second click");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    @DisplayName("Manual scroll then click advances from current viewport left edge and preserves scrollbar/panning")
    void testManualScrollThenClickAndScrollbarPanningPreserved() throws Exception {
        runFx(() -> {
            GanttChartPane pane = new GanttChartPane();
            StackPane root = new StackPane(pane);
            Scene scene = new Scene(root, 620, 200);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            try {
                pane.renderGantt(createRrScheduleWithRepeatedProcesses());
                pulseLayout(root);

                ScrollPane sp = pane.getScrollPane();
                Button btnNext = pane.getNextButton();
                assertTrue(sp.isPannable(), "ScrollPane panning must remain enabled");
                assertEquals(ScrollPane.ScrollBarPolicy.AS_NEEDED, sp.getHbarPolicy());
                assertEquals(ScrollPane.ScrollBarPolicy.NEVER, sp.getVbarPolicy());
                assertNotNull(findHorizontalScrollBar(sp), "Horizontal scrollbar must remain present");

                // Position viewport manually in the middle of Segment 1 (P2: 3-6)
                double seg1Start = pane.getTrack().getChildren().get(1).getBoundsInParent().getMinX();
                double seg2Start = pane.getTrack().getChildren().get(2).getBoundsInParent().getMinX();
                double midOffset = (seg1Start + seg2Start) * 0.5;
                double overflow = sp.getContent().getLayoutBounds().getWidth() - sp.getViewportBounds().getWidth();
                sp.setHvalue(CpuGanttScrollHelper.pixelOffsetToHvalue(midOffset, sp.getHmin(), sp.getHmax(), overflow));
                pulseLayout(root);
                assertFalse(btnNext.isDisable());

                // Next click must advance to Segment 2 (P3: 6-9)
                firePrimaryMouseClick(btnNext, 1);
                pulseLayout(root);
                assertViewportLeftMatchesSegment(pane, 2, "Manual forward offset -> click Next -> Segment 2");

                // Scroll manually to the very end -> button disables
                sp.setHvalue(sp.getHmax());
                pulseLayout(root);
                assertTrue(btnNext.isDisable(), "Manual scroll to hmax must disable button");

                // Scroll manually back via wheel on .viewport -> button re-enables
                Node vp = sp.lookup(".viewport");
                assertNotNull(vp);
                Event.fireEvent(vp, new ScrollEvent(
                        ScrollEvent.SCROLL, 40, 40, 40, 40,
                        false, false, false, false, false, false,
                        120, 0, 120, 0,
                        ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                        ScrollEvent.VerticalTextScrollUnits.NONE, 0,
                        0, null
                ));
                pulseLayout(root);
                assertTrue(sp.getHvalue() < sp.getHmax(), "Wheel scroll left must move hvalue back from hmax");
                assertFalse(btnNext.isDisable(), "Scrolling back from end must re-enable button");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    @DisplayName("Disable/enable lifecycle: no data, empty clear, fitting, resize, and re-render")
    void testDisableEnableLifecycleResizeAndRerender() throws Exception {
        runFx(() -> {
            GanttChartPane pane = new GanttChartPane();
            StackPane root = new StackPane(pane);
            Scene scene = new Scene(root, 1000, 200);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            try {
                Button btnNext = pane.getNextButton();
                ScrollPane sp = pane.getScrollPane();

                // 1. No data initially -> disabled
                pulseLayout(root);
                assertTrue(btnNext.isDisable(), "No initial data -> disabled");

                // 2. Short schedule fitting inside 1000px viewport -> disabled
                pane.renderGantt(createShortFittingSchedule());
                pulseLayout(root);
                assertTrue(btnNext.isDisable(), "Fitting short schedule -> disabled");

                // 3. Resize narrower (360px) so minTotalRequired (480px) overflows -> re-enabled
                stage.setWidth(360);
                root.resize(360, 200);
                pulseLayout(root);
                assertFalse(btnNext.isDisable(), "Narrow viewport overflow -> re-enabled");

                // 4. Resize wider again (1000px) -> disabled again
                stage.setWidth(1000);
                root.resize(1000, 200);
                pulseLayout(root);
                assertTrue(btnNext.isDisable(), "Wide viewport fits again -> disabled");

                // 5. Render overflowing schedule, jump to end, then re-render new overflowing schedule -> reset & enabled
                pane.renderGantt(createRrScheduleWithRepeatedProcesses());
                pulseLayout(root);
                assertFalse(btnNext.isDisable());
                sp.setHvalue(sp.getHmax());
                pulseLayout(root);
                assertTrue(btnNext.isDisable(), "At end -> disabled");

                pane.renderGantt(createRrScheduleWithRepeatedProcesses());
                pulseLayout(root);
                assertEquals(sp.getHmin(), sp.getHvalue(), EPS, "Re-render must reset scroll to beginning");
                assertFalse(btnNext.isDisable(), "New overflowing schedule must re-enable button");

                // 6. Move partway, then clear with null/empty -> resets scroll and disables
                firePrimaryMouseClick(btnNext, 1);
                pulseLayout(root);
                assertTrue(sp.getHvalue() > sp.getHmin());

                pane.renderGantt(null);
                pulseLayout(root);
                assertEquals(sp.getHmin(), sp.getHvalue(), EPS, "renderGantt(null) must reset scroll to hmin");
                assertTrue(pane.getTrack().getChildren().isEmpty());
                assertTrue(pane.getTimelineAxis().getChildren().isEmpty());
                assertTrue(btnNext.isDisable(), "renderGantt(null) must disable button");

                pane.renderGantt(createRrScheduleWithRepeatedProcesses());
                pulseLayout(root);
                assertFalse(btnNext.isDisable());
                pane.renderGantt(new CpuResponse("FCFS", 3, List.of(), List.of(), 0, 0, 0, 0));
                pulseLayout(root);
                assertEquals(sp.getHmin(), sp.getHvalue(), EPS, "Empty segments must reset navigation");
                assertTrue(btnNext.isDisable(), "Empty segments must disable button");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    @DisplayName("Keyboard accessibility, Vietnamese tooltip/labels, Light/Dark glass geometry & PNG captures")
    void testFullCpuWorkspaceGeometryGlassStatesAndScreenshots() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu.fxml"));
            Parent cpuWorkspace = loader.load();
            CpuController controller = loader.getController();
            controller.cancelPendingTasks();
            controller.setSuppressAlertsForTesting(true);

            // Wrap workspace inside StackPane scene root so ThemeManager supplies .root.theme-dark ancestor context.
            StackPane root = new StackPane(cpuWorkspace);
            Scene scene = new Scene(root, 1180, 760);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            try {
                Method applyResponse = CpuController.class.getDeclaredMethod("applyResponse", CpuResponse.class);
                applyResponse.setAccessible(true);

                // Populate overflowing RR schedule
                applyResponse.invoke(controller, createRrScheduleWithRepeatedProcesses());
                pulseLayout(root);

                GanttChartPane gantt = controller.getGanttChartPane();
                Button btnNext = gantt.getNextButton();
                ScrollPane sp = gantt.getScrollPane();
                Node viewport = sp.lookup(".viewport");
                ScrollBar hbar = findHorizontalScrollBar(sp);
                assertNotNull(viewport);
                assertNotNull(hbar);

                // Verify accessibility & Vietnamese metadata
                assertTrue(btnNext.isFocusTraversable(), "Button must be keyboard focusTraversable");
                assertNotNull(btnNext.getAccessibleText());
                assertTrue(btnNext.getAccessibleText().toLowerCase().contains("gantt"),
                        "Accessible text must describe Gantt navigation");
                assertNotNull(btnNext.getAccessibleHelp());
                assertTrue(btnNext.getAccessibleHelp().contains("Space") && btnNext.getAccessibleHelp().contains("đúp"),
                        "Accessible help must explain single and double click");
                assertNotNull(btnNext.getTooltip());
                String tt = btnNext.getTooltip().getText();
                assertTrue(tt.contains("Nhấn") && tt.contains("Nhấn đúp"),
                        "Vietnamese tooltip must explain single click and double click");
                assertTrue(btnNext.getText() == null || btnNext.getText().isEmpty(),
                        "Button must be icon-only");
                assertNotNull(btnNext.getGraphic(), "Chevron icon must be present");
                assertNotNull(btnNext.getGraphic().lookup(".icon-svg"), "IconHelper SVGPath must be present");

                // Keyboard ENTER on focused button must advance one step
                btnNext.requestFocus();
                pulseLayout(root);
                assertTrue(btnNext.isFocused());
                double hBeforeEnter = sp.getHvalue();
                btnNext.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
                pulseLayout(root);
                assertTrue(sp.getHvalue() > hBeforeEnter, "Keyboard ENTER on focused button must advance step");

                // Reset back to start for clean default light capture
                applyResponse.invoke(controller, createRrScheduleWithRepeatedProcesses());
                pulseLayout(root);
                assertFalse(btnNext.isDisable());

                // Verify geometry & zero overlap in Light mode
                verifyGeometryAndStates(root, controller, gantt, btnNext, viewport, hbar, "light");
                savePng(scene, "01_cpu_gantt_next_light_default.png");

                // Step forward twice and capture scrolled state
                firePrimaryMouseClick(btnNext, 1);
                firePrimaryMouseClick(btnNext, 1);
                pulseLayout(root);
                assertViewportLeftMatchesSegment(gantt, 2, "Full workspace click 2");
                savePng(scene, "02_cpu_gantt_next_light_scrolled_step.png");

                // Double-click to end -> disabled state capture
                firePrimaryMouseClick(btnNext, 1);
                firePrimaryMouseClick(btnNext, 2);
                pulseLayout(root);
                assertEquals(sp.getHmax(), sp.getHvalue(), 1e-5);
                assertTrue(btnNext.isDisable());
                savePng(scene, "03_cpu_gantt_next_light_end_disabled.png");

                // Short fitting schedule -> disabled state capture
                applyResponse.invoke(controller, createShortFittingSchedule());
                pulseLayout(root);
                assertTrue(btnNext.isDisable(), "Short fitting schedule in full CPU view must disable button");
                savePng(scene, "06_cpu_gantt_next_light_fits_disabled.png");

                // Restore overflowing schedule and switch to Dark theme
                applyResponse.invoke(controller, createRrScheduleWithRepeatedProcesses());
                ThemeManager.applyTheme("dark");
                pulseLayout(root);
                assertFalse(btnNext.isDisable());

                verifyGeometryAndStates(root, controller, gantt, btnNext, viewport, hbar, "dark");
                savePng(scene, "04_cpu_gantt_next_dark_default.png");

                // Hover state capture in dark theme (and assert dimensions unchanged)
                PseudoClass hover = PseudoClass.getPseudoClass("hover");
                btnNext.pseudoClassStateChanged(hover, true);
                pulseLayout(root);
                assertEquals(32.0, btnNext.getWidth(), 0.5);
                assertEquals(32.0, btnNext.getHeight(), 0.5);
                savePng(scene, "05_cpu_gantt_next_dark_hover.png");
                btnNext.pseudoClassStateChanged(hover, false);
            } finally {
                controller.dispose();
                stage.close();
            }
        });
    }

    private static void verifyGeometryAndStates(
            Parent root,
            CpuController controller,
            GanttChartPane gantt,
            Button btnNext,
            Node viewport,
            ScrollBar hbar,
            String theme
    ) {
        Region ganttContainer = controller.getGanttContainer();
        Bounds containerBounds = ganttContainer.localToScene(ganttContainer.getLayoutBounds());
        Bounds btnBounds = btnNext.localToScene(btnNext.getLayoutBounds());
        Bounds vpBounds = viewport.localToScene(viewport.getLayoutBounds());
        Bounds trackBounds = gantt.getTrack().localToScene(gantt.getTrack().getLayoutBounds());
        Bounds hbarBounds = hbar.localToScene(hbar.getLayoutBounds());

        // Card height unchanged (~158px) and button strictly inside container
        assertTrue(containerBounds.getHeight() >= 153.0 && containerBounds.getHeight() <= 162.0,
                theme + ": ganttContainer height must remain established (~158px), was " + containerBounds.getHeight());
        assertEquals(32.0, btnNext.getWidth(), 0.5, theme + ": button layout width must be 32px");
        assertEquals(32.0, btnNext.getHeight(), 0.5, theme + ": button layout height must be 32px");
        assertEquals(32.0, btnBounds.getWidth(), 0.5, theme + ": button scene width must be 32px");
        assertEquals(32.0, btnBounds.getHeight(), 0.5, theme + ": button scene height must be 32px");
        assertTrue(btnBounds.getMinX() >= vpBounds.getMaxX(),
                theme + ": button must sit strictly to the right of Gantt viewport (no block/tick overlap)");
        assertTrue(btnBounds.getMaxX() <= containerBounds.getMaxX() - 4.0,
                theme + ": button must stay inside ganttContainer right padding");

        // Vertically centered beside track
        double btnCenterY = (btnBounds.getMinY() + btnBounds.getMaxY()) * 0.5;
        double trackCenterY = (trackBounds.getMinY() + trackBounds.getMaxY()) * 0.5;
        assertEquals(trackCenterY, btnCenterY, 1.5,
                theme + ": button must be vertically centered beside execution track");

        // Bottom scrollbar and ruler remain strictly outside/below or left of the button
        assertTrue(btnBounds.getMaxY() <= hbarBounds.getMinY() + 1.0 || btnBounds.getMinX() >= hbarBounds.getMaxX(),
                theme + ": button must not overlap bottom horizontal scrollbar");
        for (Node block : gantt.getTrack().getChildren()) {
            Bounds b = block.localToScene(block.getLayoutBounds());
            double visMinX = Math.max(b.getMinX(), vpBounds.getMinX());
            double visMaxX = Math.min(b.getMaxX(), vpBounds.getMaxX());
            double visMinY = Math.max(b.getMinY(), vpBounds.getMinY());
            double visMaxY = Math.min(b.getMaxY(), vpBounds.getMaxY());
            if (visMaxX > visMinX && visMaxY > visMinY) {
                assertFalse(btnBounds.intersects(visMinX, visMinY, visMaxX - visMinX, visMaxY - visMinY),
                        theme + ": button must cover zero visible execution blocks");
            }
        }
        for (Node tick : gantt.getTimelineAxis().getChildren()) {
            Bounds t = tick.localToScene(tick.getLayoutBounds());
            double visMinX = Math.max(t.getMinX(), vpBounds.getMinX());
            double visMaxX = Math.min(t.getMaxX(), vpBounds.getMaxX());
            double visMinY = Math.max(t.getMinY(), vpBounds.getMinY());
            double visMaxY = Math.min(t.getMaxY(), vpBounds.getMaxY());
            if (visMaxX > visMinX && visMaxY > visMinY) {
                assertFalse(btnBounds.intersects(visMinX, visMinY, visMaxX - visMinX, visMaxY - visMinY),
                        theme + ": button must not intersect any visible timeline ruler label");
            }
        }

        // Glassmorphism visual contract, circular CornerRadii & invariant dimensions across hover/pressed/focused
        assertNotNull(btnNext.getBackground(), theme + ": glass background must exist");
        var fills = btnNext.getBackground().getFills();
        assertTrue(fills.size() >= 2,
                theme + ": glass button must have translucent base + sheen gradient layers");
        assertCircularCornerRadii(fills.get(0).getRadii(), 16.0, theme + " outer background fill");
        assertCircularCornerRadii(fills.get(1).getRadii(), 15.0, theme + " inner sheen background fill");
        assertNotNull(btnNext.getBorder(), theme + ": glass button must have thin border");
        var strokes = btnNext.getBorder().getStrokes();
        assertFalse(strokes.isEmpty(), theme + ": glass border strokes must exist");
        assertCircularCornerRadii(strokes.get(0).getRadii(), 16.0, theme + " border stroke");
        assertNotNull(btnNext.getEffect(), theme + ": glass button must have restrained shadow effect");
        SVGPath svg = (SVGPath) btnNext.getGraphic().lookup(".icon-svg");
        assertNotNull(svg.getStroke(), theme + ": chevron stroke must be styled");

        double baseW = btnNext.getWidth();
        double baseH = btnNext.getHeight();
        double baseX = btnNext.getLayoutX();
        double baseY = btnNext.getLayoutY();

        PseudoClass hover = PseudoClass.getPseudoClass("hover");
        PseudoClass pressed = PseudoClass.getPseudoClass("pressed");
        PseudoClass focused = PseudoClass.getPseudoClass("focused");

        for (PseudoClass pc : List.of(hover, pressed, focused)) {
            btnNext.pseudoClassStateChanged(pc, true);
            pulseLayout(root);
            assertEquals(baseW, btnNext.getWidth(), 0.01, theme + " " + pc + ": width must not change");
            assertEquals(baseH, btnNext.getHeight(), 0.01, theme + " " + pc + ": height must not change");
            assertEquals(baseX, btnNext.getLayoutX(), 0.01, theme + " " + pc + ": layoutX must not shift");
            assertEquals(baseY, btnNext.getLayoutY(), 0.01, theme + " " + pc + ": layoutY must not shift");
            btnNext.pseudoClassStateChanged(pc, false);
        }
        pulseLayout(root);
    }

    private static void assertCircularCornerRadii(CornerRadii radii, double expectedRadius, String context) {
        assertNotNull(radii, context + ": CornerRadii must not be null");
        assertEquals(expectedRadius, radii.getTopLeftHorizontalRadius(), 0.01, context + " topLeftH");
        assertEquals(expectedRadius, radii.getTopLeftVerticalRadius(), 0.01, context + " topLeftV");
        assertEquals(expectedRadius, radii.getTopRightHorizontalRadius(), 0.01, context + " topRightH");
        assertEquals(expectedRadius, radii.getTopRightVerticalRadius(), 0.01, context + " topRightV");
        assertEquals(expectedRadius, radii.getBottomRightHorizontalRadius(), 0.01, context + " bottomRightH");
        assertEquals(expectedRadius, radii.getBottomRightVerticalRadius(), 0.01, context + " bottomRightV");
        assertEquals(expectedRadius, radii.getBottomLeftHorizontalRadius(), 0.01, context + " bottomLeftH");
        assertEquals(expectedRadius, radii.getBottomLeftVerticalRadius(), 0.01, context + " bottomLeftV");
    }
}
