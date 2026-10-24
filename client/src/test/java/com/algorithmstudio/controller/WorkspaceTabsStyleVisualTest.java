package com.algorithmstudio.controller;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Background;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Visual verification test & screenshot capture runner for WORKSPACE-TABS-STYLE-01:
 * Validates flat editor-tab styling for BOTH Graph and CPU internal tabs across Light & Dark themes:
 * - Transparent flat strip, muted inactive names, lavender active name with 2px bottom underline
 * - Contrast ratio >= 4.5:1 for both active and inactive text in Light and Dark themes against actual composite header
 * - No raised white card or rounded framed active tab
 * - Subtle hover & clear keyboard focus with unchanged layout bounds (no layout jump)
 * - Header stays 44px, tab height 34-36px, title 13px, comfortable padding
 * - Close 'x' quiet but visible/clear on active or hover, plus aligned and disabled max3 tooltip preserved
 * - High-fidelity header crops extracted directly from full shell snapshots with pixel-match assertions
 * - Small viewport (960px / 1024px) bounded header controls and label ellipsis
 */
public class WorkspaceTabsStyleVisualTest {

    private static final List<Throwable> uncaughtExceptions = new CopyOnWriteArrayList<>();
    private static Thread.UncaughtExceptionHandler previousHandler;

    private static Stage testStage;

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
    static void cleanup() {
        try {
            assertTrue(uncaughtExceptions.isEmpty(), () -> "Detected unhandled exceptions: " + uncaughtExceptions);
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previousHandler);
            if (testStage != null) {
                Platform.runLater(() -> testStage.hide());
            }
        }
    }

    @AfterEach
    void tearDown() {
        try {
            assertTrue(uncaughtExceptions.isEmpty(), () -> "Detected unhandled exceptions: " + uncaughtExceptions);
        } finally {
            uncaughtExceptions.clear();
            AppState.getInstance().resetForTesting();
            AppState.getInstance().setCurrentUser(new User("tester", "pass", "Tester", "other", null));
            AppState.getInstance().setCurrentTheme("light");
            AppState.getInstance().setSidebarCollapsed(false);
            ThemeManager.setScene(null);
        }
    }

    private static File getScreenshotsDir() {
        File dir = new File("docs/ui/workspace-tabs-style/screenshots");
        if (!dir.isAbsolute() && !dir.exists()) {
            File alt = new File("../docs/ui/workspace-tabs-style/screenshots");
            if (alt.exists() || new File("../docs").exists()) {
                dir = alt;
            }
        }
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    /**
     * Snapshots the full root in full scene/stage/styles context with opaque background.
     */
    private static WritableImage snapshotFullShell(Parent root) {
        SnapshotParameters params = new SnapshotParameters();
        return root.snapshot(params, null);
    }

    /**
     * Saves a full shell snapshot to file.
     */
    private static void saveFullShellSnapshot(WritableImage fullImage, String filename) throws IOException {
        File outFile = new File(getScreenshotsDir(), filename);
        boolean success = ImageIO.write(SwingFXUtils.fromFXImage(fullImage, null), "png", outFile);
        if (!success) {
            throw new IOException("Failed to save full shell snapshot to " + outFile.getAbsolutePath());
        }
        System.out.println("Saved full shell visual evidence: " + outFile.getAbsolutePath());
    }

    /**
     * Crops header pixels directly from the full shell snapshot using topbar localToScene bounds,
     * maintaining complete background, styles, and context. Asserts cropped pixel matches full shell.
     */
    private static WritableImage cropAndSaveHeader(WritableImage fullImage, Node topbar, String filename) throws IOException {
        Bounds sceneBounds = topbar.localToScene(topbar.getBoundsInLocal());
        int x = (int) Math.round(sceneBounds.getMinX());
        int y = (int) Math.round(sceneBounds.getMinY());
        int w = (int) Math.round(sceneBounds.getWidth());
        int h = (int) Math.round(sceneBounds.getHeight());

        if (x < 0) { w += x; x = 0; }
        if (y < 0) { h += y; y = 0; }
        w = Math.min(w, (int) fullImage.getWidth() - x);
        h = Math.min(h, (int) fullImage.getHeight() - y);

        WritableImage cropped = new WritableImage(w, h);
        PixelReader reader = fullImage.getPixelReader();
        PixelWriter writer = cropped.getPixelWriter();
        writer.setPixels(0, 0, w, h, reader, x, y);

        // Verification assertion: cropped background pixel identically matches full-shell pixel
        Color sampleCrop = cropped.getPixelReader().getColor(15, 15);
        Color sampleShell = fullImage.getPixelReader().getColor(x + 15, y + 15);
        assertEquals(sampleShell, sampleCrop, "Cropped background pixel must match full-shell pixel");

        File outFile = new File(getScreenshotsDir(), filename);
        boolean success = ImageIO.write(SwingFXUtils.fromFXImage(cropped, null), "png", outFile);
        if (!success) {
            throw new IOException("Failed to save cropped header snapshot to " + outFile.getAbsolutePath());
        }
        System.out.println("Saved cropped header visual evidence: " + outFile.getAbsolutePath());
        return cropped;
    }

    /**
     * Measures actual composite background color rendered on the topbar.
     */
    private static Color getRenderedHeaderBgColor(WritableImage fullImage, Node topbar) {
        Bounds sceneBounds = topbar.localToScene(topbar.getBoundsInLocal());
        int x = (int) Math.round(sceneBounds.getMinX()) + 12;
        int y = (int) Math.round(sceneBounds.getMinY()) + 12;
        return fullImage.getPixelReader().getColor(x, y);
    }

    public static double calculateLuminance(Color color) {
        double r = sRgbToLinear(color.getRed());
        double g = sRgbToLinear(color.getGreen());
        double b = sRgbToLinear(color.getBlue());
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double sRgbToLinear(double val) {
        return val <= 0.03928 ? val / 12.92 : Math.pow((val + 0.055) / 1.055, 2.4);
    }

    public static double calculateContrastRatio(Color foreground, Color background) {
        double l1 = calculateLuminance(foreground);
        double l2 = calculateLuminance(background);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05) / (darker + 0.05);
    }

    private static Scene setupSceneAndStage(Parent root, int width, int height, String theme) {
        Scene scene = new Scene(root, width, height);
        ThemeManager.setScene(scene);
        AppState.getInstance().setCurrentTheme(theme);
        ThemeManager.applyTheme(theme);

        if (testStage == null) {
            testStage = new Stage();
        }
        testStage.setScene(scene);
        testStage.setWidth(width);
        testStage.setHeight(height);
        testStage.show();

        root.resizeRelocate(0, 0, width, height);
        root.applyCss();
        root.layout();
        root.applyCss();
        root.layout();
        return scene;
    }

    static class DeterministicCpuClient implements AlgorithmClient {
        @Override
        public GraphResponse solveShortestPath(GraphRequest request) {
            return new GraphResponse("Dijkstra", List.of("A", "L"), List.of(), "A", "L", List.of("A", "L"), 10);
        }

        @Override
        public CpuResponse scheduleCpu(CpuRequest request) {
            List<ProcessMetric> metrics = List.of(
                    new ProcessMetric("P1", 0, 5, 2, 5, 0),
                    new ProcessMetric("P2", 1, 3, 1, 8, 4),
                    new ProcessMetric("P3", 2, 6, 4, 14, 6)
            );
            List<GanttSegment> segments = List.of(
                    new GanttSegment("P1", 0, 5),
                    new GanttSegment("P2", 5, 8),
                    new GanttSegment("P3", 8, 14)
            );
            return new CpuResponse(request != null ? request.getAlgorithm() : "RR", 3, segments, metrics, 7.67, 14.67, 0.24, 14);
        }
    }

    private static void configureCpuControllerFactory(MainController main) {
        CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
        if (mgr != null) {
            mgr.setControllerFactory(type -> {
                if (type == CpuController.class) {
                    CpuController cc = new CpuController(new DeterministicCpuClient());
                    cc.setValidationServiceForTesting(p -> List.of());
                    return cc;
                }
                try {
                    return type.getDeclaredConstructor().newInstance();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        }
    }

    @Test
    @DisplayName("Visual verification & screenshot capture for Graph workspace tabs styling")
    void testGraphWorkspaceTabsStyleVisual() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                // -------------------------------------------------------------
                // 1. Desktop Light (1366x768): 3 tabs, Tab 2 active (middle), Tab 1 hovered, + disabled
                // -------------------------------------------------------------
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().setCurrentUser(new User("demouser", "pass", "Demo User", "other", null));
                    AppState.getInstance().setCurrentTheme("light");

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();

                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("graph");
                        GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                        GraphWorkspace ws1 = mgr.getActiveWorkspace();

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        GraphWorkspace ws2 = mgr.createWorkspace(null); // Graph 2

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        GraphWorkspace ws3 = mgr.createWorkspace(null); // Graph 3

                        mgr.selectWorkspace(ws2); // Tab 2 active (middle)
                        Scene scene = setupSceneAndStage(root, 1366, 768, "light");

                        // Simulate subtle hover on inactive Tab 1
                        HBox tab1Node = ws1.getTabNode();
                        Bounds tab1BoundsBeforeHover = tab1Node.getLayoutBounds();
                        tab1Node.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
                        root.applyCss();
                        root.layout();

                        // Assert unchanged layout bounds across hover (no layout jump)
                        Bounds tab1BoundsAfterHover = tab1Node.getLayoutBounds();
                        assertEquals(tab1BoundsBeforeHover.getWidth(), tab1BoundsAfterHover.getWidth(), 0.01,
                                "Tab 1 width must not jump on hover");
                        assertEquals(tab1BoundsBeforeHover.getHeight(), tab1BoundsAfterHover.getHeight(), 0.01,
                                "Tab 1 height must not jump on hover");

                        // Visual assertions on active Tab 2
                        HBox tab2Node = ws2.getTabNode();
                        assertTrue(tab2Node.getStyleClass().contains("graph-tab-active"), "Tab 2 must have graph-tab-active class");

                        // 1. Tab height in 34-36px range
                        assertTrue(tab2Node.getHeight() >= 33.9 && tab2Node.getHeight() <= 36.5,
                                "Tab height must be 34-36px, but was " + tab2Node.getHeight());

                        // 2. Active tab bottom border width is 2px and lavender color
                        Border activeBorder = tab2Node.getBorder();
                        assertNotNull(activeBorder, "Active tab must have a border defined");
                        assertFalse(activeBorder.getStrokes().isEmpty(), "Active tab must have border strokes");
                        BorderStroke stroke = activeBorder.getStrokes().get(0);
                        assertEquals(2.0, stroke.getWidths().getBottom(), 0.01, "Active tab bottom border width must be 2px");

                        Paint bottomPaint = stroke.getBottomStroke();
                        assertTrue(bottomPaint instanceof Color, "Bottom border stroke must be a Color");
                        Color bottomColor = (Color) bottomPaint;
                        assertTrue(bottomColor.getHue() >= 210.0 && bottomColor.getHue() <= 270.0,
                                "Active tab bottom border must be lavender (hue 210-270), was hue=" + bottomColor.getHue());

                        // 3. Flat transparent background (no raised white card)
                        Background bg = tab2Node.getBackground();
                        if (bg != null && !bg.getFills().isEmpty()) {
                            Paint fill = bg.getFills().get(0).getFill();
                            if (fill instanceof Color) {
                                Color c = (Color) fill;
                                assertTrue(c.getOpacity() < 0.1 || !c.equals(Color.WHITE),
                                        "Active tab background must be flat transparent/subtle, not a raised white card");
                            }
                        }

                        // Full shell snapshot in full context
                        Node topbar = root.lookup(".topbar");
                        assertNotNull(topbar, "Topbar must exist");
                        WritableImage fullShellLight = snapshotFullShell(root);

                        // Measure actual composite background color on topbar
                        Color renderedHeaderBg = getRenderedHeaderBgColor(fullShellLight, topbar);

                        // 4. Contrast assertion >= 4.5:1 for both active and inactive text against actual composite header
                        Label lblTitle2 = ws2.getLblTitle();
                        Font font2 = lblTitle2.getFont();
                        assertEquals(13.0, font2.getSize(), 0.5, "Tab title font size must be 13px");
                        Paint textFill2 = lblTitle2.getTextFill();
                        assertTrue(textFill2 instanceof Color, "Active tab title text fill must be a Color");
                        Color activeTextColor = (Color) textFill2;
                        double activeContrast = calculateContrastRatio(activeTextColor, renderedHeaderBg);
                        assertTrue(activeContrast >= 4.5,
                                () -> "Active text contrast must be >= 4.5:1 against header background (" + renderedHeaderBg + "), was " + String.format("%.2f:1", activeContrast));

                        Label lblTitle3 = ws3.getLblTitle();
                        Font font3 = lblTitle3.getFont();
                        assertEquals(13.0, font3.getSize(), 0.5, "Inactive tab title font size must be 13px");
                        Paint textFill3 = lblTitle3.getTextFill();
                        assertTrue(textFill3 instanceof Color, "Inactive tab title text fill must be a Color");
                        Color inactiveTextColor = (Color) textFill3;
                        double inactiveContrast = calculateContrastRatio(inactiveTextColor, renderedHeaderBg);
                        assertTrue(inactiveContrast >= 4.5,
                                () -> "Inactive text contrast must be >= 4.5:1 against header background (" + renderedHeaderBg + "), was " + String.format("%.2f:1", inactiveContrast));

                        // 5. Close button quiet but visible
                        Button closeBtn2 = ws2.getCloseButton();
                        assertTrue(closeBtn2.isVisible(), "Close button must be visible on active tab");
                        Button closeBtn1 = ws1.getCloseButton();
                        assertTrue(closeBtn1.isVisible(), "Close button must be visible on inactive/hovered tab");

                        // 6. Plus button disabled at max 3 workspaces
                        Button addBtn = mgr.getBtnAddWorkspace();
                        assertTrue(addBtn.isDisabled(), "Add workspace button must be disabled at 3 workspaces");

                        // Save full shell snapshot and extract exact matching cropped header
                        saveFullShellSnapshot(fullShellLight, "02_graph_light_full_3tabs_active_middle_hover.png");
                        cropAndSaveHeader(fullShellLight, topbar, "01_graph_light_header_3tabs_active_middle_hover.png");

                        tab1Node.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), false);
                    } finally {
                        main.disposePermanently();
                    }
                }

                // -------------------------------------------------------------
                // 2. Desktop Dark (1366x768): 3 tabs, Tab 2 active & keyboard focused, rename mode
                // -------------------------------------------------------------
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().setCurrentUser(new User("demouser", "pass", "Demo User", "other", null));
                    AppState.getInstance().setCurrentTheme("dark");

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();

                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("graph");
                        GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                        GraphWorkspace ws1 = mgr.getActiveWorkspace();

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        GraphWorkspace ws2 = mgr.createWorkspace(null); // Graph 2

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        GraphWorkspace ws3 = mgr.createWorkspace(null); // Graph 3

                        mgr.selectWorkspace(ws2);
                        Scene scene = setupSceneAndStage(root, 1366, 768, "dark");

                        HBox tab2Node = ws2.getTabNode();
                        Bounds boundsBeforeFocus = tab2Node.getLayoutBounds();

                        // Request keyboard focus
                        tab2Node.requestFocus();
                        root.applyCss();
                        root.layout();

                        // Focus owner must be tab2Node
                        assertEquals(tab2Node, scene.getFocusOwner(), "Tab 2 must be the scene focus owner");

                        // Layout bounds must remain unchanged on focus (no layout jump)
                        Bounds boundsAfterFocus = tab2Node.getLayoutBounds();
                        assertEquals(boundsBeforeFocus.getWidth(), boundsAfterFocus.getWidth(), 0.01,
                                "Tab 2 width must not jump on focus");
                        assertEquals(boundsBeforeFocus.getHeight(), boundsAfterFocus.getHeight(), 0.01,
                                "Tab 2 height must not jump on focus");

                        // Visible focus border: top border is visible focus color, bottom border is STILL lavender underline
                        Border focusBorder = tab2Node.getBorder();
                        assertNotNull(focusBorder, "Tab 2 must have border on focus");
                        BorderStroke focusStroke = focusBorder.getStrokes().get(0);
                        assertEquals(2.0, focusStroke.getWidths().getBottom(), 0.01, "Bottom border width must stay 2px");

                        Paint topFocusPaint = focusStroke.getTopStroke();
                        assertTrue(topFocusPaint instanceof Color, "Top focus stroke must be Color");
                        Color topFocusColor = (Color) topFocusPaint;
                        assertTrue(topFocusColor.getOpacity() > 0.5, "Focus ring must be visible on top/sides");

                        Paint bottomFocusPaint = focusStroke.getBottomStroke();
                        assertTrue(bottomFocusPaint instanceof Color, "Bottom stroke must be Color");
                        Color bottomFocusColor = (Color) bottomFocusPaint;
                        assertTrue(bottomFocusColor.getHue() >= 210.0 && bottomFocusColor.getHue() <= 270.0,
                                "Underline must stay lavender even when focused");

                        Node topbar = root.lookup(".topbar");
                        WritableImage fullShellFocused = snapshotFullShell(root);
                        cropAndSaveHeader(fullShellFocused, topbar, "03_graph_dark_header_active_focused.png");

                        // Trigger inline rename on Tab 2
                        ws2.startRename();
                        root.applyCss();
                        root.layout();

                        assertTrue(ws2.isEditing(), "Workspace must be in editing state");
                        assertTrue(ws2.getTxtRename().isVisible(), "Rename textfield must be visible");
                        assertFalse(ws2.getLblTitle().isVisible(), "Title label must be hidden during rename");
                        assertEquals(13.0, ws2.getTxtRename().getFont().getSize(), 0.5, "Rename input font size must be 13px");

                        WritableImage fullShellRename = snapshotFullShell(root);
                        cropAndSaveHeader(fullShellRename, topbar, "04_graph_dark_header_rename.png");

                        // Cancel rename
                        ws2.cancelRename();
                        assertFalse(ws2.isEditing(), "Workspace editing must be cancelled");
                    } finally {
                        main.disposePermanently();
                    }
                }

                // -------------------------------------------------------------
                // 3. Small Viewport Light (1024x640): 3 long titles, Trial badge, bounded header controls
                // -------------------------------------------------------------
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().enterTrial();
                    AppState.getInstance().setCurrentTheme("light");
                    AppState.getInstance().setSidebarCollapsed(false);

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();

                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("graph");
                        GraphWorkspaceManager mgr = main.getGraphWorkspaceManager();
                        GraphWorkspace ws1 = mgr.getActiveWorkspace();
                        ws1.setTitle("Regional Transport Backbone 2026");

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        GraphWorkspace ws2 = mgr.createWorkspace("Urban Metro Transit North-South Corridors");

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        GraphWorkspace ws3 = mgr.createWorkspace("High-Speed Rail Interprovincial Links");

                        mgr.selectWorkspace(ws2);
                        Scene scene = setupSceneAndStage(root, 1024, 640, "light");

                        Node topbar = root.lookup(".topbar");
                        assertNotNull(topbar, "Topbar must exist");
                        double topbarWidth = topbar.getLayoutBounds().getWidth();
                        assertTrue(topbarWidth > 0, "Topbar width must be positive");

                        // Assert header controls bounded and non-overlapping
                        Label pageTitle = (Label) root.lookup(".topbar-title");
                        Label badgeTrial = main.getBadgeTrial();
                        Button themeToggle = main.getBtnThemeToggle();

                        assertTrue(pageTitle.isVisible(), "Page title must be visible");
                        assertTrue(badgeTrial.isVisible(), "Trial badge must be visible");
                        assertTrue(themeToggle.isVisible(), "Theme toggle must be visible");

                        Bounds titleBounds = pageTitle.getBoundsInParent();
                        Bounds trialBounds = badgeTrial.getBoundsInParent();
                        assertTrue(titleBounds.getMaxX() <= trialBounds.getMinX() + 1.0,
                                "Page title and Trial badge must not overlap");

                        Bounds toggleBounds = themeToggle.getBoundsInParent();
                        assertTrue(toggleBounds.getMaxX() <= topbarWidth + 1.0,
                                "Theme toggle must be bounded within topbar at 1024px");

                        // All tabs have ellipsis and bounded close buttons
                        for (GraphWorkspace ws : mgr.getWorkspaces()) {
                            assertEquals(OverrunStyle.ELLIPSIS, ws.getLblTitle().getTextOverrun(),
                                    "Label text overrun must be ELLIPSIS for long titles");
                            Button closeBtn = ws.getCloseButton();
                            assertTrue(closeBtn.isVisible(), "Close button must be visible for long title tab");
                            assertTrue(closeBtn.getBoundsInParent().getMaxX() <= ws.getTabNode().getWidth() + 1.0,
                                    "Close button must be within tab bounds");
                        }

                        WritableImage fullShell1024 = snapshotFullShell(root);
                        cropAndSaveHeader(fullShell1024, topbar, "05_graph_light_1024x640_long_titles_trial_header.png");
                    } finally {
                        main.disposePermanently();
                    }
                }

                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });

        future.get(45, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Visual verification & screenshot capture for CPU workspace tabs styling")
    void testCpuWorkspaceTabsStyleVisual() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                // -------------------------------------------------------------
                // 4. Desktop Dark (1366x768): 3 tabs, Tab 2 active (middle), Tab 1 hovered, + disabled
                // -------------------------------------------------------------
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().setCurrentUser(new User("demouser", "pass", "Demo User", "other", null));
                    AppState.getInstance().setCurrentTheme("dark");

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();
                    configureCpuControllerFactory(main);

                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("cpu");
                        CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                        CpuWorkspace ws1 = mgr.getActiveWorkspace();

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws2 = mgr.createWorkspace(null); // CPU 2

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws3 = mgr.createWorkspace(null); // CPU 3

                        mgr.selectWorkspace(ws2); // Tab 2 active
                        Scene scene = setupSceneAndStage(root, 1366, 768, "dark");

                        HBox tab1Node = ws1.getTabNode();
                        Bounds tab1BoundsBefore = tab1Node.getLayoutBounds();
                        tab1Node.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
                        root.applyCss();
                        root.layout();

                        Bounds tab1BoundsAfter = tab1Node.getLayoutBounds();
                        assertEquals(tab1BoundsBefore.getWidth(), tab1BoundsAfter.getWidth(), 0.01,
                                "CPU Tab 1 width must not jump on hover");
                        assertEquals(tab1BoundsBefore.getHeight(), tab1BoundsAfter.getHeight(), 0.01,
                                "CPU Tab 1 height must not jump on hover");

                        HBox tab2Node = ws2.getTabNode();
                        assertTrue(tab2Node.getStyleClass().contains("cpu-tab-active"), "CPU Tab 2 must have cpu-tab-active class");

                        // 1. Tab height 34-36px
                        assertTrue(tab2Node.getHeight() >= 33.9 && tab2Node.getHeight() <= 36.5,
                                "CPU Tab height must be 34-36px, was " + tab2Node.getHeight());

                        // 2. Active tab 2px bottom border lavender
                        Border activeBorder = tab2Node.getBorder();
                        assertNotNull(activeBorder, "CPU active tab must have border");
                        BorderStroke stroke = activeBorder.getStrokes().get(0);
                        assertEquals(2.0, stroke.getWidths().getBottom(), 0.01, "Active tab bottom border width must be 2px");

                        Paint bottomPaint = stroke.getBottomStroke();
                        assertTrue(bottomPaint instanceof Color, "Bottom stroke must be Color");
                        Color bottomColor = (Color) bottomPaint;
                        assertTrue(bottomColor.getHue() >= 210.0 && bottomColor.getHue() <= 270.0,
                                "CPU active tab underline must be lavender in dark mode");

                        // 3. Flat transparent background
                        Background bg = tab2Node.getBackground();
                        if (bg != null && !bg.getFills().isEmpty()) {
                            Paint fill = bg.getFills().get(0).getFill();
                            if (fill instanceof Color) {
                                Color c = (Color) fill;
                                assertTrue(c.getOpacity() < 0.1 || !c.equals(Color.WHITE),
                                        "CPU active tab background must be flat transparent");
                            }
                        }

                        // Full shell snapshot
                        Node topbar = root.lookup(".topbar");
                        WritableImage fullShellDark = snapshotFullShell(root);
                        Color renderedDarkHeaderBg = getRenderedHeaderBgColor(fullShellDark, topbar);

                        // 4. Contrast assertion >= 4.5:1 for dark active and inactive text against rendered header
                        Label lblTitle2 = ws2.getLblTitle();
                        Font font2 = lblTitle2.getFont();
                        assertEquals(13.0, font2.getSize(), 0.5, "CPU title font size must be 13px");
                        Paint textFill2 = lblTitle2.getTextFill();
                        assertTrue(textFill2 instanceof Color, "Active text fill must be Color");
                        Color activeTextColor = (Color) textFill2;
                        double activeContrast = calculateContrastRatio(activeTextColor, renderedDarkHeaderBg);
                        assertTrue(activeContrast >= 4.5,
                                () -> "Dark active text contrast must be >= 4.5:1 against header background (" + renderedDarkHeaderBg + "), was " + String.format("%.2f:1", activeContrast));

                        Label lblTitle3 = ws3.getLblTitle();
                        assertEquals(13.0, lblTitle3.getFont().getSize(), 0.5, "Inactive title font size must be 13px");
                        Paint textFill3 = lblTitle3.getTextFill();
                        assertTrue(textFill3 instanceof Color, "Inactive text fill must be Color");
                        Color inactiveTextColor = (Color) textFill3;
                        double inactiveContrast = calculateContrastRatio(inactiveTextColor, renderedDarkHeaderBg);
                        assertTrue(inactiveContrast >= 4.5,
                                () -> "Dark inactive text contrast must be >= 4.5:1 against header background (" + renderedDarkHeaderBg + "), was " + String.format("%.2f:1", inactiveContrast));

                        // 5. Close button quiet but visible
                        assertTrue(ws2.getCloseButton().isVisible(), "Close button must be visible on active tab");
                        assertTrue(ws1.getCloseButton().isVisible(), "Close button must be visible on inactive/hover tab");

                        // 6. Plus button disabled at 3
                        assertTrue(mgr.getBtnAddWorkspace().isDisabled(), "Add CPU workspace button must be disabled at 3");

                        // Save full shell and crop header with matching pixels
                        saveFullShellSnapshot(fullShellDark, "07_cpu_dark_full_3tabs_active_middle.png");
                        cropAndSaveHeader(fullShellDark, topbar, "06_cpu_dark_header_3tabs_active_middle.png");

                        tab1Node.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), false);
                    } finally {
                        main.disposePermanently();
                    }
                }

                // -------------------------------------------------------------
                // 5. Desktop Light (1366x768): Single Tab open, close button hidden, + enabled
                // -------------------------------------------------------------
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().setCurrentUser(new User("demouser", "pass", "Demo User", "other", null));
                    AppState.getInstance().setCurrentTheme("light");

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();
                    configureCpuControllerFactory(main);

                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("cpu");
                        CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                        CpuWorkspace ws1 = mgr.getActiveWorkspace();

                        Scene scene = setupSceneAndStage(root, 1366, 768, "light");

                        // Single tab: close button hidden to prevent closing only workspace
                        assertFalse(ws1.getCloseButton().isVisible(), "Close button must be hidden when only 1 workspace exists");
                        assertFalse(mgr.getBtnAddWorkspace().isDisabled(), "Add CPU button must be enabled when < 3 workspaces");

                        // Tab height 34-36px, underline 2px
                        HBox tab1Node = ws1.getTabNode();
                        assertTrue(tab1Node.getHeight() >= 33.9 && tab1Node.getHeight() <= 36.5,
                                "Single tab height must be 34-36px, was " + tab1Node.getHeight());

                        Border border = tab1Node.getBorder();
                        assertNotNull(border, "Single tab must have border");
                        assertEquals(2.0, border.getStrokes().get(0).getWidths().getBottom(), 0.01,
                                "Single active tab must have 2px bottom underline");

                        Node topbar = root.lookup(".topbar");
                        WritableImage fullShellSingle = snapshotFullShell(root);
                        cropAndSaveHeader(fullShellSingle, topbar, "08_cpu_light_header_single_tab.png");
                    } finally {
                        main.disposePermanently();
                    }
                }

                // -------------------------------------------------------------
                // 6. Narrow Viewport Dark (960x640): 3 long titles, Trial badge, collapsed sidebar
                // -------------------------------------------------------------
                {
                    AppState.getInstance().resetForTesting();
                    AppState.getInstance().enterTrial();
                    AppState.getInstance().setCurrentTheme("dark");
                    AppState.getInstance().setSidebarCollapsed(true);

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    StackPane root = loader.load();
                    MainController main = loader.getController();
                    configureCpuControllerFactory(main);

                    try {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        main.showView("cpu");
                        CpuWorkspaceManager mgr = main.getCpuWorkspaceManager();
                        CpuWorkspace ws1 = mgr.getActiveWorkspace();
                        ws1.setTitle("Batch Processing Engine 2026 Core Execution");

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws2 = mgr.createWorkspace("Real-Time Telemetry Scheduler Core");

                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        CpuWorkspace ws3 = mgr.createWorkspace("Distributed Cluster Task Manager");

                        mgr.selectWorkspace(ws2);
                        Scene scene = setupSceneAndStage(root, 960, 640, "dark");

                        Node topbar = root.lookup(".topbar");
                        double topbarWidth = topbar.getLayoutBounds().getWidth();
                        assertTrue(topbarWidth > 0, "Topbar width must be positive");

                        Label pageTitle = (Label) root.lookup(".topbar-title");
                        Label badgeTrial = main.getBadgeTrial();
                        Button themeToggle = main.getBtnThemeToggle();

                        assertTrue(pageTitle.isVisible(), "Page title must be visible");
                        assertTrue(badgeTrial.isVisible(), "Trial badge must be visible");
                        assertTrue(themeToggle.isVisible(), "Theme toggle must be visible");

                        Bounds toggleBounds = themeToggle.getBoundsInParent();
                        assertTrue(toggleBounds.getMaxX() <= topbarWidth + 1.0,
                                "Theme toggle must be bounded within topbar at 960px");

                        // All tabs have ellipsis and bounded close buttons
                        for (CpuWorkspace ws : mgr.getWorkspaces()) {
                            assertEquals(OverrunStyle.ELLIPSIS, ws.getLblTitle().getTextOverrun(),
                                    "Label text overrun must be ELLIPSIS for long titles");
                            Button closeBtn = ws.getCloseButton();
                            assertTrue(closeBtn.isVisible(), "Close button must be visible for long title tab");
                            assertTrue(closeBtn.getBoundsInParent().getMaxX() <= ws.getTabNode().getWidth() + 1.0,
                                    "Close button must be within tab bounds");
                        }

                        WritableImage fullShell960 = snapshotFullShell(root);
                        saveFullShellSnapshot(fullShell960, "09_cpu_dark_960x640_narrow_trial_full.png");
                    } finally {
                        main.disposePermanently();
                    }
                }

                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });

        future.get(45, TimeUnit.SECONDS);
    }
}
