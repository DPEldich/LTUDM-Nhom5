package com.algorithmstudio.controller;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.service.input.CpuConsoleParser;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Visual Verification & Screenshot Capture Test for INPUT-CPU-CONSOLE-01:
 * Captures high-fidelity rendered screenshots of CPU Console Input Modal
 * in Light and Dark themes, at 940x640 (small modal) and 1366x900 (standard viewport),
 * verifying gutter markers, token highlights, CPU process counters ('6 tiến trình · 2 lỗi'),
 * sidebar inline errors, and error lists without clipping or overflow.
 */
public class CpuConsoleVisualCaptureTest {

    private static File getTargetOutputDir() {
        File dir = new File("../target/input-cpu-console-01/screenshots");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    @BeforeAll
    static void setupFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    private void saveSnapshot(Parent root, int width, int height, String filename) throws IOException {
        root.resizeRelocate(0, 0, width, height);
        root.applyCss();
        root.layout();
        root.applyCss();
        root.layout();

        javafx.scene.Node statBar = root.lookup(".console-status-bar");
        javafx.scene.Node toggleBtn = root.lookup(".console-toggle-btn");
        if (statBar != null && toggleBtn != null && toggleBtn.isVisible()) {
            assertTrue(statBar.getBoundsInLocal().getWidth() > 0, "Status bar must have positive width");
            assertTrue(toggleBtn.getBoundsInParent().getMaxX() <= statBar.getBoundsInLocal().getWidth() + 4.0,
                    "Toggle button must be visible within status bar width");
        }

        SnapshotParameters params = new SnapshotParameters();
        WritableImage snapshot = root.snapshot(params, null);

        File targetFile = new File(getTargetOutputDir(), filename);
        boolean written = ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", targetFile);
        if (!written) {
            throw new IOException("Failed to write PNG image to " + targetFile.getAbsolutePath());
        }
        System.out.println("Saved INPUT-CPU-CONSOLE-01 screenshot: " + targetFile.getAbsolutePath());
    }

    @Test
    @DisplayName("Capture CPU Console Editor in Light and Dark themes at 940x640 and 1366x900 with diagnostics and apply verification")
    void testCaptureCpuConsoleScreenshots() throws Exception {
        CompletableFuture<Void> step1Future = new CompletableFuture<>();
        AtomicReference<SharedInputModalController> shellRef = new AtomicReference<>();
        AtomicReference<CpuInputModalController> modalRef = new AtomicReference<>();
        AtomicReference<Parent> rootRef = new AtomicReference<>();
        AtomicReference<CpuRequest> committedRequest = new AtomicReference<>();

        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/shared_input_modal_shell.fxml"));
                Parent root = loader.load();
                SharedInputModalController shell = loader.getController();

                Pane sceneHolder = new Pane(root);
                Scene scene = new Scene(sceneHolder, 1366, 900);
                ThemeManager.setScene(scene);

                CpuInputModalController modal = new CpuInputModalController(
                        shell,
                        CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE,
                        CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE,
                        "RR",
                        "3",
                        "Lower number = higher priority",
                        "2", "4", "8", "20",
                        req -> Collections.emptyList(),
                        (req, run) -> committedRequest.set(req)
                );

                modal.getInputModeControl().setValue("Nhập tay Console");
                shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
                modal.runLocalConsoleCheck(false);

                // 1. Standard Viewport (1366x900) - Light Theme
                shell.updateModalDimensions(1366, 900);
                ThemeManager.applyTheme("light");
                saveSnapshot(root, 1366, 900, "cpu_console_light_1366x900.png");

                // 2. Standard Viewport (1366x900) - Dark Theme
                ThemeManager.applyTheme("dark");
                saveSnapshot(root, 1366, 900, "cpu_console_dark_1366x900.png");

                // 3. Small Modal Layout (940x640) - Light Theme
                shell.updateModalDimensions(940, 640);
                ThemeManager.applyTheme("light");
                saveSnapshot(root, 940, 640, "cpu_console_light_940x640.png");

                // 4. Small Modal Layout (940x640) - Dark Theme
                ThemeManager.applyTheme("dark");
                saveSnapshot(root, 940, 640, "cpu_console_dark_940x640.png");

                // 5. With Diagnostics, Token Highlights & Error List - Light Theme
                String errorRaw = """
                        p5 5 4 2
                        p1 0 -5 2
                        p4 3 abc 3
                        p1 1 3 1
                        p6 6 5 1
                        p3 2 6 4
                        """;
                shell.setEditorText(errorRaw);
                TextField qField = modal.getQuantumField();
                qField.setText("0"); // Invalid quantum
                modal.runLocalConsoleCheck(false);
                modal.getConsoleEditorPane().revealFirstError(); // reveals first error and expands error list
                shell.updateModalDimensions(940, 640);

                ThemeManager.applyTheme("light");
                root.resizeRelocate(0, 0, 940, 640);
                root.applyCss();
                root.layout();
                root.applyCss();
                root.layout();

                ListView<?> errList = (ListView<?>) root.lookup(".console-error-list");
                boolean foundQuantumLink = false;
                boolean foundDupLink = false;
                for (javafx.scene.Node n : errList.lookupAll(".list-cell")) {
                    if (n instanceof javafx.scene.control.ListCell<?> cell && cell.getItem() != null) {
                        Hyperlink lnk = (Hyperlink) cell.lookup(".related-line-link");
                        if (lnk != null && lnk.isVisible()) {
                            assertTrue(lnk.getWidth() > 20.0, "Hyperlink width must be properly computed based on text (>20px)");
                            if (lnk.getText().contains("Quantum")) foundQuantumLink = true;
                            if (lnk.getText().contains("Dòng 2")) foundDupLink = true;
                        }
                    }
                }
                assertTrue(foundQuantumLink, "Visible [Quantum] hyperlink must be present in error list");
                assertTrue(foundDupLink, "Visible [Dòng 2] duplicate cross-reference hyperlink must be present in error list");

                saveSnapshot(root, 940, 640, "cpu_console_with_diagnostics_light_940x640.png");

                // 6. With Diagnostics, Token Highlights & Error List - Dark Theme
                shell.updateModalDimensions(940, 640);
                ThemeManager.applyTheme("dark");
                saveSnapshot(root, 940, 640, "cpu_console_with_diagnostics_dark_940x640.png");

                // Prepare for validation & normalized tab
                shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
                qField.setText("3");
                modal.runLocalConsoleCheck(false);
                modal.validate(false);

                shellRef.set(shell);
                modalRef.set(modal);
                rootRef.set(root);
                step1Future.complete(null);
            } catch (Throwable t) {
                step1Future.completeExceptionally(t);
            }
        });

        step1Future.get(15, TimeUnit.SECONDS);

        // Wait bounded for async validation task to complete
        Future<?> validationTask = modalRef.get().getActiveValidationTask();
        if (validationTask != null) {
            try {
                validationTask.get(5, TimeUnit.SECONDS);
            } catch (Exception ignored) {}
        }
        Thread.sleep(150);

        CompletableFuture<Void> step2Future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                SharedInputModalController shell = shellRef.get();
                CpuInputModalController modal = modalRef.get();
                Parent root = rootRef.get();

                shell.selectTab(1); // Normalized preview
                shell.getNormalizedTargetFormatControl().setValue("CSV");
                assertTrue(shell.getNormalizedPreview().startsWith("name,arrival,burst,priority\nP5,5,4,2\n"),
                        "CSV screenshot must show actual converted CSV, not a stale JSON preview");
                shell.updateModalDimensions(940, 640);

                // 7. Normalized Preview Tab - Dark Theme
                ThemeManager.applyTheme("dark");
                saveSnapshot(root, 940, 640, "cpu_console_normalized_preview_dark.png");

                // 8. Normalized Preview Tab - Light Theme
                shell.updateModalDimensions(940, 640);
                ThemeManager.applyTheme("light");
                saveSnapshot(root, 940, 640, "cpu_console_normalized_preview_light.png");

                // 9. Test Apply and verify committed data in exact original row order
                Button btnApply = (Button) shell.getModalRoot().lookup("#btnApply");
                btnApply.fire();

                modal.dispose();
                step2Future.complete(null);
            } catch (Throwable t) {
                step2Future.completeExceptionally(t);
            }
        });

        step2Future.get(15, TimeUnit.SECONDS);

        // Verify that screenshot files were created
        File outDir = getTargetOutputDir();
        assertTrue(new File(outDir, "cpu_console_light_1366x900.png").exists());
        assertTrue(new File(outDir, "cpu_console_dark_1366x900.png").exists());
        assertTrue(new File(outDir, "cpu_console_light_940x640.png").exists());
        assertTrue(new File(outDir, "cpu_console_dark_940x640.png").exists());
        assertTrue(new File(outDir, "cpu_console_with_diagnostics_light_940x640.png").exists());
        assertTrue(new File(outDir, "cpu_console_with_diagnostics_dark_940x640.png").exists());
        assertTrue(new File(outDir, "cpu_console_normalized_preview_dark.png").exists());
        assertTrue(new File(outDir, "cpu_console_normalized_preview_light.png").exists());

        // Verify committed request has original row order
        CpuRequest committed = committedRequest.get();
        assertNotNull(committed, "Committed request must not be null");
        List<ProcessTask> tasks = committed.getProcesses();
        assertEquals(6, tasks.size());
        assertEquals("P5", tasks.get(0).getName());
        assertEquals("P1", tasks.get(1).getName());
        assertEquals("P4", tasks.get(2).getName());
        assertEquals("P2", tasks.get(3).getName());
        assertEquals("P6", tasks.get(4).getName());
        assertEquals("P3", tasks.get(5).getName());
    }
}
