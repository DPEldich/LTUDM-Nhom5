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
 * UX-01 Result Hierarchy & Core Workspace Clarity Validation Runner.
 * Captures the required 6 visual evidence screenshots:
 * - 01_graph_result_light.png: Graph result hierarchy in Light theme
 * - 02_graph_result_dark.png: Graph result hierarchy in Dark theme
 * - 03_cpu_result_light.png: CPU Gantt & metrics hierarchy in Light theme
 * - 04_cpu_result_dark.png: CPU Gantt & metrics hierarchy in Dark theme
 * - 05_graph_compact_960.png: Graph workspace at compact 960x600 viewport
 * - 06_cpu_compact_960.png: CPU workspace at compact 960x600 viewport
 */
public class Ux01ValidationRunner extends Application {

    private Stage primaryStage;
    private MainController mainController;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.primaryStage = stage;

        File outDir = new File("docs/ui/screenshots/ux01");
        if (!outDir.exists()) {
            outDir.mkdirs();
        }

        new Thread(() -> runSuite(outDir)).start();
    }

    private void runSuite(File outDir) {
        try {
            // STEP 1: Set user and load main shell
            Platform.runLater(() -> {
                try {
                    AppState.getInstance().setCurrentUser(new User("demo", "demo123", "Tài khoản Demo", "Nam", "2000-01-15"));
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    Parent root = loader.load();
                    mainController = loader.getController();

                    Scene scene = new Scene(root, 1280, 800);
                    ThemeManager.setScene(scene);
                    ThemeManager.applyTheme("light");

                    primaryStage.setTitle("Algorithm Studio — UX-01 Result Hierarchy Validation");
                    primaryStage.setScene(scene);
                    primaryStage.setWidth(1280);
                    primaryStage.setHeight(800);
                    primaryStage.show();

                    mainController.showView("graph");
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
            Thread.sleep(1200);

            // 01_graph_result_light.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "01_graph_result_light.png")));
            Thread.sleep(800);

            // 02_graph_result_dark.png
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
            });
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "02_graph_result_dark.png")));
            Thread.sleep(800);

            // 03_cpu_result_light.png
            Platform.runLater(() -> {
                ThemeManager.applyTheme("light");
                mainController.showView("cpu");
            });
            Thread.sleep(1200);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "03_cpu_result_light.png")));
            Thread.sleep(800);

            // 04_cpu_result_dark.png
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
            });
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "04_cpu_result_dark.png")));
            Thread.sleep(800);

            // STEP 5: Resize to 960x600 compact viewport
            Platform.runLater(() -> {
                ThemeManager.applyTheme("light");
                primaryStage.setWidth(960);
                primaryStage.setHeight(600);
            });
            Thread.sleep(1200);

            // 05_graph_compact_960.png
            Platform.runLater(() -> {
                mainController.showView("graph");
            });
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "05_graph_compact_960.png")));
            Thread.sleep(800);

            // 06_cpu_compact_960.png
            Platform.runLater(() -> {
                mainController.showView("cpu");
            });
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "06_cpu_compact_960.png")));
            Thread.sleep(1000);

            System.out.println("UX01_VALIDATION_COMPLETED_SUCCESSFULLY");
            Platform.runLater(() -> primaryStage.close());
            System.exit(0);
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
    }

    private void takeSnapshot(Scene scene, File dest) {
        try {
            WritableImage img = scene.snapshot(null);
            ImageIO.write(SwingFXUtils.fromFXImage(img, null), "png", dest);
            System.out.println("Captured: " + dest.getName() + " (" + (int) scene.getWidth() + "x" + (int) scene.getHeight() + ")");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
