package com.algorithmstudio;

import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.controller.SharedInputModalController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;

import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runnable JavaFX Validation Runner for INPUT-01 Shared Modal Shell (Refactored Phase 2).
 * Strictly synchronous thread assertions verifying:
 * 1. Initial clean state & status taxonomy ("Chưa kiểm tra", apply buttons disabled).
 * 2. Exact modal layout target sizing (no StackPane stretching beyond pref calculation).
 * 3. Actual visual bounds & zero header/footer clipping at small screen viewports.
 * 4. Multiline selection replacement with Enter key & zero background execution on btnCpuRun/btnGraphRun.
 * 5. Cancellation safety (cancellation does not trigger apply callback).
 * 6. Focus Trap BEFORE close (focus owner is descendant of modalCardContainer) & Real Trigger Focus Restoration AFTER close (realTriggerBtn placed outside modal in topbar).
 * 7. Exact Scene viewports (1366x768, 1440x900, 1920x1080, 940x640, 960x600) across Light and Dark themes.
 */
public class Input01ValidationRunner extends Application {

    private Stage primaryStage;
    private MainController mainController;
    private SharedInputModalController modalController;
    private Button realTriggerBtn;
    private final AtomicInteger cpuRunCounter = new AtomicInteger(0);

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.primaryStage = stage;

        File outDir = new File("docs/ui/screenshots/input01");
        if (!outDir.exists()) {
            outDir.mkdirs();
        }

