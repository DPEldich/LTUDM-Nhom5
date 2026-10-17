package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.AfterAll;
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

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Visual verification test for TQ-01:
 * Captures high-fidelity rendered screenshots of Overview tab to project target directory:
 * 1. Desktop Light (1366x900)
 * 2. Desktop Dark (1366x900)
 * 3. Compact Window (960x600) with auto-collapsed sidebar
 * 4. Compact Window (1000x680) with manually expanded sidebar (demonstrating responsive card stacking)
 */
public class OverviewVisualCaptureTest {

    private static final List<Throwable> uncaughtExceptions = new CopyOnWriteArrayList<>();
    private static Thread.UncaughtExceptionHandler previousHandler;

    private static final String TARGET_DIR = System.getProperty("visual.capture.output.dir", "target/screenshots/tq-01");

    @BeforeAll
    static void setupFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> uncaughtExceptions.add(e));

        File outDir = new File(TARGET_DIR);
        if (!outDir.exists()) {
            boolean created = outDir.mkdirs();
            assertTrue(created || outDir.exists(), "Target screenshot directory must exist or be created: " + outDir.getAbsolutePath());
        }
    }

    @AfterAll
    static void cleanup() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler);
    }

    private void saveSnapshot(Parent root, int width, int height, String filename) throws IOException {
        root.resizeRelocate(0, 0, width, height);
        root.applyCss();
        root.layout();

        SnapshotParameters params = new SnapshotParameters();
        WritableImage snapshot = root.snapshot(params, null);

        File targetFile = new File(TARGET_DIR, filename);
        boolean written = ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", targetFile);
        if (!written) {
            throw new IOException("Failed to write PNG image to " + targetFile.getAbsolutePath());
        }
        System.out.println("Saved visual verification snapshot: " + targetFile.getAbsolutePath());
    }

    @Test
    @DisplayName("Visual Capture: Desktop Light, Desktop Dark, Compact 960x600, and Stacked Layout")
    void captureOverviewScreenshots() throws Exception {
        CompletableFuture<Void> captureFuture = new CompletableFuture<>();

        Platform.runLater(() -> {
            MainController mainCtrl = null;
            User origUser = AppState.getInstance().getCurrentUser();
            String origTheme = AppState.getInstance().getCurrentTheme();
            boolean origSidebar = AppState.getInstance().isSidebarCollapsed();

            try {
                // Ensure logged in state for shell view
                AppState.getInstance().setCurrentUser(new User("demouser", "", "Demo User", "other", null));
                AppState.getInstance().setCurrentTheme("light");

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                mainCtrl = loader.getController();

                Scene scene = new Scene(root, 1366, 900);
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");

                mainCtrl.showView("overview");

                // 1. Capture Desktop Light (1366x900)
                mainCtrl.setSidebarState(false);
                saveSnapshot(root, 1366, 900, "01_overview_desktop_light_1366x900.png");

                // 2. Capture Desktop Dark (1366x900)
                AppState.getInstance().setCurrentTheme("dark");
                ThemeManager.applyTheme("dark");
                saveSnapshot(root, 1366, 900, "02_overview_desktop_dark_1366x900.png");

                // 3. Capture Compact Window (960x600) with auto-collapsed sidebar
                AppState.getInstance().setCurrentTheme("light");
                ThemeManager.applyTheme("light");
                mainCtrl.setSidebarState(true);
                saveSnapshot(root, 960, 600, "03_overview_compact_light_960x600.png");

                // 4. Capture Compact Window (1000x680) with manually expanded sidebar (demonstrating responsive vertical stacking)
                mainCtrl.setSidebarState(false);
                saveSnapshot(root, 1000, 680, "04_overview_stacked_sidebar_expanded_1000x680.png");
                OverviewController ovCtrl = (OverviewController) mainCtrl.getController("overview");
                assertTrue(ovCtrl.isLayoutStacked(), "Compact layout must stack automatically with an expanded sidebar");

                captureFuture.complete(null);
            } catch (Throwable t) {
                captureFuture.completeExceptionally(t);
            } finally {
                if (mainCtrl != null) {
                    mainCtrl.disposePermanently();
                }
                AppState.getInstance().setCurrentUser(origUser);
                AppState.getInstance().setCurrentTheme(origTheme);
                AppState.getInstance().setSidebarCollapsed(origSidebar);
            }
        });

        captureFuture.get(15, TimeUnit.SECONDS);
    }
}
