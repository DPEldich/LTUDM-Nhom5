package com.algorithmstudio;

import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import com.algorithmstudio.util.AppSceneTransition;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Main JavaFX Application for Algorithm Studio (Thuật toán Studio).
 * Clearly separates the Login interface and the Main Workspace interface.
 */
public class App extends Application {

    private static Stage primaryStage;

    @Override
    public void start(Stage stage) {
        primaryStage = stage;
        com.algorithmstudio.util.WindowChrome.install(primaryStage);
        loadAppIcons(primaryStage);

        if (AppState.getInstance().isLoggedIn()) {
            showMainView();
        } else {
            showLoginView();
        }

        primaryStage.show();
    }

    private static void loadAppIcons(Stage stage) {
        try {
            int[] sizes = {16, 32, 48, 64, 128, 256};
            for (int size : sizes) {
                var stream = App.class.getResourceAsStream("/com/algorithmstudio/images/app-icon-" + size + ".png");
                if (stream != null) {
                    stage.getIcons().add(new javafx.scene.image.Image(stream));
                }
            }
        } catch (Exception e) {
            System.err.println("Warning: Could not load application icons: " + e.getMessage());
        }
    }

    public static final double AUTH_TARGET_WIDTH_MAX = 1380;
    public static final double AUTH_TARGET_HEIGHT_MAX = 880;
    public static final double AUTH_MIN_WIDTH_MAX = 720;
    public static final double AUTH_MIN_HEIGHT_MAX = 480;
    public static final double AUTH_COMPACT_HEIGHT_THRESHOLD = 560;

    /**
     * Shows the standalone Login/Register screen with NO dashboard behind it.
     */
    public static void showLoginView() {
        try {
            FXMLLoader loader = new FXMLLoader(App.class.getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();

            // Multi-monitor policy: selected screen
            javafx.stage.Screen selectedScreen = javafx.stage.Screen.getPrimary();
            if (primaryStage.isShowing()) {
                double centerX = primaryStage.getX() + primaryStage.getWidth() / 2;
                double centerY = primaryStage.getY() + primaryStage.getHeight() / 2;
                for (javafx.stage.Screen screen : javafx.stage.Screen.getScreens()) {
                    if (screen.getBounds().contains(centerX, centerY)) {
                        selectedScreen = screen;
                        break;
                    }
                }
            }

            javafx.geometry.Rectangle2D visualBounds = selectedScreen.getVisualBounds();
            double visualWidth = visualBounds.getWidth();
            double visualHeight = visualBounds.getHeight();

            double targetWidth = Math.min(visualWidth, AUTH_TARGET_WIDTH_MAX);
            double targetHeight = Math.min(visualHeight, AUTH_TARGET_HEIGHT_MAX);

            double effectiveMinWidth = Math.min(AUTH_MIN_WIDTH_MAX, visualWidth);
            double effectiveMinHeight = Math.min(AUTH_MIN_HEIGHT_MAX, visualHeight);

            Scene scene = AppSceneTransition.createScene(root, targetWidth, targetHeight);
            scene.setUserData(loader.getController());
            ThemeManager.setScene(scene);

            // Compact mode listener
            scene.heightProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal.doubleValue() < AUTH_COMPACT_HEIGHT_THRESHOLD) {
                    if (!root.getStyleClass().contains("compact-height")) {
                        root.getStyleClass().add("compact-height");
                    }
                } else {
                    root.getStyleClass().remove("compact-height");
                }
            });
            if (targetHeight < AUTH_COMPACT_HEIGHT_THRESHOLD) {
                root.getStyleClass().add("compact-height");
            }

            primaryStage.setTitle("Đăng nhập — Thuật toán Studio");
            primaryStage.setMinWidth(effectiveMinWidth);
            primaryStage.setMinHeight(effectiveMinHeight);
            if (!AppSceneTransition.isActive()) {
                primaryStage.setWidth(targetWidth);
                primaryStage.setHeight(targetHeight);
            }
            primaryStage.setScene(scene);

            // True centering
            double x = visualBounds.getMinX() + (visualWidth - targetWidth) / 2.0;
            double y = visualBounds.getMinY() + (visualHeight - targetHeight) / 2.0;
            if (!AppSceneTransition.isActive()) {
                primaryStage.setX(x);
                primaryStage.setY(y);
            }
            AppSceneTransition.destinationReady(scene);
        } catch (Exception e) {
            e.printStackTrace();
            AppSceneTransition.failed();
        }
    }

    /**
     * Shows the Main Application Dashboard once user is authenticated.
     */
    public static void showMainView() {
        try {
            if (primaryStage != null && primaryStage.getScene() != null
                    && primaryStage.getScene().getUserData() instanceof com.algorithmstudio.controller.LoginController lc) {
                lc.dispose();
            }

            FXMLLoader loader = new FXMLLoader(App.class.getResource("/com/algorithmstudio/view/main.fxml"));
            Parent root = loader.load();

            Scene scene = AppSceneTransition.createScene(root, 1380, 880);
            scene.setUserData(loader.getController());
            ThemeManager.setScene(scene);

            primaryStage.setTitle("Thuật toán Studio — Trực quan thuật toán");
            primaryStage.setMinWidth(1000);
            primaryStage.setMinHeight(680);
            if (!AppSceneTransition.isActive()) {
                primaryStage.setWidth(1380);
                primaryStage.setHeight(880);
            }
            primaryStage.setScene(scene);
            if (!AppSceneTransition.isActive()) primaryStage.centerOnScreen();
            AppSceneTransition.destinationReady(scene);
        } catch (Exception e) {
            e.printStackTrace();
            AppSceneTransition.failed();
        }
    }

    /**
     * Logs out the current user and returns to the standalone Login screen.
     */
    public static void logout() {
        if (AppSceneTransition.isActive()) return;
        com.algorithmstudio.util.TrialLockHelper.closeActiveDialog();
        com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().logout();
        AppState.getInstance().setCurrentUser(null);
        AppSceneTransition.start(primaryStage, "Đang trở về màn hình đăng nhập", App::showLoginView);
    }

    public static void enterWorkspace() {
        AppSceneTransition.start(primaryStage, "Đang mở không gian làm việc", App::showMainView);
    }

    /**
     * Enters the Trial experience mode and transitions into the Main Workspace.
     */
    public static void enterTrial() {
        if (AppSceneTransition.isActive()) return;
        com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().enterTrial();
        AppSceneTransition.start(primaryStage, "Đang mở không gian trải nghiệm", App::showMainView);
    }

    /**
     * Exits the Trial experience mode and cleanly returns to the Login screen.
     */
    public static void exitTrialToLogin() {
        if (AppSceneTransition.isActive()) return;
        com.algorithmstudio.util.TrialLockHelper.closeActiveDialog();
        com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().exitTrial();
        AppSceneTransition.start(primaryStage, "Đang trở về màn hình đăng nhập", App::showLoginView);
    }

    public static Stage getPrimaryStage() {
        return primaryStage;
    }

    @Override
    public void stop() {
        com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().close();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