        new Thread(() -> {
            try {
                runCaptureAndAssertSuite(outDir);
            } catch (Throwable t) {
                System.err.println("❌ INPUT-01 VALIDATION RUNNER FAILED WITH ERROR:");
                t.printStackTrace();
                System.exit(1);
            }
        }).start();
    }

    private void runCaptureAndAssertSuite(File outDir) throws Throwable {
        System.out.println("=== STARTING INPUT-01 VALIDATION SUITE (STRICT HARDENED VERIFICATION) ===");

        // STEP 1: Setup Main Shell with demo user & attached trigger button in Topbar
        runAndWait(() -> {
            try {
                AppState.getInstance().setCurrentUser(new User("demo", "demo123", "Tài khoản Demo", "Nam", "2000-01-15"));
                FXMLLoader mainLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent mainRoot = mainLoader.load();
                mainController = mainLoader.getController();

                realTriggerBtn = new Button("Mở nhập liệu nâng cao");
                realTriggerBtn.setId("btnRealTriggerHost");
                realTriggerBtn.getStyleClass().add("btn-secondary");

                // Attach realTriggerBtn cleanly inside Topbar OUTSIDE modal card container
                HBox topbar = (HBox) mainRoot.lookup(".topbar");
                if (topbar != null) {
                    topbar.getChildren().add(1, realTriggerBtn);
                }

                Scene mainScene = new Scene(mainRoot, 1366, 768);
                ThemeManager.setScene(mainScene);
                ThemeManager.applyTheme("light");

                primaryStage.setTitle("Algorithm Studio — INPUT-01 Validation");
                primaryStage.setScene(mainScene);
                primaryStage.show();

                setExactSceneViewport(1366, 768);

                mainController.showView("cpu");
                mainController.setSidebarState(false);

                // Listen for background CPU run events
                Node btnCpuRun = mainScene.lookup("#btnCpuRun");
                if (btnCpuRun != null) {
                    btnCpuRun.addEventHandler(ActionEvent.ACTION, e -> cpuRunCounter.incrementAndGet());
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(1000);

        // STEP 2: Open Modal Shell & Verify Reset Clean Initial State
        runAndWait(() -> {
            modalController = mainController.openSharedInputModal(
                    "Nhập liệu nâng cao — Shortest Path (Graph)",
                    "Cấu hình tham số, chỉnh sửa dữ liệu thô và kiểm tra ràng buộc trước khi phân tích",
                    realTriggerBtn
            );

            assertNotNull("Modal Controller must be non-null", modalController);
            assertEquals("Initial format selector default", modalController.getSelectedFormat(), "JSON (Canonical)");

            // Verify status taxonomy: initial state must be "Chưa kiểm tra"
            Label lblStatus = (Label) primaryStage.getScene().lookup("#lblModalStatus");
            assertNotNull("Status label must exist", lblStatus);
            assertEquals("Initial status label text", lblStatus.getText(), "Chưa kiểm tra");

            // Verify Apply buttons are disabled by default
            Button btnApply = (Button) primaryStage.getScene().lookup("#btnApply");
            Button btnApplyRun = (Button) primaryStage.getScene().lookup("#btnApplyRun");
            assertNotNull("btnApply must exist", btnApply);
            assertNotNull("btnApplyRun must exist", btnApplyRun);
            assertTrue("btnApply disabled by default", btnApply.isDisabled());
            assertTrue("btnApplyRun disabled by default", btnApplyRun.isDisabled());

            System.out.println("✓ Assertion Batch 1 (Clean Initial State & Status Taxonomy): PASS");
        });
        Thread.sleep(400);

        // Populate sample data for evidence capture & enable buttons via domain API
        runAndWait(() -> {
            modalController.setEditorText("{\n  \"nodes\": [\"A\", \"B\", \"C\", \"D\", \"E\", \"F\", \"G\", \"H\", \"I\", \"J\", \"K\", \"L\"],\n  \"edges\": [[\"A\", \"B\", 4], [\"A\", \"C\", 2]],\n  \"source\": \"A\",\n  \"destination\": \"L\"\n}");
            modalController.setNormalizedPreview("{\n  \"canonicalFormat\": \"GraphRequest\",\n  \"nodesCount\": 12,\n  \"edgesCount\": 2,\n  \"source\": \"A\",\n  \"destination\": \"L\"\n}");
            modalController.setValidationDiagnostics(List.of(
                    "[INFO] Cấu trúc JSON hợp lệ.",
                    "[WARN] Số cạnh nhỏ hơn số đỉnh khuyến nghị (min 10)."
            ), 0, 1);
            modalController.setSummary("Đồ thị: 12 đỉnh • 2 cạnh • Nguồn A → Đích L", "Thuật toán: Dijkstra • Hướng: Undirected");
            modalController.setStatus("Hợp lệ (Ready)", "badge-success");
            modalController.setApplyEnabled(true);
            modalController.setApplyRunEnabled(true);
        });
        Thread.sleep(400);

        // Screenshot 1: 01_shared_modal_1366x768_light.png (Exact 1366x768 Viewport)
        runAndWait(() -> {
            setExactSceneViewport(1366, 768);
        });
        Thread.sleep(600);
        runAndWait(() -> {
            takeSnapshot(primaryStage.getScene(), new File(outDir, "01_shared_modal_1366x768_light.png"));
            assertTargetDimensions(1366, 768);
        });
        Thread.sleep(600);

        // Screenshot 2: 02_shared_modal_normalized_tab.png (Exact 1440x900 Viewport)
        runAndWait(() -> {
            setExactSceneViewport(1440, 900);
            modalController.selectTab(1);
        });
        Thread.sleep(600);
        runAndWait(() -> {
            takeSnapshot(primaryStage.getScene(), new File(outDir, "02_shared_modal_normalized_tab.png"));
            assertTargetDimensions(1440, 900);
        });
        Thread.sleep(600);

        // Screenshot 3: 03_shared_modal_validation_tab.png
        runAndWait(() -> modalController.selectTab(2));
        Thread.sleep(600);
        runAndWait(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "03_shared_modal_validation_tab.png")));
        Thread.sleep(600);

        // Screenshot 4: 04_shared_modal_summary_tab.png
        runAndWait(() -> modalController.selectTab(3));
        Thread.sleep(600);
        runAndWait(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "04_shared_modal_summary_tab.png")));
        Thread.sleep(600);

        // Screenshot 5: 05_shared_modal_1920x1080_dark.png (Dark Theme, Exact 1920x1080 Viewport)
        runAndWait(() -> {
            ThemeManager.applyTheme("dark");
            setExactSceneViewport(1920, 1080);
            mainController.openSharedInputModal("Nhập liệu nâng cao — CPU Scheduling", "Cấu hình tiến trình, thời gian xử lý và độ ưu tiên", realTriggerBtn);
            modalController.selectTab(0);
            modalController.setEditorText("[\n  {\"name\": \"P1\", \"arrival\": 0, \"burst\": 5, \"priority\": 2},\n  {\"name\": \"P2\", \"arrival\": 1, \"burst\": 3, \"priority\": 1}\n]");
            modalController.setStatus("Hợp lệ (Ready)", "badge-success");
            modalController.setApplyEnabled(true);
            modalController.setApplyRunEnabled(true);
            modalController.setApplyRunLabel("Áp dụng & Phân tích");
        });
        Thread.sleep(800);
        runAndWait(() -> {
            takeSnapshot(primaryStage.getScene(), new File(outDir, "05_shared_modal_1920x1080_dark.png"));
            assertTargetDimensions(1920, 1080);
        });
        Thread.sleep(600);

        // Screenshot 6: 06_shared_modal_near_min_940x640.png (Light Theme, Exact 940x640 Viewport)
        runAndWait(() -> {
            ThemeManager.applyTheme("light");
            setExactSceneViewport(940, 640);
            mainController.openSharedInputModal("Nhập liệu nâng cao — Shortest Path", "Kiểm tra kích thước gần tối thiểu 940x640", realTriggerBtn);
            modalController.setEditorText("{\n  \"sample\": true\n}");
        });
        Thread.sleep(800);
        runAndWait(() -> {
            takeSnapshot(primaryStage.getScene(), new File(outDir, "06_shared_modal_near_min_940x640.png"));
            assertTargetDimensions(940, 640);
        });
        Thread.sleep(600);

        // Screenshot 7: 07_shared_modal_small_screen_960x600.png (Exact 960x600 Viewport) & Bounds Verification
        runAndWait(() -> {
            setExactSceneViewport(960, 600);
        });
        Thread.sleep(800);

        runAndWait(() -> {
            takeSnapshot(primaryStage.getScene(), new File(outDir, "07_shared_modal_small_screen_960x600.png"));

            Scene scene = primaryStage.getScene();
            assertTargetDimensions(960, 600);

            Node headerNode = scene.lookup(".advanced-modal-head");
            Node footerNode = scene.lookup(".advanced-modal-foot");

            assertNotNull("Header node exists", headerNode);
            assertNotNull("Footer node exists", footerNode);

            Bounds headerBounds = headerNode.localToScene(headerNode.getBoundsInLocal());
            Bounds footerBounds = footerNode.localToScene(footerNode.getBoundsInLocal());

            assertTrue("Header minY inside scene (>= 0)", headerBounds.getMinY() >= 0);
            assertTrue("Header maxY inside scene (<= scene height)", headerBounds.getMaxY() <= scene.getHeight());
            assertTrue("Footer minY inside scene (>= 0)", footerBounds.getMinY() >= 0);
            assertTrue("Footer maxY inside scene (<= scene height)", footerBounds.getMaxY() <= scene.getHeight());

            System.out.println("✓ Assertion Batch 2 (Exact Target Sizing & Visual Bounds at 960x600): PASS");
        });
        Thread.sleep(600);

        // STEP 3: Test Multiline Selection Replacement & Background Action Counter
        runAndWait(() -> {
            TextArea editor = modalController.getEditorControl();
            assertNotNull("Editor control exists", editor);

            editor.setText("LINE1\nREPLACE_ME\nLINE3");
            editor.selectRange(6, 16); // Selects "REPLACE_ME"

            int initialCpuRunCount = cpuRunCounter.get();

            // Fire Enter key event on editor
            KeyEvent enterEvent = new KeyEvent(
                    KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, false, false, false
            );
            editor.fireEvent(enterEvent);

            // Assert native selection replacement occurred (REPLACE_ME replaced with newline)
            assertEquals("Selection replacement with Enter", editor.getText(), "LINE1\n\n\nLINE3");

            // Assert background CPU run button action count is unchanged
            assertEquals("Background CPU run count must remain 0", cpuRunCounter.get(), initialCpuRunCount);

            System.out.println("✓ Assertion Batch 3 (Multiline Selection Replacement & Background Run Safeguard): PASS");
        });
        Thread.sleep(400);

        // STEP 4: Test Cancellation Safety
        runAndWait(() -> {
            AtomicBoolean applyCalled = new AtomicBoolean(false);
            AtomicBoolean cancelCalled = new AtomicBoolean(false);

            modalController.setOnApplyCallback(payload -> applyCalled.set(true));
            modalController.setOnCancelCallback(() -> cancelCalled.set(true));

            modalController.setEditorText("MUTATED_UNCOMMITTED_DRAFT");
            Button btnCancel = (Button) primaryStage.getScene().lookup("#btnCancel");
            assertNotNull("btnCancel exists", btnCancel);
            btnCancel.fire();

            assertTrue("Cancel callback invoked", cancelCalled.get());
            assertFalse("Apply callback MUST NOT be called on cancel", applyCalled.get());

            System.out.println("✓ Assertion Batch 4 (Cancellation Safety Guarantee): PASS");
        });
        Thread.sleep(400);

        // STEP 5: Test Focus Trap BEFORE Close & Real Trigger Focus Restoration AFTER Close
        runAndWait(() -> {
            // Open modal shell with attached realTriggerBtn
            mainController.openSharedInputModal("Nhập liệu nâng cao — Focus Test", "Kiểm tra Focus Trap & Restoration", realTriggerBtn);
        });
        Thread.sleep(400);

        runAndWait(() -> {
            Scene scene = primaryStage.getScene();
            Node externalNavBtn = scene.lookup("#btnNavOverview");
            if (externalNavBtn != null) {
                externalNavBtn.requestFocus();
            }
        });
        Thread.sleep(300);

        // ASSERT FOCUS TRAP BEFORE CLOSING MODAL
        runAndWait(() -> {
            Scene scene = primaryStage.getScene();
            Node focusOwner = scene.getFocusOwner();
            assertNotNull("Focus owner while modal is open must not be null", focusOwner);

            Node modalCardContainer = scene.lookup("#modalCardContainer");
            assertNotNull("modalCardContainer must exist", modalCardContainer);

            assertTrue("Focus owner while modal open MUST be descendant of modalCardContainer", isDescendant(focusOwner, modalCardContainer));
            System.out.println("✓ Focus Trap verified BEFORE close: Focus trapped inside modal card container");
        });
        Thread.sleep(300);

        // CLOSE MODAL & ASSERT REAL TRIGGER FOCUS RESTORATION AFTER CLOSE
        runAndWait(() -> {
            mainController.closeModal();
        });
        Thread.sleep(400);

        runAndWait(() -> {
            Scene scene = primaryStage.getScene();
            Node focusOwner = scene.getFocusOwner();
            assertNotNull("Focus owner after modal close must not be null", focusOwner);
            assertEquals("Focus restored after close to realTriggerBtn OUTSIDE modal", focusOwner, realTriggerBtn);

            System.out.println("✓ Assertion Batch 5 (Focus Trap BEFORE Close & Real Trigger Restoration AFTER Close): PASS");
        });
        Thread.sleep(400);

        System.out.println("\n=========================================================");
        System.out.println("  INPUT01_VALIDATION_COMPLETED_SUCCESSFULLY");
        System.out.println("=========================================================\n");

        runAndWait(() -> primaryStage.close());
        System.exit(0);
    }

    private void setExactSceneViewport(double targetW, double targetH) {
        Scene scene = primaryStage.getScene();
        if (scene == null) return;

        double insetsW = Math.max(0, primaryStage.getWidth() - scene.getWidth());
        double insetsH = Math.max(0, primaryStage.getHeight() - scene.getHeight());

        primaryStage.setWidth(targetW + insetsW);
        primaryStage.setHeight(targetH + insetsH);

        if (modalController != null) {
            modalController.updateModalDimensions(targetW, targetH);
        }
        if (scene.getRoot() != null) {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        }
    }

    private void assertTargetDimensions(double targetW, double targetH) {
        Scene scene = primaryStage.getScene();
        if (scene == null || scene.getRoot() == null) return;

        double currentSceneW = scene.getWidth();
        double currentSceneH = scene.getHeight();

        if (modalController != null) {
            modalController.updateModalDimensions(currentSceneW, currentSceneH);
        }

        scene.getRoot().applyCss();
        scene.getRoot().layout();

        Node modalRoot = scene.lookup("#modalRoot");
        assertNotNull("modalRoot exists", modalRoot);

        double expectedWidth;
        if (currentSceneW <= 1024) {
            expectedWidth = currentSceneW * 0.92;
        } else {
            expectedWidth = Math.max(940, Math.min(1180, currentSceneW * 0.74));
        }
        expectedWidth = Math.min(expectedWidth, currentSceneW * 0.96);

        double expectedHeight;
        if (currentSceneH <= 720) {
            expectedHeight = currentSceneH * 0.92;
        } else {
            expectedHeight = Math.max(640, Math.min(820, currentSceneH * 0.80));
        }
        expectedHeight = Math.min(expectedHeight, currentSceneH * 0.96);

        double actualWidth = modalRoot.getLayoutBounds().getWidth();
        double actualHeight = modalRoot.getLayoutBounds().getHeight();

        System.out.println("Sizing Check for Target Viewport (" + (int)currentSceneW + "x" + (int)currentSceneH + "): Expected = " + expectedWidth + "x" + expectedHeight + ", Actual = " + actualWidth + "x" + actualHeight);

        assertTrue("modalRoot width matches calculated target width (within 3px)", Math.abs(actualWidth - expectedWidth) <= 3.0);
        assertTrue("modalRoot height matches calculated target height (within 3px)", Math.abs(actualHeight - expectedHeight) <= 3.0);

        // Assert editor usable bounds
        Node editor = scene.lookup("#txtRawEditor");
        if (editor != null && editor.isVisible()) {
            assertTrue("Editor width is positive", editor.getBoundsInParent().getWidth() > 0);
            assertTrue("Editor height is positive", editor.getBoundsInParent().getHeight() > 0);
        }
    }

    private boolean isDescendant(Node node, Node parent) {
        while (node != null) {
            if (node == parent) return true;
            node = node.getParent();
        }
        return false;
    }

    private void runAndWait(Runnable action) throws Throwable {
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
        try {
            future.get(10, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            throw e.getCause();
        }
    }

    private void takeSnapshot(Scene scene, File dest) {
        try {
            WritableImage img = scene.snapshot(null);
            ImageIO.write(SwingFXUtils.fromFXImage(img, null), "png", dest);
            System.out.println("Captured screenshot: " + dest.getName() + " (Scene Viewport: " + (int) scene.getWidth() + "x" + (int) scene.getHeight() + ")");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void assertNotNull(String message, Object object) {
        if (object == null) {
            throw new AssertionError("ASSERTION FAILED: " + message + " (null)");
        }
    }

    private void assertEquals(String message, Object actual, Object expected) {
        if (actual == null ? expected != null : !actual.equals(expected)) {
            throw new AssertionError("ASSERTION FAILED: " + message + " (Expected: " + expected + ", Actual: " + actual + ")");
        }
    }

    private void assertTrue(String message, boolean condition) {
        if (!condition) {
            throw new AssertionError("ASSERTION FAILED: " + message + " (Expected: true, Actual: false)");
        }
    }

    private void assertFalse(String message, boolean condition) {
        if (condition) {
            throw new AssertionError("ASSERTION FAILED: " + message + " (Expected: false, Actual: true)");
        }
    }
}
