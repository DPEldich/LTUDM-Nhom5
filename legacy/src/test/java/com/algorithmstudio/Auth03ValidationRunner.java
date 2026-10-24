package com.algorithmstudio;

import com.algorithmstudio.controller.LoginController;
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

public class Auth03ValidationRunner extends Application {

    private Stage primaryStage;
    private Parent root;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.primaryStage = stage;
        File outDir = new File("docs/ui/screenshots/auth03");
        if (!outDir.exists()) {
            outDir.mkdirs();
        }

        new Thread(() -> runSuite(outDir)).start();
    }

    private void runSuite(File outDir) {
        try {
            // Setup Root
            Platform.runLater(() -> {
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                    root = loader.load();
                    Scene scene = new Scene(root, 1366, 768);
                    ThemeManager.setScene(scene);
                    ThemeManager.applyTheme("light");
                    primaryStage.setTitle("Algorithm Studio — AUTH-03 Validation");
                    primaryStage.setScene(scene);
                    primaryStage.show();
                    
                    scene.heightProperty().addListener((obs, oldVal, newVal) -> {
                        if (newVal.doubleValue() < App.AUTH_COMPACT_HEIGHT_THRESHOLD) {
                            if (!root.getStyleClass().contains("compact-height")) {
                                root.getStyleClass().add("compact-height");
                            }
                        } else {
                            root.getStyleClass().remove("compact-height");
                        }
                    });
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
            Thread.sleep(1500);

            // 01_1366x768_login.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "01_1366x768_login.png")));
            Thread.sleep(800);

            // Switch to register
            Platform.runLater(() -> {
                javafx.scene.control.Button tabRegister = (javafx.scene.control.Button) primaryStage.getScene().lookup("#tabRegister");
                if(tabRegister != null) tabRegister.fire();
            });
            Thread.sleep(1000);

            // 02_1366x768_register.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "02_1366x768_register.png")));
            Thread.sleep(800);

            // Switch back to login, resize 1920x1080
            Platform.runLater(() -> {
                javafx.scene.control.Button tabLogin = (javafx.scene.control.Button) primaryStage.getScene().lookup("#tabLogin");
                if(tabLogin != null) tabLogin.fire();
                primaryStage.getScene().getWindow().setWidth(1920);
                primaryStage.getScene().getWindow().setHeight(1080);
            });
            Thread.sleep(1000);

            // 03_1920x1080_login.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "03_1920x1080_login.png")));
            Thread.sleep(800);

            // Switch to register
            Platform.runLater(() -> {
                javafx.scene.control.Button tabRegister = (javafx.scene.control.Button) primaryStage.getScene().lookup("#tabRegister");
                if(tabRegister != null) tabRegister.fire();
            });
            Thread.sleep(1000);

            // 04_1920x1080_register.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "04_1920x1080_register.png")));
            Thread.sleep(800);

            // Switch to login, resize 2560x1440
            Platform.runLater(() -> {
                javafx.scene.control.Button tabLogin = (javafx.scene.control.Button) primaryStage.getScene().lookup("#tabLogin");
                if(tabLogin != null) tabLogin.fire();
                primaryStage.getScene().getWindow().setWidth(2560);
                primaryStage.getScene().getWindow().setHeight(1440);
            });
            Thread.sleep(1000);

            // 05_2560x1440_login.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "05_2560x1440_login.png")));
            Thread.sleep(800);

            // Compact mode 720x480 login
            Platform.runLater(() -> {
                primaryStage.getScene().getWindow().setWidth(720);
                primaryStage.getScene().getWindow().setHeight(480);
            });
            Thread.sleep(1000);

            // 06_compact_login.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "06_compact_login.png")));
            Thread.sleep(800);

            // Compact mode register
            Platform.runLater(() -> {
                javafx.scene.control.Button tabRegister = (javafx.scene.control.Button) primaryStage.getScene().lookup("#tabRegister");
                if(tabRegister != null) tabRegister.fire();
            });
            Thread.sleep(1000);

            // 07_compact_register.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "07_compact_register.png")));
            Thread.sleep(800);

            // Compact dark mode
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
            });
            Thread.sleep(1000);

            // 08_compact_dark.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "08_compact_dark.png")));
            Thread.sleep(800);


            System.out.println("AUTH03_VALIDATION_COMPLETED_SUCCESSFULLY");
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
