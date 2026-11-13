package com.algorithmstudio.component;

import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.controller.GraphController;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class InspectorCollapseRegressionTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException ignored) {
            try {
                Platform.runLater(() -> Platform.setImplicitExit(false));
            } catch (Exception ignored2) {}
        }
    }

    @FunctionalInterface
    interface FxRunnable {
        void run() throws Exception;
    }

    private void runFx(FxRunnable runnable) throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                runnable.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(15, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("InspectorCollapseHelper: CPU inspector collapses to 52px, hides lower controls, and expands to fill right visualization")
    void testCpuInspectorCollapseExpand() throws Exception {
        runFx(() -> {
            ScrollPane scrollPane = new ScrollPane();
            VBox inspectorContent = new VBox();
            scrollPane.setContent(inspectorContent);

            HBox header = new HBox();
            StackPane icon = new StackPane();
            Label title = new Label("Thuật toán");
            header.getChildren().addAll(icon, title);

            VBox section1 = new VBox(new Label("FCFS"), new TextField("P1"));
            VBox section2 = new VBox(new Label("Quantum"), new TextField("3"));
            inspectorContent.getChildren().addAll(header, section1, section2);

            VBox rightVis = new VBox(new Label("Gantt Chart & Metrics"));
            HBox.setHgrow(rightVis, Priority.ALWAYS);

            HBox splitPane = new HBox(scrollPane, rightVis);
            Scene scene = new Scene(splitPane, 1000, 600);
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            InspectorCollapseHelper helper = new InspectorCollapseHelper(
                    scrollPane,
                    inspectorContent,
                    header,
                    title,
                    icon,
                    List.of(section1, section2),
                    300.0,
                    52.0
            );

            splitPane.applyCss();
            splitPane.layout();

            // 1. Initial Expanded State
            assertFalse(helper.isCollapsed(), "Initial inspector state must be expanded");
            assertEquals(300.0, scrollPane.getWidth(), 1.0, "Inspector initial width should be 300px");
            assertTrue(section1.isVisible(), "Section 1 must be visible when expanded");
            assertTrue(section2.isVisible(), "Section 2 must be visible when expanded");
            assertTrue(title.isVisible(), "Title must be visible when expanded");

            // 2. Collapse Trigger (immediate)
            helper.setCollapsed(true, false);
            splitPane.applyCss();
            splitPane.layout();

            assertTrue(helper.isCollapsed(), "Helper must report collapsed=true");
            assertEquals(52.0, scrollPane.getWidth(), 1.0, "Inspector must collapse to exactly 52px");
            assertFalse(section1.isVisible(), "Section 1 must be hidden when collapsed");
            assertFalse(section1.isManaged(), "Section 1 must be unmanaged when collapsed");
            assertFalse(section2.isVisible(), "Section 2 must be hidden when collapsed");
            assertFalse(title.isVisible(), "Title must be hidden when collapsed");
            assertFalse(title.isManaged(), "Title must be unmanaged so it does not inflate header minWidth");

            // 3. Expand Trigger (immediate)
            helper.setCollapsed(false, false);
            splitPane.applyCss();
            splitPane.layout();

            assertFalse(helper.isCollapsed(), "Helper must report collapsed=false");
            assertEquals(300.0, scrollPane.getWidth(), 1.0, "Inspector must restore to 300px");
            assertTrue(section1.isVisible(), "Section 1 must be visible again");
            assertTrue(section1.isManaged(), "Section 1 must be managed again");
            assertTrue(section2.isVisible(), "Section 2 must be visible again");
            assertTrue(title.isVisible(), "Title must be visible again");
            assertTrue(title.isManaged(), "Title must be managed again");

            helper.dispose();
            stage.close();
        });
    }

    @Test
    @DisplayName("InspectorCollapseHelper: Keyboard accessibility and trigger toggle via Space / Enter")
    void testGraphInspectorKeyboardAccessibilityAndRestore() throws Exception {
        runFx(() -> {
            ScrollPane scrollPane = new ScrollPane();
            VBox inspectorContent = new VBox();
            scrollPane.setContent(inspectorContent);

            HBox header = new HBox();
            StackPane icon = new StackPane();
            Label title = new Label("Cấu hình phân tích");
            header.getChildren().addAll(icon, title);

            VBox sectionParams = new VBox(new Label("Nguồn"), new TextField("A"));
            inspectorContent.getChildren().addAll(header, sectionParams);

            HBox splitPane = new HBox(scrollPane);
            Scene scene = new Scene(splitPane, 800, 500);
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            InspectorCollapseHelper helper = new InspectorCollapseHelper(
                    scrollPane,
                    inspectorContent,
                    header,
                    title,
                    icon,
                    List.of(sectionParams),
                    280.0,
                    52.0
            );

            splitPane.applyCss();
            splitPane.layout();

            // Accessibility properties
            assertTrue(header.isFocusTraversable(), "Header must be focusTraversable");
            assertNotNull(header.getAccessibleText(), "Header must have accessibleText");

            // Simulate keyboard ENTER on header
            KeyEvent enterEvent = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
            header.fireEvent(enterEvent);
            splitPane.applyCss();
            splitPane.layout();

            assertTrue(helper.isCollapsed(), "Pressing ENTER on header must collapse the inspector");

            // Simulate keyboard SPACE on header
            KeyEvent spaceEvent = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SPACE, false, false, false, false);
            header.fireEvent(spaceEvent);
            splitPane.applyCss();
            splitPane.layout();

            assertFalse(helper.isCollapsed(), "Pressing SPACE on header must expand the inspector");

            helper.dispose();
            stage.close();
        });
    }

    @Test
    @DisplayName("Scroll Reset and Restoration: Scroll position is saved on collapse and restored on expand")
    void testScrollResetAndRestore() throws Exception {
        runFx(() -> {
            ScrollPane scrollPane = new ScrollPane();
            VBox content = new VBox();
            for (int i = 0; i < 40; i++) {
                content.getChildren().add(new Label("Config Item " + i));
            }
            scrollPane.setContent(content);

            HBox header = new HBox(new Label("Header"));
            content.getChildren().add(0, header);

            HBox root = new HBox(scrollPane);
            Scene scene = new Scene(root, 600, 300);
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            InspectorCollapseHelper helper = new InspectorCollapseHelper(
                    scrollPane, content, header, null, null, null, 300.0, 52.0
            );

            root.applyCss();
            root.layout();

            // Scroll down
            scrollPane.setVvalue(0.85);
            assertEquals(0.85, scrollPane.getVvalue(), 0.05);

            // Collapse: resets scroll to 0.0 to prevent empty header
            helper.setCollapsed(true, false);
            assertEquals(0.0, scrollPane.getVvalue(), 0.001,
                    "Collapsed inspector must reset vvalue to 0 to show single restore icon at top");

            // Expand: original scroll position is restored
            helper.setCollapsed(false, false);
            assertEquals(0.85, scrollPane.getVvalue(), 0.05,
                    "Expanded inspector must restore previous user scroll position");

            helper.dispose();
            stage.close();
        });
    }

    @Test
    @DisplayName("Rapid Repeated Toggles and Intermediate State: Reverses cleanly without animation stacking")
    void testRapidRepeatedTogglesAndIntermediateState() throws Exception {
        runFx(() -> {
            ScrollPane scrollPane = new ScrollPane();
            VBox content = new VBox();
            HBox header = new HBox(new Label("Title"));
            content.getChildren().add(header);
            scrollPane.setContent(content);

            HBox root = new HBox(scrollPane);
            Scene scene = new Scene(root, 600, 400);

            InspectorCollapseHelper helper = new InspectorCollapseHelper(
                    scrollPane, content, header, null, null, null, 300.0, 52.0
            );

            // 1. Immediate toggles
            helper.setCollapsed(true, false);
            assertTrue(helper.isCollapsed());
            assertEquals(52.0, helper.animatedWidthProperty().get(), 0.5);

            helper.setCollapsed(false, false);
            assertFalse(helper.isCollapsed());
            assertEquals(300.0, helper.animatedWidthProperty().get(), 0.5);

            // 2. Animated toggles with rapid interruption
            helper.setCollapsed(true, true);
            assertTrue(helper.isCollapsed());

            // Immediate reversal from mid-animation
            helper.setCollapsed(false, true);
            assertFalse(helper.isCollapsed());

            // Final state check
            helper.setCollapsed(true, false);
            assertTrue(helper.isCollapsed());

            helper.dispose();
        });
    }

    @Test
    @DisplayName("Workspace Independence: Multiple inspectors maintain independent state without leaking across tabs")
    void testWorkspaceIndependence() throws Exception {
        runFx(() -> {
            // Workspace A
            ScrollPane scrollA = new ScrollPane();
            VBox contentA = new VBox();
            HBox headerA = new HBox(new Label("Workspace A"));
            TextField fieldA = new TextField("Process A1");
            contentA.getChildren().addAll(headerA, fieldA);
            scrollA.setContent(contentA);
            InspectorCollapseHelper helperA = new InspectorCollapseHelper(
                    scrollA, contentA, headerA, null, null, List.of(fieldA), 300.0, 52.0
            );

            // Workspace B
            ScrollPane scrollB = new ScrollPane();
            VBox contentB = new VBox();
            HBox headerB = new HBox(new Label("Workspace B"));
            TextField fieldB = new TextField("Process B1");
            contentB.getChildren().addAll(headerB, fieldB);
            scrollB.setContent(contentB);
            InspectorCollapseHelper helperB = new InspectorCollapseHelper(
                    scrollB, contentB, headerB, null, null, List.of(fieldB), 300.0, 52.0
            );

            HBox split = new HBox(scrollA, scrollB);
            Scene s = new Scene(split, 800, 400);
            split.applyCss();
            split.layout();

            // Collapse Workspace A only
            helperA.setCollapsed(true, false);
            split.applyCss();
            split.layout();

            assertTrue(helperA.isCollapsed(), "Workspace A should be collapsed");
            assertFalse(helperB.isCollapsed(), "Workspace B must remain expanded");
            assertEquals(52.0, scrollA.getWidth(), 1.0);
            assertEquals(300.0, scrollB.getWidth(), 1.0);

            // Verify data preservation
            assertEquals("Process A1", fieldA.getText());
            assertEquals("Process B1", fieldB.getText());

            helperA.dispose();
            helperB.dispose();
        });
    }

    @Test
    @DisplayName("REQUIRED FIX 1: cpu.fxml loaded with ThemeManager verifies restore icon scene bounds within 52px column and toggle")
    void testCpuFxmlActualThemedLayoutAndBounds() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu.fxml"));
            Parent root = loader.load();
            CpuController controller = loader.getController();

            Scene scene = new Scene(root, 1200, 760);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");

            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            root.applyCss();
            root.layout();

            InspectorCollapseHelper helper = controller.getCollapseHelper();
            assertNotNull(helper, "CpuController must have initialized collapseHelper");
            ScrollPane scrollPane = helper.getScrollPane();
            assertNotNull(scrollPane, "scrollPane must not be null");

            double initialWidth = scrollPane.getWidth();
            assertEquals(300.0, initialWidth, 2.0, "CPU inspector initial expanded width must be 300px");

            double expandedHeight = scrollPane.getHeight();

            // Collapse inspector
            helper.setCollapsed(true, false);
            root.applyCss();
            root.layout();

            assertTrue(helper.isCollapsed(), "Helper must report collapsed state");
            assertEquals(52.0, scrollPane.getWidth(), 1.0, "Collapsed scrollPane must have width 52px");
            assertEquals(54, scrollPane.getHeight(), 1, "Collapsed inspector must fit just the restore button");

            StackPane restoreIcon = helper.getRestoreIconBox();
            assertNotNull(restoreIcon, "restoreIconBox must exist");
            assertTrue(restoreIcon.isVisible(), "restoreIconBox must be visible when collapsed");
            assertEquals(1.0, restoreIcon.getOpacity(), 0.05, "restoreIconBox must have full opacity when collapsed");

            Bounds iconBounds = restoreIcon.localToScene(restoreIcon.getBoundsInLocal());
            Bounds scrollBounds = scrollPane.localToScene(scrollPane.getBoundsInLocal());
            assertTrue(iconBounds.getMaxY() <= scrollBounds.getMaxY() + 1, "Restore icon must remain fully visible");

            assertTrue(iconBounds.getWidth() > 0 && iconBounds.getHeight() > 0, "Restore icon must have non-zero dimensions");
            assertTrue(iconBounds.getMinX() >= scrollBounds.getMinX() - 1.0,
                    "Restore icon minX (" + iconBounds.getMinX() + ") must be within inspector scroll minX (" + scrollBounds.getMinX() + ")");
            assertTrue(iconBounds.getMaxX() <= scrollBounds.getMaxX() + 1.0,
                    "Restore icon maxX (" + iconBounds.getMaxX() + ") must be within inspector scroll maxX (" + scrollBounds.getMaxX() + ")");
            assertTrue(iconBounds.getMinY() >= scrollBounds.getMinY() - 1.0,
                    "Restore icon minY must be within inspector viewport");

            // Restore inspector without animation for synchronous layout verification
            Label titleLbl = (Label) root.lookup("#lblCpuInspectorTitle");
            double initialTitleWidth = titleLbl.getWidth();

            helper.setCollapsed(false, false);
            root.applyCss();
            root.layout();

            assertFalse(helper.isCollapsed(), "Restoring must expand inspector");
            assertEquals(expandedHeight, scrollPane.getHeight(), 1, "Expansion restores full inspector height");
            assertEquals(300.0, scrollPane.getWidth(), 2.0, "Restored inspector width must be 300px");

            // Verify header constraints restored and title width not truncated
            assertEquals(-1.0, helper.getHeaderTrigger().getMaxWidth(), 0.001, "Header maxWidth must be restored to USE_COMPUTED_SIZE");
            assertTrue(titleLbl.getWidth() >= initialTitleWidth - 1.0,
                    "Title width (" + titleLbl.getWidth() + ") must be >= initial (" + initialTitleWidth + ") without truncation");

            // Direct keyboard trigger on header
            KeyEvent enterKey = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
            helper.getHeaderTrigger().fireEvent(enterKey);
            root.applyCss();
            root.layout();
            assertTrue(helper.isCollapsed(), "Pressing ENTER on header must re-collapse inspector");

            // Clicking header after restore still collapses
            helper.setCollapsed(false, false);
            root.applyCss();
            root.layout();
            assertFalse(helper.isCollapsed());
            helper.getHeaderTrigger().fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, false, false, false, null));
            root.applyCss();
            root.layout();
            assertTrue(helper.isCollapsed(), "Clicking header after restore must collapse inspector");

            controller.dispose();
            stage.close();
        });
    }

    @Test
    @DisplayName("REQUIRED FIX 1: graph.fxml loaded with ThemeManager verifies restore icon scene bounds within 52px column and toggle")
    void testGraphFxmlActualThemedLayoutAndBounds() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
            Parent root = loader.load();
            GraphController controller = loader.getController();

            Scene scene = new Scene(root, 1200, 760);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");

            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            root.applyCss();
            root.layout();

            InspectorCollapseHelper helper = controller.getCollapseHelper();
            assertNotNull(helper, "GraphController must have initialized collapseHelper");
            ScrollPane scrollPane = helper.getScrollPane();

            assertEquals(280.0, scrollPane.getWidth(), 2.0, "Graph inspector initial width must be 280px");

            double expandedHeight = scrollPane.getHeight();

            // Collapse inspector
            helper.setCollapsed(true, false);
            root.applyCss();
            root.layout();

            assertTrue(helper.isCollapsed());
            assertEquals(52.0, scrollPane.getWidth(), 1.0, "Collapsed scrollPane must have width 52px");
            assertEquals(54, scrollPane.getHeight(), 1, "Collapsed inspector must fit just the restore button");

            StackPane restoreIcon = helper.getRestoreIconBox();
            assertNotNull(restoreIcon);
            assertTrue(restoreIcon.isVisible());

            Bounds iconBounds = restoreIcon.localToScene(restoreIcon.getBoundsInLocal());
            Bounds scrollBounds = scrollPane.localToScene(scrollPane.getBoundsInLocal());
            assertTrue(iconBounds.getMaxY() <= scrollBounds.getMaxY() + 1, "Restore icon must remain fully visible");

            assertTrue(iconBounds.getWidth() > 0 && iconBounds.getHeight() > 0);
            assertTrue(iconBounds.getMinX() >= scrollBounds.getMinX() - 1.0,
                    "Graph restore icon minX (" + iconBounds.getMinX() + ") must be within inspector scroll minX (" + scrollBounds.getMinX() + ")");
            assertTrue(iconBounds.getMaxX() <= scrollBounds.getMaxX() + 1.0,
                    "Graph restore icon maxX (" + iconBounds.getMaxX() + ") must be within inspector scroll maxX (" + scrollBounds.getMaxX() + ")");

            // Restore inspector without animation for synchronous layout verification
            Label graphTitleLbl = (Label) root.lookup("#lblGraphInspectorTitle");
            double initialGraphTitleWidth = graphTitleLbl.getWidth();

            helper.setCollapsed(false, false);
            root.applyCss();
            root.layout();

            assertFalse(helper.isCollapsed(), "Restoring must expand inspector");
            assertEquals(expandedHeight, scrollPane.getHeight(), 1, "Expansion restores full inspector height");
            assertEquals(280.0, scrollPane.getWidth(), 2.0);

            // Verify header constraints restored and title width not truncated
            assertEquals(-1.0, helper.getHeaderTrigger().getMaxWidth(), 0.001, "Header maxWidth must be restored to USE_COMPUTED_SIZE");
            assertTrue(graphTitleLbl.getWidth() >= initialGraphTitleWidth - 1.0,
                    "Graph title width (" + graphTitleLbl.getWidth() + ") must be >= initial (" + initialGraphTitleWidth + ") without truncation");

            // Clicking header after restore still collapses
            helper.getHeaderTrigger().fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, false, false, false, null));
            root.applyCss();
            root.layout();
            assertTrue(helper.isCollapsed(), "Clicking graph header after restore must collapse inspector");

            controller.dispose();
            stage.close();
        });
    }

    @Test
    @DisplayName("REQUIRED FIX 1: Actual running animation off FX thread with intermediate width check and reversal")
    void testActualRunningAnimationOffFxThread() throws Exception {
        Stage[] stageHolder = new Stage[1];
        CpuController[] controllerHolder = new CpuController[1];
        InspectorCollapseHelper[] helperHolder = new InspectorCollapseHelper[1];

        // 1. Setup on FX Thread
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu.fxml"));
            Parent root = loader.load();
            CpuController controller = loader.getController();
            controllerHolder[0] = controller;

            Scene scene = new Scene(root, 1200, 760);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");

            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();
            stageHolder[0] = stage;

            root.applyCss();
            root.layout();

            helperHolder[0] = controller.getCollapseHelper();
            assertNotNull(helperHolder[0]);
        });

        // 2. Allow stage show and initial layout pulses to settle (matches OwnerAnimationCheck)
        Thread.sleep(600);

        // 3. Start animated collapse (250ms duration)
        runFx(() -> {
            assertEquals(300.0, helperHolder[0].getScrollPane().getWidth(), 2.0);
            helperHolder[0].setCollapsed(true);
        });

        // 4. Wait 120ms off FX thread while animation is mid-flight (matches OwnerAnimationCheck line 19)
        Thread.sleep(120);

        // 5. Inspect intermediate width on FX thread
        runFx(() -> {
            double intermediateW = helperHolder[0].animatedWidthProperty().get();
            assertTrue(intermediateW > 52.0 && intermediateW < 300.0,
                    "Intermediate animated width during transition must be between 52 and 300, was: " + intermediateW);

            // Trigger mid-flight reversal back to expanded (matches OwnerAnimationCheck line 21)
            helperHolder[0].setCollapsed(false);
        });

        // 6. Wait 400ms off FX thread for reversal animation to complete (matches OwnerAnimationCheck line 21)
        Thread.sleep(400);

        // 7. Verify restored state on FX thread
        runFx(() -> {
            assertFalse(helperHolder[0].isCollapsed(), "Helper must be expanded after reversal");
            assertEquals(300.0, helperHolder[0].getScrollPane().getWidth(), 2.0, "Width must be fully restored to 300px");

            Label cpuTitle = (Label) helperHolder[0].getScrollPane().lookup("#lblCpuInspectorTitle");
            assertNotNull(cpuTitle);
            assertTrue(cpuTitle.getWidth() >= cpuTitle.prefWidth(-1) - 2.0,
                    "Animated reversal must restore full title width without truncation, was: " + cpuTitle.getWidth());
            assertEquals(-1.0, helperHolder[0].getHeaderTrigger().getMaxWidth(), 0.001,
                    "Header maxWidth must be restored after animated expansion");

            controllerHolder[0].dispose();
            stageHolder[0].close();
        });
    }
}
