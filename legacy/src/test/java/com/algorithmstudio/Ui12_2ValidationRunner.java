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
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;

/**
 * UI-12.2 Typography & Content Density Refinement Validation Runner.
 * Captures the required 11-screenshot visual evidence suite:
 * - 01_login_typography.png: Login/Register standardized typography hierarchy
 * - 02_landing_typography.png: Streamlined landing workspace without redundant eyebrows
 * - 03_overview_typography.png: Clean system overview with short KPI & module copy
 * - 04_graph_typography.png: Shortest path workspace with clean header & inspector
 * - 05_cpu_typography.png: CPU scheduling workspace with clear hierarchy
 * - 06_datasets_typography.png: Dataset library with concise row copy and clean badges
 * - 07_account_typography.png: Profile & session management with direct value emphasis
 * - 08_graph_technical_input.png: Graph technical JSON input editor (13px Cascadia/Consolas)
 * - 09_cpu_technical_input.png: CPU process JSON input editor (13px Cascadia/Consolas)
 * - 10_dark_typography.png: Dark theme typography parity and technical clarity
 * - 11_compact_960.png: Compact 960x600 viewport without overcrowding
 */
public class Ui12_2ValidationRunner extends Application {

    private Stage primaryStage;
    private MainController mainController;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.primaryStage = stage;

        File outDir = new File("docs/ui/screenshots/ui12_2");
        if (!outDir.exists()) {
            outDir.mkdirs();
        }

        new Thread(() -> runCaptureSuite(outDir)).start();
    }

    private void runCaptureSuite(File outDir) {
        try {
            // STEP 1: Capture Login Typography (01_login_typography.png)
            Platform.runLater(() -> {
                try {
                    FXMLLoader loginLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                    Parent loginRoot = loginLoader.load();
                    Scene loginScene = new Scene(loginRoot, 1024, 720);
                    ThemeManager.setScene(loginScene);
                    ThemeManager.applyTheme("light");

                    primaryStage.setTitle("UI-12.2 Typography Evidence");
                    primaryStage.setScene(loginScene);
                    primaryStage.setWidth(1024);
                    primaryStage.setHeight(720);
                    primaryStage.show();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
            Thread.sleep(1200);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "01_login_typography.png")));
            Thread.sleep(600);

            // STEP 2: Authenticate and Load Main Shell
            Platform.runLater(() -> {
                try {
                    AppState.getInstance().setCurrentUser(new User("demo", "demo123", "Tài khoản Demo", "Nam", "2000-01-15"));
                    FXMLLoader mainLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    Parent mainRoot = mainLoader.load();
                    mainController = mainLoader.getController();

                    Scene mainScene = new Scene(mainRoot, 1280, 800);
                    ThemeManager.setScene(mainScene);
                    ThemeManager.applyTheme("light");

                    primaryStage.setScene(mainScene);
                    primaryStage.setWidth(1280);
                    primaryStage.setHeight(800);

                    mainController.showView("landing");
                    mainController.setSidebarState(false);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
            Thread.sleep(1200);

            // 02_landing_typography.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "02_landing_typography.png")));
            Thread.sleep(800);

            // 03_overview_typography.png
            Platform.runLater(() -> mainController.showView("overview"));
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "03_overview_typography.png")));
            Thread.sleep(800);

            // 04_graph_typography.png
            Platform.runLater(() -> mainController.showView("graph"));
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "04_graph_typography.png")));
            Thread.sleep(800);

            // 05_cpu_typography.png
            Platform.runLater(() -> mainController.showView("cpu"));
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "05_cpu_typography.png")));
            Thread.sleep(800);

            // 06_datasets_typography.png
            Platform.runLater(() -> mainController.showView("datasets"));
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "06_datasets_typography.png")));
            Thread.sleep(800);

            // 07_account_typography.png
            Platform.runLater(() -> {
                primaryStage.setWidth(1360);
                primaryStage.setHeight(860);
                mainController.showView("account");
            });
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "07_account_typography.png")));
            Thread.sleep(800);

            // 08_graph_technical_input.png: Open graph view, expand JSON pane, focus payload
            Platform.runLater(() -> {
                primaryStage.setWidth(1280);
                primaryStage.setHeight(800);
                mainController.showView("graph");
            });
            Thread.sleep(800);
            Platform.runLater(() -> {
                Scene scene = primaryStage.getScene();
                Node pane = scene.lookup(".graph-advanced-pane");
                if (pane instanceof TitledPane) {
                    ((TitledPane) pane).setExpanded(true);
                }
                Node scroll = scene.lookup(".graph-inspector-scroll");
                if (scroll instanceof javafx.scene.control.ScrollPane) {
                    ((javafx.scene.control.ScrollPane) scroll).setVvalue(0.75);
                }
                Node payloadNode = scene.lookup("#graphPayload");
                if (payloadNode != null) {
                    payloadNode.requestFocus();
                }
            });
            Thread.sleep(800);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "08_graph_technical_input.png")));
            Thread.sleep(800);

            // 09_cpu_technical_input.png: Open cpu view, focus payload
            Platform.runLater(() -> {
                mainController.showView("cpu");
            });
            Thread.sleep(800);
            Platform.runLater(() -> {
                Scene scene = primaryStage.getScene();
                Node cpuPayloadNode = scene.lookup("#cpuPayload");
                if (cpuPayloadNode != null) {
                    cpuPayloadNode.requestFocus();
                }
            });
            Thread.sleep(800);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "09_cpu_technical_input.png")));
            Thread.sleep(800);

            // 10_dark_typography.png: Switch to dark theme
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
                mainController.showView("graph");
            });
            Thread.sleep(1000);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "10_dark_typography.png")));
            Thread.sleep(800);

            // 11_compact_960.png: Compact 960x600 viewport
            Platform.runLater(() -> {
                ThemeManager.applyTheme("light");
                mainController.showView("cpu");
                primaryStage.setWidth(960);
                primaryStage.setHeight(600);
            });
            Thread.sleep(1200);
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "11_compact_960.png")));
            Thread.sleep(1000);

            System.out.println("ALL_CAPTURES_COMPLETED_SUCCESSFULLY");
            Platform.runLater(() -> primaryStage.close());
        } catch (Exception e) {
            e.printStackTrace();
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
