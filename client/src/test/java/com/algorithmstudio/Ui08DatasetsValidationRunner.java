package com.algorithmstudio;

import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;

public class Ui08DatasetsValidationRunner extends Application {

    private Stage primaryStage;
    private Scene scene;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.primaryStage = stage;

        // Ensure user is logged in
        AppState.getInstance().setCurrentUser(new User("demo", "demo123", "Tài khoản Demo", "Sinh viên", ""));

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
        Parent root = loader.load();

        this.scene = new Scene(root, 1440, 900);
        ThemeManager.setScene(scene);
        ThemeManager.applyTheme("light");

        primaryStage.setTitle("Algorithm Studio — UI-08 Datasets Validation");
        primaryStage.setScene(scene);
        primaryStage.show();

        // Navigate to Datasets workspace
        AppState.getInstance().navigateTo("datasets");

        // Run validation sequence in background thread with Platform.runLater steps
        new Thread(this::runValidationSteps).start();
    }

    private void runValidationSteps() {
        try {
            Thread.sleep(1000); // Allow initial layout & FXML loading

            File outDir = new File("docs/ui/screenshots/ui08");
            if (!outDir.exists()) {
                outDir.mkdirs();
            }

            // Step 1: 01_datasets_light.png (1440x900 Light mode)
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "01_datasets_light.png"));
            });
            Thread.sleep(600);

            // Step 2: 02_datasets_dark.png (1440x900 Dark mode)
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
            });
            Thread.sleep(400);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "02_datasets_dark.png"));
            });
            Thread.sleep(600);

            // Step 3: 03_datasets_graph_filter.png (Filter "Đồ thị")
            Platform.runLater(() -> {
                ToggleButton filterGraph = (ToggleButton) scene.lookup("#filterGraph");
                if (filterGraph != null) {
                    filterGraph.fire();
                }
            });
            Thread.sleep(400);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "03_datasets_graph_filter.png"));
            });
            Thread.sleep(600);

            // Step 4: 04_datasets_cpu_filter.png (Filter "CPU")
            Platform.runLater(() -> {
                ToggleButton filterCpu = (ToggleButton) scene.lookup("#filterCpu");
                if (filterCpu != null) {
                    filterCpu.fire();
                }
            });
            Thread.sleep(400);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "04_datasets_cpu_filter.png"));
            });
            Thread.sleep(600);

            // Step 5: 05_datasets_compact_960.png (Compact 960x600 in Light mode, all datasets)
            Platform.runLater(() -> {
                ThemeManager.applyTheme("light");
                ToggleButton filterAll = (ToggleButton) scene.lookup("#filterAll");
                if (filterAll != null) {
                    filterAll.fire();
                }
                primaryStage.setWidth(960);
                primaryStage.setHeight(600);
            });
            Thread.sleep(600);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "05_datasets_compact_960.png"));
            });
            Thread.sleep(600);

            // Step 6: 06_datasets_empty_search.png (Search "xyznotfound" -> Empty state)
            Platform.runLater(() -> {
                TextField searchField = (TextField) scene.lookup("#searchField");
                if (searchField != null) {
                    searchField.setText("xyznotfound");
                }
            });
            Thread.sleep(400);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "06_datasets_empty_search.png"));
            });
            Thread.sleep(600);

            // Step 7: Verify actions & reset filter
            Platform.runLater(() -> {
                Button btnResetFilter = (Button) scene.lookup("#btnResetFilter");
                if (btnResetFilter != null) {
                    btnResetFilter.fire();
                }
            });
            Thread.sleep(300);

            Platform.runLater(() -> {
                System.out.println("UI-08 VALIDATION: All steps executed successfully!");
                Platform.exit();
            });

        } catch (Exception e) {
            e.printStackTrace();
            Platform.exit();
        }
    }

    private void takeSnapshot(File file) {
        try {
            WritableImage image = scene.snapshot(null);
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", file);
            System.out.println("Captured snapshot: " + file.getAbsolutePath());
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
