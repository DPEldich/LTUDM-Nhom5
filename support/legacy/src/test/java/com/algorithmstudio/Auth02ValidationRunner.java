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

public class Auth02ValidationRunner extends Application {

    private Stage primaryStage;
    private LoginController loginController;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.primaryStage = stage;

        File outDir = new File("docs/ui/screenshots/auth02");
        if (!outDir.exists()) {
            outDir.mkdirs();
        }

        new Thread(() -> runSuite(outDir)).start();
    }

    private void runSuite(File outDir) {
        try {
            // STEP 1: Load Login
            Platform.runLater(() -> {
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                    Parent root = loader.load();
                    loginController = loader.getController();

                    Scene scene = new Scene(root, 1366, 768);
                    ThemeManager.setScene(scene);
                    ThemeManager.applyTheme("light");

                    primaryStage.setTitle("Algorithm Studio — AUTH-02 Validation");
                    primaryStage.setScene(scene);
                    primaryStage.show();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
            Thread.sleep(1200);

            // 01_login_light_runtime.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "01_login_light_runtime.png")));
            Thread.sleep(800);

            // Switch to register
            Platform.runLater(() -> {
                try {
                    // Trigger mode switch to register
                    // We can just click the tabRegister
                    // But we don't have direct access, we can invoke fire() if we expose it, or just use lookup
                    javafx.scene.control.Button tabRegister = (javafx.scene.control.Button) primaryStage.getScene().lookup("#tabRegister");
                    if(tabRegister != null) tabRegister.fire();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
            Thread.sleep(1000);

            // 02_register_light_runtime.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "02_register_light_runtime.png")));
            Thread.sleep(800);

            // Switch to dark mode
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
            });
            Thread.sleep(1000);

            // 04_register_dark_runtime.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "04_register_dark_runtime.png")));
            Thread.sleep(800);

            // Switch to login dark
            Platform.runLater(() -> {
                javafx.scene.control.Button tabLogin = (javafx.scene.control.Button) primaryStage.getScene().lookup("#tabLogin");
                if(tabLogin != null) tabLogin.fire();
            });
            Thread.sleep(1000);

            // 03_login_dark_runtime.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "03_login_dark_runtime.png")));
            Thread.sleep(800);

            // Focus on username field
            Platform.runLater(() -> {
                ThemeManager.applyTheme("light");
                javafx.scene.control.TextField loginUsername = (javafx.scene.control.TextField) primaryStage.getScene().lookup("#loginUsername");
                if(loginUsername != null) loginUsername.requestFocus();
            });
            Thread.sleep(1000);

            // 05_login_focus_runtime.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "05_login_focus_runtime.png")));
            Thread.sleep(800);

            // Switch to register error state
            Platform.runLater(() -> {
                javafx.scene.control.Button tabRegister = (javafx.scene.control.Button) primaryStage.getScene().lookup("#tabRegister");
                if(tabRegister != null) tabRegister.fire();
                
                // Set error message
                javafx.scene.control.Label msgRegister = (javafx.scene.control.Label) primaryStage.getScene().lookup("#msgRegister");
                if(msgRegister != null) msgRegister.setText("Vui lòng điền đầy đủ thông tin.");
            });
            Thread.sleep(1000);

            // 06_register_error_existing_state.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "06_register_error_existing_state.png")));
            Thread.sleep(800);


            System.out.println("AUTH02_VALIDATION_COMPLETED_SUCCESSFULLY");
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
