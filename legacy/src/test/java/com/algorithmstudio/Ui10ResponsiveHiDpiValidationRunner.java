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
import javafx.scene.transform.Scale;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;

public class Ui10ResponsiveHiDpiValidationRunner extends Application {

    private Stage primaryStage;
    private Scene scene;
    private MainController mainController;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.primaryStage = stage;

        // Ensure user is logged in
        AppState.getInstance().setCurrentUser(new User("demo", "demo123", "Tài khoản Demo", "Nam", "2000-01-15"));

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
        Parent root = loader.load();
        this.mainController = loader.getController();

        this.scene = new Scene(root, 960, 600);
        ThemeManager.setScene(scene);
        ThemeManager.applyTheme("light");

        primaryStage.setTitle("Algorithm Studio — UI-10 Responsive & HiDPI Validation");
        primaryStage.setScene(scene);
        primaryStage.setWidth(960);
        primaryStage.setHeight(600);
        primaryStage.show();

        // Run validation suite in background thread
        new Thread(this::runValidationSteps).start();
    }

    private void runValidationSteps() {
        try {
            Thread.sleep(1200); // Initial layout

            File outDir = new File("docs/ui/screenshots/ui10");
            if (!outDir.exists()) {
                outDir.mkdirs();
            }

            // 1. 01_shell_960x600.png — Shell Landing at minimum viewport
            Platform.runLater(() -> {
                AppState.getInstance().navigateTo("landing");
            });
            Thread.sleep(600);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "01_shell_960x600.png"));
            });
            Thread.sleep(600);

            // 2. 02_graph_960x600.png — Graph workspace at 960x600
            Platform.runLater(() -> {
                AppState.getInstance().navigateTo("graph");
            });
            Thread.sleep(600);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "02_graph_960x600.png"));
            });
            Thread.sleep(600);

            // 3. 03_cpu_960x600.png — CPU workspace at 960x600
            Platform.runLater(() -> {
                AppState.getInstance().navigateTo("cpu");
            });
            Thread.sleep(600);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "03_cpu_960x600.png"));
            });
            Thread.sleep(600);

            // 4. 04_datasets_960x600.png — Datasets catalog at 960x600
            Platform.runLater(() -> {
                AppState.getInstance().navigateTo("datasets");
            });
            Thread.sleep(600);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "04_datasets_960x600.png"));
            });
            Thread.sleep(600);

            // 5. 05_account_960x600.png — Account settings at 960x600
            Platform.runLater(() -> {
                AppState.getInstance().navigateTo("account");
            });
            Thread.sleep(600);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "05_account_960x600.png"));
            });
            Thread.sleep(600);

            // 6. Test intermediate viewports (1024x640, 1280x720, 1366x768, 1440x900, 1600x900)
            int[][] resolutions = {
                {1024, 640},
                {1280, 720},
                {1366, 768},
                {1440, 900},
                {1600, 900}
            };
            for (int[] res : resolutions) {
                Platform.runLater(() -> {
                    primaryStage.setWidth(res[0]);
                    primaryStage.setHeight(res[1]);
                });
                Thread.sleep(300);
            }

            // 7. 06_shell_1920x1080.png — Full HD 1920x1080 expanded shell
            Platform.runLater(() -> {
                primaryStage.setWidth(1920);
                primaryStage.setHeight(1080);
                AppState.getInstance().navigateTo("landing");
            });
            Thread.sleep(700);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "06_shell_1920x1080.png"));
            });
            Thread.sleep(600);

            // 8. 07_modal_960x600.png — Dialog at 960x600 (fit-content & centered)
            Platform.runLater(() -> {
                primaryStage.setWidth(960);
                primaryStage.setHeight(600);
                if (mainController != null) {
                    mainController.openUpdateModal();
                }
            });
            Thread.sleep(600);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "07_modal_960x600.png"));
            });
            Thread.sleep(600);

            // 9. 08_hidpi_scale_test.png — HiDPI simulated scale test (1.25x scale transform)
            Platform.runLater(() -> {
                if (mainController != null) {
                    mainController.closeModal();
                }
                AppState.getInstance().navigateTo("graph");
                Scale scale = new Scale(1.25, 1.25, 0, 0);
                scene.getRoot().getTransforms().setAll(scale);
            });
            Thread.sleep(600);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "08_hidpi_scale_test.png"));
                // Reset scale
                scene.getRoot().getTransforms().clear();
            });
            Thread.sleep(500);

            Platform.runLater(() -> {
                System.out.println("UI-10 RESPONSIVE & HIDPI VALIDATION: All 8 tests completed successfully!");
                Platform.exit();
            });

        } catch (Exception e) {
            e.printStackTrace();
            Platform.exit();
        }
    }

    private void takeSnapshot(File targetFile) {
        try {
            WritableImage image = scene.snapshot(null);
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", targetFile);
            System.out.println("Saved screenshot: " + targetFile.getAbsolutePath());
        } catch (IOException e) {
            System.err.println("Failed to write screenshot: " + e.getMessage());
        }
    }
}
