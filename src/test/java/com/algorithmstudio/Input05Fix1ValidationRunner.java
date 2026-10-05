package com.algorithmstudio;

import com.algorithmstudio.controller.*;
import com.algorithmstudio.util.*;
import javafx.application.*;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.embed.swing.SwingFXUtils;
import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Focused QA Runner for INPUT-05-FIX1 (Loop 2 Hardened Verification):
 * Verifies equal actual visual widths, heights 36-38px, tab bounds inside TabPane header area,
 * 8px background fill gap, zero tabs-menu overflow dropdown in BOTH Light and Dark themes,
 * RIGHT arrow and Ctrl+Tab selection changes, fileInfo visibility, conversion label, format tooltip syntax,
 * and generates screenshot evidence after resize settles.
 */
public final class Input05Fix1ValidationRunner extends Application {
    private Scene scene;
    private MainController main;
    private Stage stage;
    private int checks;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        new Thread(() -> {
            try {
                suite();
                System.out.println("INPUT_05_FIX1_PASS checks=" + checks);
                Platform.runLater(stage::close);
                System.exit(0);
            } catch (Throwable e) {
                e.printStackTrace();
                System.exit(1);
            }
        }).start();
    }

    private void suite() throws Exception {
        // Step 1: Initialize main UI
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(), 1366, 768);
                main = loader.getController();
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");
                stage.setScene(scene);
                stage.show();
                main.showView("graph");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pause();

        // Step 2: Open Graph Modal & Test Geometry Across Viewports (1366, 1440, 1920, 940, 960x600) in LIGHT theme
        fx(() -> button("btnAdvancedGraph").fire());
        pause();

        int[][] viewports = new int[][]{
            {1366, 768},
            {1440, 900},
            {1920, 1080},
            {940, 640},
            {960, 600}
        };

        for (int[] vp : viewports) {
            final int w = vp[0], h = vp[1];
            fx(() -> setExactSceneViewport(w, h));
            settleLayout();

            fx(() -> verifyTabGeometry("light", w, h));

            if (w == 1366 && h == 768) {
                screenshot("input05-fix1", "input05_fix1_graph_light_1366x768");
            } else if (w == 940 && h == 640) {
                screenshot("input05-fix1", "input05_fix1_graph_light_940x640");
            } else if (w == 960 && h == 600) {
                screenshot("input05-fix1", "input05_fix1_graph_light_960x600");
            } else if (w == 1920 && h == 1080) {
                screenshot("input05-fix1", "input05_fix1_graph_light_1920x1080");
            }
        }

        // Step 3: Run Actual Geometry Checks in DARK Theme (not merely screenshots)
        for (int[] vp : new int[][]{{1440, 900}, {940, 640}}) {
            final int w = vp[0], h = vp[1];
            fx(() -> {
                ThemeManager.applyTheme("dark");
                setExactSceneViewport(w, h);
            });
            settleLayout();

            fx(() -> verifyTabGeometry("dark", w, h));

            if (w == 1440 && h == 900) {
                screenshot("input05-fix1", "input05_fix1_graph_dark_1440x900");
            }
        }

        // Restore Light Theme for remaining tests
        fx(() -> ThemeManager.applyTheme("light"));
        pause();

        // Step 4: Test Conversion Label & Format Tooltip Details
        fx(() -> {
            SharedInputModalController shell = main.getSharedInputModalController();
            Label lblConversion = (Label) scene.lookup("#lblConversionInfo");
            require(lblConversion != null, "Conversion info label exists in Normalization tab");
            require(lblConversion.getText().contains("→ JSON"), "Conversion info label displays format transition");

            ComboBox<String> cmbFormat = shell.getFormatControl();
            require(cmbFormat.getTooltip() != null, "Format selector tooltip exists");
            String tooltipText = cmbFormat.getTooltip().getText();
            require(tooltipText.contains("Trọng số"), "Tooltip contains Graph help");
            require(tooltipText.contains("<graph><nodes>"), "Tooltip preserves full XML syntax");
        });

        // Step 5: Test Keyboard Navigation (RIGHT Arrow and Ctrl+Tab Selection Changes)
        fx(() -> {
            TabPane tabPane = (TabPane) scene.lookup("#tabPaneWorkspace");
            tabPane.getSelectionModel().select(0);
            tabPane.requestFocus();
            require(tabPane.getSelectionModel().getSelectedIndex() == 0, "Tab 0 initially selected");

            // Fire RIGHT arrow key -> assert selection changes to index 1 (Chuẩn hóa)
            KeyEvent rightArrow = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.RIGHT, false, false, false, false);
            tabPane.fireEvent(rightArrow);
            require(tabPane.getSelectionModel().getSelectedIndex() == 1, "Selection is index 1 (Chuẩn hóa) after RIGHT arrow navigation");

            // Fire Ctrl+Tab key combination -> assert selection changes to index 2 (Kiểm tra)
            KeyEvent ctrlTab = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, true, false, false);
            tabPane.fireEvent(ctrlTab);
            require(tabPane.getSelectionModel().getSelectedIndex() == 2, "Selection is index 2 (Kiểm tra) after Ctrl+Tab navigation");
        });
        pause();

        // Step 6: Test File Info Visibility (Default hidden -> File loaded visible -> Clear/Sample hidden)
        fx(() -> {
            SharedInputModalController shell = main.getSharedInputModalController();
            Label fileInfo = findFileInfoLabel(shell.getConfigSlot());
            require(fileInfo != null, "FileInfo label element exists");
            require(!fileInfo.isVisible() && !fileInfo.isManaged(), "FileInfo label hidden by default");
        });

        Path tempFile = Path.of("target", "test_input05_fix1.json");
        Files.writeString(tempFile, "{\"nodes\":[\"A\",\"B\"],\"edges\":[[\"A\",\"B\",1]]}");
        try {
            fx(() -> {
                SharedInputModalController shell = main.getSharedInputModalController();
                GraphInputModalController graphCtrl = new GraphInputModalController(
                    shell, "{\"nodes\":[\"A\"]}", "{\"nodes\":[\"A\"]}", "Dijkstra", "Undirected", "A", "B", (r, run) -> {}
                );
                require(graphCtrl.loadFile(tempFile.toFile()), "File loads successfully");
                Label fileInfo = findFileInfoLabel(shell.getConfigSlot());
                require(fileInfo.isVisible() && fileInfo.isManaged(), "FileInfo label visible when file is loaded");
                require(fileInfo.getText().contains("test_input05_fix1.json"), "FileInfo label displays loaded filename");

                // Fire Clear action -> FileInfo hidden
                button("btnClear").fire();
                require(!fileInfo.isVisible() && !fileInfo.isManaged(), "FileInfo label hidden after Clear action");

                // Fire Sample action -> FileInfo hidden
                button("btnSample").fire();
                require(!fileInfo.isVisible() && !fileInfo.isManaged(), "FileInfo label hidden after Sample action");
            });
        } finally {
            Files.deleteIfExists(tempFile);
        }

        fx(() -> button("btnCancel").fire());
        pause();

        // Step 7: Test CPU Modal - RR Algorithm (1366x768 Light)
        fx(() -> {
            ThemeManager.applyTheme("light");
            setExactSceneViewport(1366, 768);
            main.showView("cpu");
        });
        pause();

        fx(() -> {
            ((ToggleButton) scene.lookup("#btnAlgRr")).fire();
            button("btnAdvancedCpu").fire();
        });
        settleLayout();

        fx(() -> {
            verifyTabGeometry("light", 1366, 768);

            Node quantumInput = scene.lookup("#inputQuantum");
            require(quantumInput != null, "Quantum input exists");
            Node quantumBox = quantumInput.getParent();
            require(quantumBox.isVisible() && quantumBox.isManaged(), "Quantum box visible and managed for RR");

            Node priorityInput = scene.lookup("#inputPriorityMode");
            Node priorityBox = priorityInput.getParent();
            require(!priorityBox.isVisible() && !priorityBox.isManaged(), "Priority box hidden and unmanaged for RR");

            SharedInputModalController shell = main.getSharedInputModalController();
            String tooltipText = shell.getFormatControl().getTooltip().getText();
            require(tooltipText.contains("CSV/plaintext: name arrival burst priority"), "CPU tooltip preserves quoted CSV syntax");
        });
        screenshot("input05-fix1", "input05_fix1_cpu_rr_light_1366x768");
        fx(() -> button("btnCancel").fire());
        pause();

        // Step 8: Test CPU Modal - FCFS Algorithm (940x640 Dark Small Evidence)
        fx(() -> {
            ((ToggleButton) scene.lookup("#btnAlgFcfs")).fire();
            ThemeManager.applyTheme("dark");
            setExactSceneViewport(940, 640);
            button("btnAdvancedCpu").fire();
        });
        settleLayout();

        fx(() -> {
            verifyTabGeometry("dark", 940, 640);

            Node quantumInput = scene.lookup("#inputQuantum");
            Node quantumBox = quantumInput.getParent();
            require(!quantumBox.isVisible() && !quantumBox.isManaged(), "Quantum box hidden for FCFS");

            Node priorityInput = scene.lookup("#inputPriorityMode");
            Node priorityBox = priorityInput.getParent();
            require(!priorityBox.isVisible() && !priorityBox.isManaged(), "Priority box hidden for FCFS");
        });
        screenshot("input05-fix1", "input05_fix1_cpu_fcfs_dark_940x640");
        fx(() -> button("btnCancel").fire());
        pause();

        // Step 9: Test CPU Modal - Priority Algorithm (1440x900 Light)
        fx(() -> {
            ((ToggleButton) scene.lookup("#btnAlgPriority")).fire();
            ThemeManager.applyTheme("light");
            setExactSceneViewport(1440, 900);
            button("btnAdvancedCpu").fire();
        });
        settleLayout();

        fx(() -> {
            verifyTabGeometry("light", 1440, 900);

            Node quantumInput = scene.lookup("#inputQuantum");
            Node quantumBox = quantumInput.getParent();
            require(!quantumBox.isVisible() && !quantumBox.isManaged(), "Quantum box hidden for Priority");

            Node priorityInput = scene.lookup("#inputPriorityMode");
            Node priorityBox = priorityInput.getParent();
            require(priorityBox.isVisible() && priorityBox.isManaged(), "Priority box visible and managed for Priority");
        });
        screenshot("input05-fix1", "input05_fix1_cpu_priority_light_1440x900");
        fx(() -> button("btnCancel").fire());
        pause();
    }

    private void verifyTabGeometry(String theme, int w, int h) {
        TabPane tabPane = (TabPane) scene.lookup("#tabPaneWorkspace");
        require(tabPane != null, "TabPane workspace exists");

        Node headerArea = scene.lookup(".tab-header-area");
        require(headerArea != null, "Header area exists");
        Bounds headerBounds = headerArea.localToScene(headerArea.getBoundsInLocal());

        List<Node> tabs = new ArrayList<>(scene.getRoot().lookupAll(".tab"));
        require(tabs.size() == 4, "Four actual .tab nodes rendered at " + w + "x" + h + " (" + theme + ")");
        tabs.sort(Comparator.comparingDouble(n -> n.localToScene(n.getBoundsInLocal()).getMinX()));

        double firstW = tabs.get(0).getLayoutBounds().getWidth();
        for (int i = 0; i < tabs.size(); i++) {
            Region t = (Region) tabs.get(i);
            Bounds sceneBounds = t.localToScene(t.getBoundsInLocal());
            double actualW = t.getLayoutBounds().getWidth();
            double actualH = t.getLayoutBounds().getHeight();

            // 1. Equal actual visual width check
            require(Math.abs(actualW - firstW) <= 2.0, "Actual tab width equal at " + w + "x" + h + " (" + theme + ") [Tab " + i + ": " + actualW + " vs " + firstW + "]");

            // 2. Tab height 36-38px check
            require(actualH >= 35.5 && actualH <= 38.5, "Tab height 36-38px at " + w + "x" + h + " (" + theme + ") [Tab " + i + ": " + actualH + "]");

            // 3. Tab inside TabPane header area check (not merely whole Scene)
            require(sceneBounds.getMinX() >= headerBounds.getMinX() - 1.0 && sceneBounds.getMaxX() <= headerBounds.getMaxX() + 1.0,
                    "Tab " + i + " inside TabPane header area bounds at " + w + "x" + h + " (" + theme + ")");

            // 4. Background fill insets and 8px visible gap check
            if (i > 0) {
                Region prevTab = (Region) tabs.get(i - 1);
                Bounds prevSceneBounds = prevTab.localToScene(prevTab.getBoundsInLocal());

                double leftInset = 4.0;
                double rightInset = 4.0;
                if (t.getBackground() != null && !t.getBackground().getFills().isEmpty()) {
                    var insets = t.getBackground().getFills().get(0).getInsets();
                    leftInset = insets.getLeft();
                }
                if (prevTab.getBackground() != null && !prevTab.getBackground().getFills().isEmpty()) {
                    var insets = prevTab.getBackground().getFills().get(0).getInsets();
                    rightInset = insets.getRight();
                }

                double prevFillMaxX = prevSceneBounds.getMaxX() - rightInset;
                double currFillMinX = sceneBounds.getMinX() + leftInset;
                double visibleGap = currFillMinX - prevFillMaxX;

                require(Math.abs(visibleGap - 8.0) <= 2.0, "Visible 8px background fill gap between Tab " + (i - 1) + " and Tab " + i + " at " + w + "x" + h + " (" + theme + ") [Measured: " + visibleGap + "px]");
            }
        }

        // 5. Zero visible overflow dropdown button check
        Node overflowBtn = scene.lookup(".control-buttons-tab");
        if (overflowBtn == null) overflowBtn = scene.lookup(".tabs-menu");
        require(overflowBtn == null || !overflowBtn.isVisible(), "No visible tabs-menu overflow button at " + w + "x" + h + " (" + theme + ")");
    }

    private Label findFileInfoLabel(Parent root) {
        if (root == null) return null;
        for (Node child : root.getChildrenUnmodifiable()) {
            if (child instanceof Label l && l.getStyleClass().contains("caption") && l.getLabelFor() == null) {
                return l;
            } else if (child instanceof Parent p) {
                Label res = findFileInfoLabel(p);
                if (res != null) return res;
            }
        }
        return null;
    }

    private void settleLayout() throws Exception {
        pause();
        fx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        });
        pause();
    }

    private void setExactSceneViewport(double targetW, double targetH) {
        Scene scene = stage.getScene();
        if (scene == null) return;
        double insetsW = Math.max(0, stage.getWidth() - scene.getWidth());
        double insetsH = Math.max(0, stage.getHeight() - scene.getHeight());
        stage.setWidth(targetW + insetsW);
        stage.setHeight(targetH + insetsH);
        if (main.getSharedInputModalController() != null) {
            main.getSharedInputModalController().updateModalDimensions(targetW, targetH);
        }
        if (scene.getRoot() != null) {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        }
    }

    private Button button(String id) { return (Button) scene.lookup("#" + id); }
    private void require(boolean ok, String label) { checks++; if (!ok) throw new AssertionError(label); }

    private void screenshot(String subfolder, String name) {
        try {
            FutureTask<Void> task = new FutureTask<>(() -> {
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                Path dir = Path.of("docs/ui/screenshots", subfolder);
                Files.createDirectories(dir);
                ImageIO.write(SwingFXUtils.fromFXImage(scene.snapshot(null), null), "png", dir.resolve(name + ".png").toFile());
                return null;
            });
            if (Platform.isFxApplicationThread()) {
                task.run();
            } else {
                Platform.runLater(task);
                task.get(10, TimeUnit.SECONDS);
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void pause() throws InterruptedException { Thread.sleep(300); }

    private void fx(Runnable work) throws Exception {
        FutureTask<Void> task = new FutureTask<>(work, null);
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    public static void main(String[] args) { launch(args); }
}
