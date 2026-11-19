package com.algorithmstudio;

import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;

/**
 * UI-12 Visual QA & Cross-Screen Polish Validation Runner.
 * Generates the full 14-screenshot visual evidence suite:
 * - Light and Dark theme parity across all screens
 * - Dialog presentation in both themes
 * - Viewport bounds at 960x600 compact and 1920x1080 full HD
 */
public class Ui12VisualQaValidationRunner extends Application {

    private Stage primaryStage;
    private Scene mainScene;
    private MainController mainController;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.primaryStage = stage;

        // Set authenticated test user
        AppState.getInstance().setCurrentUser(new User("demo", "demo123", "Tài khoản Demo", "Nam", "2000-01-15"));

        File outDir = new File("docs/ui/screenshots/ui12");
        if (!outDir.exists()) {
            outDir.mkdirs();
        }

        // Start validation thread
        new Thread(() -> runVisualSuite(outDir)).start();
    }

    private void runVisualSuite(File outDir) {
        try {
            // -------------------------------------------------------------
            // 1. 01_login_light.png — Standalone Login Screen (Light)
            // -------------------------------------------------------------
            Platform.runLater(() -> {
                try {
                    FXMLLoader loginLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                    Parent loginRoot = loginLoader.load();
                    Scene loginScene = new Scene(loginRoot, 440, 580);
                    ThemeManager.setScene(loginScene);
                    ThemeManager.applyTheme("light");
                    primaryStage.setTitle("Algorithm Studio — Login QA");
                    primaryStage.setScene(loginScene);
                    primaryStage.setWidth(440);
                    primaryStage.setHeight(580);
                    primaryStage.show();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
            Thread.sleep(1200);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "01_login_light.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // Initialize Main Shell for remaining tests
            // -------------------------------------------------------------
            Platform.runLater(() -> {
                try {
                    FXMLLoader mainLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    Parent mainRoot = mainLoader.load();
                    this.mainController = mainLoader.getController();

                    this.mainScene = new Scene(mainRoot, 1280, 800);
                    ThemeManager.setScene(mainScene);
                    ThemeManager.applyTheme("light");

                    primaryStage.setTitle("Algorithm Studio — UI-12 Visual QA Suite");
                    primaryStage.setScene(mainScene);
                    primaryStage.setWidth(1280);
                    primaryStage.setHeight(800);
                    primaryStage.centerOnScreen();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
            Thread.sleep(1000);

            // -------------------------------------------------------------
            // 2. 02_shell_landing_light.png — Landing Screen (Light)
            // -------------------------------------------------------------
            Platform.runLater(() -> AppState.getInstance().navigateTo("landing"));
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "02_shell_landing_light.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // 3. 03_overview_light.png — Overview Screen (Light)
            // -------------------------------------------------------------
            Platform.runLater(() -> AppState.getInstance().navigateTo("overview"));
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "03_overview_light.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // 4. 04_graph_light.png — Graph Workspace (Light)
            // -------------------------------------------------------------
            Platform.runLater(() -> AppState.getInstance().navigateTo("graph"));
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "04_graph_light.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // 5. 05_cpu_light.png — CPU Scheduling Workspace (Light)
            // -------------------------------------------------------------
            Platform.runLater(() -> AppState.getInstance().navigateTo("cpu"));
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "05_cpu_light.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // 6. 06_datasets_light.png — Datasets Catalog (Light)
            // -------------------------------------------------------------
            Platform.runLater(() -> AppState.getInstance().navigateTo("datasets"));
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "06_datasets_light.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // 7. 07_account_light.png — Account Settings (Light)
            // -------------------------------------------------------------
            Platform.runLater(() -> AppState.getInstance().navigateTo("account"));
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "07_account_light.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // 8. 08_graph_dark.png — Graph Workspace (Dark)
            // -------------------------------------------------------------
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
                AppState.getInstance().navigateTo("graph");
            });
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "08_graph_dark.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // 9. 09_cpu_dark.png — CPU Scheduling Workspace (Dark)
            // -------------------------------------------------------------
            Platform.runLater(() -> AppState.getInstance().navigateTo("cpu"));
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "09_cpu_dark.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // 10. 10_account_dark.png — Account Settings (Dark)
            // -------------------------------------------------------------
            Platform.runLater(() -> AppState.getInstance().navigateTo("account"));
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "10_account_dark.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // 11. 11_dialog_light.png — Update Profile Dialog (Light)
            // -------------------------------------------------------------
            Platform.runLater(() -> {
                ThemeManager.applyTheme("light");
                mainController.openUpdateModal();
            });
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "11_dialog_light.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // 12. 12_dialog_dark.png — Update Profile Dialog (Dark)
            // -------------------------------------------------------------
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
            });
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "12_dialog_dark.png")));
            Thread.sleep(500);

            // Close modal & return to Light
            Platform.runLater(() -> {
                mainController.closeModal();
                ThemeManager.applyTheme("light");
            });
            Thread.sleep(400);

            // -------------------------------------------------------------
            // 13. 13_compact_960.png — Compact Viewport 960x600 (Light)
            // -------------------------------------------------------------
            Platform.runLater(() -> {
                AppState.getInstance().navigateTo("overview");
                primaryStage.setWidth(960);
                primaryStage.setHeight(600);
            });
            Thread.sleep(800);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "13_compact_960.png")));
            Thread.sleep(500);

            // -------------------------------------------------------------
            // 14. 14_fullhd_1920.png — Full HD Viewport 1920x1080 (Light)
            // -------------------------------------------------------------
            Platform.runLater(() -> {
                AppState.getInstance().navigateTo("cpu");
                primaryStage.setWidth(1920);
                primaryStage.setHeight(1080);
            });
            Thread.sleep(800);
            Platform.runLater(() -> takeSnapshot(mainScene, new File(outDir, "14_fullhd_1920.png")));
            Thread.sleep(500);

            System.out.println("UI-12 Visual QA Suite completed successfully with 14 snapshots.");
            Platform.runLater(() -> primaryStage.close());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void takeSnapshot(Scene scene, File destination) {
        try {
            WritableImage image = scene.snapshot(null);
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", destination);
            System.out.println("Saved: " + destination.getName());
        } catch (IOException e) {
            System.err.println("Snapshot failed for " + destination.getName() + ": " + e.getMessage());
        }
    }
}
