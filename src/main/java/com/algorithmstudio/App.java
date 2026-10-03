package com.algorithmstudio;

import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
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

    public static final double AUTH_TARGET_WIDTH_MAX = 1040;
    public static final double AUTH_TARGET_HEIGHT_MAX = 680;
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

            double maxAllowedWidth = visualWidth * 2.0 / 3.0;
            double maxAllowedHeight = visualHeight * 2.0 / 3.0;

            double targetWidth = Math.min(maxAllowedWidth, AUTH_TARGET_WIDTH_MAX);
            double targetHeight = Math.min(maxAllowedHeight, AUTH_TARGET_HEIGHT_MAX);

            double effectiveMinWidth = Math.min(AUTH_MIN_WIDTH_MAX, maxAllowedWidth);
            double effectiveMinHeight = Math.min(AUTH_MIN_HEIGHT_MAX, maxAllowedHeight);

            Scene scene = new Scene(root, targetWidth, targetHeight);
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
            primaryStage.setWidth(targetWidth);
            primaryStage.setHeight(targetHeight);
            primaryStage.setScene(scene);

            // True centering
            double x = visualBounds.getMinX() + (visualWidth - targetWidth) / 2.0;
            double y = visualBounds.getMinY() + (visualHeight - targetHeight) / 2.0;
            primaryStage.setX(x);
            primaryStage.setY(y);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Shows the Main Application Dashboard once user is authenticated.
     */
    public static void showMainView() {
        try {
            FXMLLoader loader = new FXMLLoader(App.class.getResource("/com/algorithmstudio/view/main.fxml"));
            Parent root = loader.load();

            Scene scene = new Scene(root, 1380, 880);
            ThemeManager.setScene(scene);

            primaryStage.setTitle("Thuật toán Studio — Trực quan thuật toán");
            primaryStage.setMinWidth(1000);
            primaryStage.setMinHeight(680);
            primaryStage.setWidth(1380);
            primaryStage.setHeight(880);
            primaryStage.setScene(scene);
            primaryStage.centerOnScreen();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Logs out the current user and returns to the standalone Login screen.
     */
    public static void logout() {
        AppState.getInstance().setCurrentUser(null);
        showLoginView();
    }

    public static Stage getPrimaryStage() {
        return primaryStage;
    }

    public static void main(String[] args) {
        launch(args);
    }
}
