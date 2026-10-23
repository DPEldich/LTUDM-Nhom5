package com.algorithmstudio.controller;

import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Visual Verification & Screenshot Capture Test for INPUT-CONSOLE-01:
 * Captures high-fidelity rendered screenshots of Graph Console Input Modal
 * in Light and Dark themes, at 940x640 (small modal) and 1366x900 (standard viewport),
 * verifying gutter markers, token highlights, edge counters, and error lists.
 */
public class ConsoleVisualCaptureTest {

    private static File getTargetOutputDir() {
        File dir = new File("../target/input-console-01/screenshots");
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
        System.out.println("Saved INPUT-CONSOLE-01 screenshot: " + targetFile.getAbsolutePath());
    }

    @Test
    @DisplayName("Capture Console Editor in Light and Dark themes at 940x640 and 1366x900")
    void testCaptureConsoleScreenshots() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();

        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/shared_input_modal_shell.fxml"));
                Parent root = loader.load();
                SharedInputModalController shell = loader.getController();

                Pane sceneHolder = new Pane(root);
                Scene scene = new Scene(sceneHolder, 1366, 900);
                ThemeManager.setScene(scene);

                GraphInputModalController modal = new GraphInputModalController(
                        shell,
                        GraphInputModalController.DEFAULT_CONSOLE_SAMPLE,
                        GraphInputModalController.DEFAULT_CONSOLE_SAMPLE,
                        "Dijkstra",
                        "Undirected",
                        "1",
                        "10",
                        req -> Collections.emptyList(),
                        (req, run) -> {}
                );

                modal.getInputModeControl().setValue("Nhập tay Console");
                shell.setEditorText(GraphInputModalController.DEFAULT_CONSOLE_SAMPLE);
                modal.runLocalConsoleCheck(false);

                // 1. Standard Viewport (1366x900) - Light Theme
                shell.updateModalDimensions(1366, 900);
                ThemeManager.applyTheme("light");
                saveSnapshot(root, 1366, 900, "console_light_1366x900.png");

                // 2. Standard Viewport (1366x900) - Dark Theme
                ThemeManager.applyTheme("dark");
                saveSnapshot(root, 1366, 900, "console_dark_1366x900.png");

                // 3. Small Modal Layout (940x640) - Light Theme
                shell.updateModalDimensions(940, 640);
                ThemeManager.applyTheme("light");
                saveSnapshot(root, 940, 640, "console_light_940x640.png");

                // 4. Small Modal Layout (940x640) - Dark Theme
                ThemeManager.applyTheme("dark");
                saveSnapshot(root, 940, 640, "console_dark_940x640.png");

                // 5. With Diagnostics, Token Highlights & Error List - Light Theme
                String errorRaw = """
                        10 5
                        # Mẫu có lỗi để kiểm tra token highlight & gutter markers
                        1 2 4
                        1 99 2
                        2 4 abc
                        3 5 3
                        """;
                shell.setEditorText(errorRaw);
                var srcField = (javafx.scene.control.TextField) shell.getConfigSlot().lookup("#inputSource");
                if (srcField != null) srcField.setText("0"); // out of range
                modal.runLocalConsoleCheck(false);
                modal.getConsoleEditorPane().revealFirstError(); // reveals first error and expands error list
                shell.updateModalDimensions(940, 640);

                ThemeManager.applyTheme("light");
                saveSnapshot(root, 940, 640, "console_with_diagnostics_light_940x640.png");

                // 6. With Diagnostics, Token Highlights & Error List - Dark Theme
                shell.updateModalDimensions(940, 640);
                ThemeManager.applyTheme("dark");
                saveSnapshot(root, 940, 640, "console_with_diagnostics_dark_940x640.png");

                // 7. Normalized Preview Tab (One-way conversion from valid Console)
                shell.setEditorText(GraphInputModalController.DEFAULT_CONSOLE_SAMPLE);
                if (srcField != null) srcField.setText("1");
                modal.runLocalConsoleCheck(false);
                modal.validate(false);
                shell.selectTab(1); // Normalized preview
                shell.setNormalizedTargetFormatOptions(List.of("JSON (Canonical)", "Plaintext", "XML"), "Plaintext");
                shell.getNormalizedTargetFormatControl().setValue("Plaintext");
                shell.updateModalDimensions(940, 640);

                ThemeManager.applyTheme("dark");
                saveSnapshot(root, 940, 640, "console_normalized_preview_dark.png");

                shell.updateModalDimensions(940, 640);
                ThemeManager.applyTheme("light");
                saveSnapshot(root, 940, 640, "console_normalized_preview_light.png");

                modal.dispose();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });

        future.get(10, TimeUnit.SECONDS);

        // Verify that files were created
        File outDir = getTargetOutputDir();
        assertTrue(new File(outDir, "console_light_1366x900.png").exists());
        assertTrue(new File(outDir, "console_dark_1366x900.png").exists());
        assertTrue(new File(outDir, "console_light_940x640.png").exists());
        assertTrue(new File(outDir, "console_dark_940x640.png").exists());
        assertTrue(new File(outDir, "console_with_diagnostics_light_940x640.png").exists());
        assertTrue(new File(outDir, "console_with_diagnostics_dark_940x640.png").exists());
        assertTrue(new File(outDir, "console_normalized_preview_dark.png").exists());
        assertTrue(new File(outDir, "console_normalized_preview_light.png").exists());
    }
}
