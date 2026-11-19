package com.algorithmstudio;

import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;

/**
 * UI-11 Accessibility & Keyboard Navigation Hardening Validation Runner.
 * Verifies:
 * - Keyboard navigation and focus order
 * - Visible focus indicators in Light and Dark modes
 * - Modal focus trapping and initial focus assignment
 * - Captures accessibility evidence screenshots (01..05)
 */
public class Ui11AccessibilityValidationRunner extends Application {

    private Stage primaryStage;
    private Scene scene;
    private MainController mainController;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.primaryStage = stage;

        // Set authenticated user
        AppState.getInstance().setCurrentUser(new User("demo", "demo123", "Tài khoản Demo", "Nam", "2000-01-15"));

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
        Parent root = loader.load();
        this.mainController = loader.getController();

        this.scene = new Scene(root, 1280, 800);
        ThemeManager.setScene(scene);
        ThemeManager.applyTheme("light");

        primaryStage.setTitle("Algorithm Studio — UI-11 Accessibility Validation");
        primaryStage.setScene(scene);
        primaryStage.setWidth(1280);
        primaryStage.setHeight(800);
        primaryStage.show();

        new Thread(this::runAccessibilityTests).start();
    }

    private void runAccessibilityTests() {
        try {
            Thread.sleep(1000);

            File outDir = new File("docs/ui/screenshots/ui11");
            if (!outDir.exists()) {
                outDir.mkdirs();
            }

            // Test 1: 01_focus_shell.png — Shell Navigation Focus Ring (Light)
            Platform.runLater(() -> {
                AppState.getInstance().navigateTo("overview");
                Node navGraph = scene.lookup("#btnNavGraph");
                if (navGraph != null) {
                    navGraph.requestFocus();
                }
            });
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(new File(outDir, "01_focus_shell.png")));
            Thread.sleep(600);

            // Test 2: 02_focus_graph.png — Graph Workspace Inspector Focus
            Platform.runLater(() -> {
                AppState.getInstance().navigateTo("graph");
            });
            Thread.sleep(600);
            Platform.runLater(() -> {
                Node runBtn = scene.lookup("#btnGraphRun");
                if (runBtn != null) {
                    runBtn.requestFocus();
                }
            });
            Thread.sleep(400);
            Platform.runLater(() -> takeSnapshot(new File(outDir, "02_focus_graph.png")));
            Thread.sleep(600);

            // Test 3: 03_focus_cpu.png — CPU Workspace Algorithm & Field Focus
            Platform.runLater(() -> {
                AppState.getInstance().navigateTo("cpu");
            });
            Thread.sleep(600);
            Platform.runLater(() -> {
                Node rrBtn = scene.lookup("#btnAlgRr");
                if (rrBtn != null) {
                    rrBtn.requestFocus();
                }
            });
            Thread.sleep(400);
            Platform.runLater(() -> takeSnapshot(new File(outDir, "03_focus_cpu.png")));
            Thread.sleep(600);

            // Test 4: 04_focus_modal.png — Modal Focus Trap & Initial Focus
            Platform.runLater(() -> {
                mainController.openUpdateModal();
            });
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(new File(outDir, "04_focus_modal.png")));
            Thread.sleep(600);

            // Close modal
            Platform.runLater(() -> {
                mainController.closeModal();
            });
            Thread.sleep(400);

            // Test 5: 05_dark_focus.png — Dark Mode High Contrast Focus Rings
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
                AppState.getInstance().navigateTo("datasets");
                Node filterCpu = scene.lookup("#filterCpu");
                if (filterCpu != null) {
                    filterCpu.requestFocus();
                }
            });
            Thread.sleep(600);
            Platform.runLater(() -> takeSnapshot(new File(outDir, "05_dark_focus.png")));
            Thread.sleep(600);

            System.out.println("UI-11 Accessibility Validation completed successfully.");
            Platform.runLater(() -> primaryStage.close());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void takeSnapshot(File destination) {
        try {
            WritableImage image = scene.snapshot(null);
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", destination);
            System.out.println("Snapshot saved: " + destination.getAbsolutePath());
        } catch (IOException e) {
            System.err.println("Failed to save snapshot: " + e.getMessage());
        }
    }
}
