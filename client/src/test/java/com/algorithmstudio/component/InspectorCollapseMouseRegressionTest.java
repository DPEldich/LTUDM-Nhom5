package com.algorithmstudio.component;

import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GanttSegment;
import com.algorithmstudio.model.ProcessMetric;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class InspectorCollapseMouseRegressionTest {
    private static final PseudoClass HOVER = PseudoClass.getPseudoClass("hover");

    @BeforeAll
    static void startFx() {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(() -> Platform.setImplicitExit(false));
        }
    }

    private interface FxAction { void run() throws Exception; }

    private static void fx(FxAction action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { action.run(); done.complete(null); }
            catch (Throwable failure) { done.completeExceptionally(failure); }
        });
        done.get(10, TimeUnit.SECONDS);
    }

    private static void click(Node node) {
        node.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
                MouseButton.PRIMARY, 1, false, false, false, false,
                true, false, false, false, false, false, null));
    }

    private static boolean treeVisible(Node node) {
        for (Node current = node; current != null; current = current.getParent()) {
            if (!current.isVisible()) return false;
        }
        return true;
    }

    private static final class Window {
        Parent root;
        MainController controller;
        InspectorCollapseHelper helper;
        TextField input;
        Stage stage;
        boolean cpuPage;

        void open(String page, String theme) throws Exception {
            cpuPage = "cpu".equals(page);
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
            root = loader.load();
            controller = loader.getController();
            controller.showView(page);
            controller.setSidebarState(true);
            Scene scene = new Scene(root, 1360, 840);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme(theme);
            stage = new Stage();
            stage.setScene(scene);
            stage.show();
            helper = "cpu".equals(page) ? controller.getCpuController().getCollapseHelper()
                    : controller.getGraphController().getCollapseHelper();
            input = (TextField) helper.getInspectorContent().lookup("cpu".equals(page) ? "#txtQuantum" : "#sourceNode");
            if ("cpu".equals(page)) {
                // A populated chart has a large preferred width, unlike the empty chart used before FIX1.
                CpuResponse response = new CpuResponse();
                response.setMakespan(25);
                response.setSegments(List.of(
                        new GanttSegment("P1", 0, 3), new GanttSegment("P2", 3, 6),
                        new GanttSegment("P3", 6, 9), new GanttSegment("P4", 9, 11),
                        new GanttSegment("P1", 11, 13), new GanttSegment("P5", 13, 16),
                        new GanttSegment("P6", 16, 19), new GanttSegment("P3", 19, 22),
                        new GanttSegment("P5", 22, 25)));
                var cpu = controller.getCpuController();
                cpu.getGanttChartPane().renderGantt(response);
            }
            root.applyCss();
            root.layout();
        }

        void populateTable() {
            if (cpuPage) controller.getCpuController().getTableCpu().getItems().setAll(
                    new ProcessMetric("P1", 0, 5, 2, 13, 8),
                    new ProcessMetric("P2", 1, 3, 1, 6, 2));
        }

        void close() {
            if (controller != null) controller.disposePermanently();
            if (stage != null) stage.close();
        }
    }

    @Test
    void hoverAndMouseCyclesInMainShellKeepFinalStateAndProduceNoCssWarnings() throws Exception {
        List<String> warnings = new CopyOnWriteArrayList<>();
        Handler capture = new Handler() {
            @Override public void publish(LogRecord record) {
                String message = record.getMessage();
                if (message != null && message.contains("inspector-") && message.contains("converting")) {
                    warnings.add(message);
                }
            }
            @Override public void flush() { }
            @Override public void close() { }
        };
        Logger log = Logger.getLogger("");
        log.addHandler(capture);
        try {
            for (String theme : List.of("light", "dark")) {
                for (String page : List.of("cpu", "graph")) {
                    Window window = new Window();
                    try {
                        fx(() -> window.open(page, theme));
                        Thread.sleep(650);
                        // Populate after the initial asynchronous run has settled.
                        fx(window::populateTable);
                        for (int cycle = 0; cycle < 2; cycle++) {
                            fx(() -> {
                                window.helper.getHeaderTrigger().pseudoClassStateChanged(HOVER, true);
                                window.root.applyCss();
                                click(window.helper.getHeaderTrigger());
                            });
                            Thread.sleep(400);
                            fx(() -> {
                                window.root.applyCss();
                                window.root.layout();
                                assertTrue(window.helper.isCollapsed());
                                assertEquals(52, window.helper.getScrollPane().getWidth(), 1);
                                assertFalse(treeVisible(window.input), "Hidden controls cannot remain painted in the narrow rail");
                                assertTrue(window.helper.getRestoreIconBox().isVisible());
                                window.helper.getRestoreIconBox().pseudoClassStateChanged(HOVER, true);
                                window.root.applyCss();
                                click(window.helper.getRestoreIconBox().getChildren().get(0));
                            });
                            Thread.sleep(400);
                            fx(() -> {
                                window.root.applyCss();
                                window.root.layout();
                                assertFalse(window.helper.isCollapsed());
                                assertEquals(window.helper.getExpandedWidth(), window.helper.getScrollPane().getWidth(), 1,
                                        "Populated visualization must not squeeze the restored inspector");
                                assertTrue(treeVisible(window.input));
                                assertFalse(window.helper.getRestoreIconBox().isVisible());
                                if (window.cpuPage) assertEquals(2, window.controller.getCpuController().getTableCpu().getItems().size());
                            });
                        }
                    } finally {
                        fx(window::close);
                    }
                }
            }
            assertTrue(warnings.isEmpty(), () -> "Inspector hover CSS warnings: " + warnings);
        } finally {
            log.removeHandler(capture);
        }
    }

    @Test
    void interruptionPreservesCurrentFrameAndClipsInsteadOfSqueezingControls() throws Exception {
        Window window = new Window();
        try {
            fx(() -> window.open("cpu", "light"));
            Thread.sleep(650);
            fx(window::populateTable);
            double[] contentWidth = new double[1];
            fx(() -> {
                contentWidth[0] = window.helper.getInspectorContent().getWidth();
                click(window.helper.getHeaderTrigger());
            });
            Thread.sleep(110);
            fx(() -> {
                window.helper.getHeaderTrigger().pseudoClassStateChanged(HOVER, true);
                window.root.applyCss();
                window.root.layout();
                assertTrue(window.helper.getScrollPane().getWidth() < contentWidth[0]);
                assertEquals(contentWidth[0], window.helper.getInspectorContent().getWidth(), 1,
                        "Fade/clip a stable content surface instead of reflowing controls into 52px");
                double width = window.helper.animatedWidthProperty().get();
                double opacity = window.helper.contentOpacityProperty().get();
                click(window.helper.getHeaderTrigger());
                assertEquals(width, window.helper.animatedWidthProperty().get(), 0.01,
                        "Reversal must continue from the current frame");
                assertEquals(opacity, window.helper.contentOpacityProperty().get(), 0.01);
            });
            Thread.sleep(400);
            fx(() -> {
                assertFalse(window.helper.isCollapsed());
                assertEquals(window.helper.getExpandedWidth(), window.helper.getScrollPane().getWidth(), 1);
                assertTrue(treeVisible(window.input));
            });
        } finally {
            fx(window::close);
        }
    }
}
