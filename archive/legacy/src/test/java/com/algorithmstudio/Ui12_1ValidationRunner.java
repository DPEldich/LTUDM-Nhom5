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
 * UI-12.1 Visual QA & Corrective Pass Validation Runner.
 * Captures the required 7-screenshot visual evidence suite:
 * - 01_sidebar_light.png: Modern single sidebar expanded (Light mode)
 * - 02_sidebar_dark.png: Modern single sidebar expanded (Dark mode)
 * - 03_sidebar_compact.png: Collapsed icon rail (56px) with tooltips / active states
 * - 04_cpu_input_light.png: Widened CPU inspector (352px) with full algorithm labels (Light)
 * - 05_cpu_input_dark.png: Widened CPU inspector with full algorithm labels (Dark)
 * - 06_account_wide.png: Balanced 2-column Account layout on wide screen (1440x900)
 * - 07_account_compact.png: Stacked Account layout on compact screen (960x600)
 */
public class Ui12_1ValidationRunner extends Application {

    private Stage primaryStage;
    private MainController mainController;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.primaryStage = stage;

        // Set authenticated user
        AppState.getInstance().setCurrentUser(new User("demo", "demo123", "Tài khoản Demo", "Nam", "2000-01-15"));

        File outDir = new File("docs/ui/screenshots/ui12_1");
        if (!outDir.exists()) {
            outDir.mkdirs();
        }

        new Thread(() -> runCaptureSuite(outDir)).start();
    }

    private void runCaptureSuite(File outDir) {
        try {
            // Load main workspace
            Platform.runLater(() -> {
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    Parent root = loader.load();
                    mainController = loader.getController();

                    Scene scene = new Scene(root, 1280, 800);
                    ThemeManager.setScene(scene);
                    ThemeManager.applyTheme("light");

                    primaryStage.setTitle("UI-12.1 Visual QA Evidence");
                    primaryStage.setScene(scene);
                    primaryStage.setWidth(1280);
                    primaryStage.setHeight(800);
                    primaryStage.show();

                    mainController.showView("overview");
                    mainController.setSidebarState(false);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
            Thread.sleep(1200);

            // 1. 01_sidebar_light.png (Desktop Sidebar Light)
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "01_sidebar_light.png")));
            Thread.sleep(800);

            // 2. 02_sidebar_dark.png (Desktop Sidebar Dark)
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
                mainController.showView("landing");
            });
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "02_sidebar_dark.png")));
            Thread.sleep(800);

            // 3. 03_sidebar_compact.png (Compact Sidebar 56px)
            Platform.runLater(() -> {
                ThemeManager.applyTheme("light");
                mainController.setSidebarState(true);
            });
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "03_sidebar_compact.png")));
            Thread.sleep(800);

            // 4. 04_cpu_input_light.png (CPU Inspector Light - 352px, full algorithm labels, tall JSON)
            Platform.runLater(() -> {
                mainController.setSidebarState(false);
                mainController.showView("cpu");
                primaryStage.setWidth(1280);
                primaryStage.setHeight(820);
            });
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "04_cpu_input_light.png")));
            Thread.sleep(800);

            // 5. 05_cpu_input_dark.png (CPU Inspector Dark)
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
            });
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "05_cpu_input_dark.png")));
            Thread.sleep(800);

            // 6. 06_account_wide.png (Account 2-column layout on wide screen - Light)
            Platform.runLater(() -> {
                ThemeManager.applyTheme("light");
                mainController.showView("account");
                primaryStage.setWidth(1440);
                primaryStage.setHeight(900);
            });
            Thread.sleep(1200);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "06_account_wide.png")));
            Thread.sleep(800);

            // 7. 07_account_compact.png (Account stacked layout on compact screen - 960x600)
            Platform.runLater(() -> {
                primaryStage.setWidth(960);
                primaryStage.setHeight(600);
            });
            Thread.sleep(1200);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "07_account_compact.png")));
            Thread.sleep(800);

            Platform.runLater(() -> {
                System.out.println("ALL UI-12.1 SCREENSHOTS CAPTURED SUCCESSFULLY IN " + outDir.getAbsolutePath());
                primaryStage.close();
            });

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void takeSnapshot(Scene scene, File targetFile) {
        if (scene == null) return;
        WritableImage image = scene.snapshot(null);
        try {
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", targetFile);
            System.out.println("Saved snapshot: " + targetFile.getName());
        } catch (IOException e) {
            System.err.println("Failed to write snapshot " + targetFile.getAbsolutePath() + ": " + e.getMessage());
        }
    }
}
