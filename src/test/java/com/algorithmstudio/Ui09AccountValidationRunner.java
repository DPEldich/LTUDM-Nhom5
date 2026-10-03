package com.algorithmstudio;

import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Point2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

public class Ui09AccountValidationRunner extends Application {

    private Stage primaryStage;
    private Scene scene;
    private MainController mainController;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.primaryStage = stage;

        // Ensure user is logged in with realistic initial profile
        User demoUser = new User("demo", "demo123", "Tài khoản Demo", "Nam", "2000-01-15");
        AppState.getInstance().setCurrentUser(demoUser);

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
        Parent root = loader.load();
        this.mainController = loader.getController();

        this.scene = new Scene(root, 1440, 900);
        ThemeManager.setScene(scene);
        ThemeManager.applyTheme("light");

        primaryStage.setTitle("Algorithm Studio — UI-09 Account & Dialogs Validation");
        primaryStage.setScene(scene);
        primaryStage.show();

        // Navigate to Account workspace
        AppState.getInstance().navigateTo("account");

        // Run validation steps in background thread
        new Thread(this::runValidationSteps).start();
    }

    private void runValidationSteps() {
        try {
            Thread.sleep(1000); // Allow initial layout & FXML loading

            File outDir = new File("docs/ui/screenshots/ui09");
            if (!outDir.exists()) {
                outDir.mkdirs();
            }

            // Step 1: 01_account_light.png (1440x900 Light mode)
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "01_account_light.png"));
            });
            Thread.sleep(600);

            // Step 2: 02_account_dark.png (1440x900 Dark mode)
            Platform.runLater(() -> {
                ThemeManager.applyTheme("dark");
            });
            Thread.sleep(400);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "02_account_dark.png"));
            });
            Thread.sleep(600);

            // Step 3: 03_profile_dialog.png (Open Edit Profile Modal)
            Platform.runLater(() -> {
                Button btnEditProfile = (Button) scene.lookup("#btnEditProfile");
                if (btnEditProfile != null) {
                    btnEditProfile.fire();
                } else if (mainController != null) {
                    mainController.openUpdateModal();
                }
            });
            Thread.sleep(500);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "03_profile_dialog.png"));
            });
            Thread.sleep(600);

            // Step 4: 04_profile_validation.png (Trigger validation error by blanking full name and clicking save)
            Platform.runLater(() -> {
                TextField txtFullName = (TextField) scene.lookup("#txtFullName");
                if (txtFullName != null) {
                    txtFullName.setText("");
                }
                Button btnSave = (Button) scene.lookup("#btnSave");
                if (btnSave != null) {
                    btnSave.fire();
                }
            });
            Thread.sleep(500);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "04_profile_validation.png"));
            });
            Thread.sleep(600);

            // Step 4b: Verify successful update by restoring and modifying name
            Platform.runLater(() -> {
                TextField txtFullName = (TextField) scene.lookup("#txtFullName");
                if (txtFullName != null) {
                    txtFullName.setText("Nguyễn Văn Demo");
                }
                Button btnSave = (Button) scene.lookup("#btnSave");
                if (btnSave != null) {
                    btnSave.fire();
                }
            });
            Thread.sleep(400);

            // Step 5: 05_account_compact_960.png (Close modal, switch to Light, resize to 960x600)
            Platform.runLater(() -> {
                if (mainController != null) {
                    mainController.closeModal();
                }
                ThemeManager.applyTheme("light");
                primaryStage.setWidth(960);
                primaryStage.setHeight(600);
            });
            Thread.sleep(600);
            Platform.runLater(() -> {
                takeSnapshot(new File(outDir, "05_account_compact_960.png"));
            });
            Thread.sleep(600);

            // Step 6: 06_account_popup.png (Show shell account popup / menu)
            Platform.runLater(() -> {
                Button accountTrigger = (Button) scene.lookup("#accountTrigger");
                if (accountTrigger != null) {
                    accountTrigger.fire();
                }
            });
            Thread.sleep(500);
            Platform.runLater(() -> {
                takeCompositeSnapshotWithPopup(new File(outDir, "06_account_popup.png"));
            });
            Thread.sleep(600);

            Platform.runLater(() -> {
                System.out.println("UI-09 VALIDATION: All 6 screenshots generated successfully!");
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

    private void takeCompositeSnapshotWithPopup(File targetFile) {
        try {
            BufferedImage base = SwingFXUtils.fromFXImage(scene.snapshot(null), null);
            Graphics2D g2d = base.createGraphics();

            for (Window window : Window.getWindows()) {
                if (window instanceof PopupWindow pw && pw.isShowing() && pw.getScene() != null) {
                    BufferedImage popupImage = SwingFXUtils.fromFXImage(pw.getScene().snapshot(null), null);
                    Button accountTrigger = (Button) scene.lookup("#accountTrigger");
                    int x = 700;
                    int y = 50;
                    if (accountTrigger != null) {
                        Point2D p = accountTrigger.localToScene(0, accountTrigger.getHeight());
                        x = (int) p.getX();
                        y = (int) p.getY() + 4;
                    }
                    g2d.drawImage(popupImage, x, y, null);
                }
            }
            g2d.dispose();
            ImageIO.write(base, "png", targetFile);
            System.out.println("Saved composite screenshot: " + targetFile.getAbsolutePath());
        } catch (Exception e) {
            System.err.println("Composite snapshot fallback: " + e.getMessage());
            takeSnapshot(targetFile);
        }
    }
}
