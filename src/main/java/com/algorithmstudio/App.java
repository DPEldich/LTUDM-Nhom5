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

        if (AppState.getInstance().isLoggedIn()) {
            showMainView();
        } else {
            showLoginView();
        }

        primaryStage.show();
    }

    /**
     * Shows the standalone Login/Register screen with NO dashboard behind it.
     */
    public static void showLoginView() {
        try {
            FXMLLoader loader = new FXMLLoader(App.class.getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();

            Scene scene = new Scene(root, 560, 720);
            ThemeManager.setScene(scene);

            primaryStage.setTitle("Đăng nhập — Thuật toán Studio");
            primaryStage.setMinWidth(500);
            primaryStage.setMinHeight(600);
            primaryStage.setWidth(560);
            primaryStage.setHeight(720);
            primaryStage.setScene(scene);
            primaryStage.centerOnScreen();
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
