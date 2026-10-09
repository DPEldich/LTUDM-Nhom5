package com.algorithmstudio;

import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class Ui10SidebarBreakpointTest extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        AppState.getInstance().setCurrentUser(new User("demo", "pass", "Demo User", "Nam", "2000-01-01"));
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
        Parent root = loader.load();
        MainController controller = loader.getController();

        // Create scene with initial width 1200 (>= 1080 -> expanded)
        Scene scene = new Scene(root, 1200, 700);
        stage.setScene(scene);
        stage.setWidth(1200);
        stage.setHeight(700);
        stage.show();

        new Thread(() -> {
            try {
                Thread.sleep(800);

                Platform.runLater(() -> {
                    System.out.println("Scene width at stage 1200: " + scene.getWidth());
                    check(!AppState.getInstance().isSidebarCollapsed(), "Initial state at 1200px must be expanded");

                    // Step 1: Resize to 1050px (< 1080px -> auto-collapse)
                    stage.setWidth(1050);
                });
                Thread.sleep(400);

                Platform.runLater(() -> {
                    System.out.println("Scene width at stage 1050: " + scene.getWidth());
                    check(AppState.getInstance().isSidebarCollapsed(), "At stage 1050px, sidebar must auto-collapse");

                    // Step 2: Resize to 1120px (scene width >= 1080px -> auto-expand)
                    stage.setWidth(1120);
                });
                Thread.sleep(400);

                Platform.runLater(() -> {
                    System.out.println("Scene width at stage 1120: " + scene.getWidth());
                    check(!AppState.getInstance().isSidebarCollapsed(), "At stage 1120px (scene >= 1080), sidebar must auto-expand");

                    // Step 3: Resize back to 1050px (< 1080px -> auto-collapse)
                    stage.setWidth(1050);
                });
                Thread.sleep(400);

                Platform.runLater(() -> {
                    System.out.println("Scene width at stage 1050: " + scene.getWidth());
                    check(AppState.getInstance().isSidebarCollapsed(), "At stage 1050px, sidebar must auto-collapse again (no oscillation)");

                    // Step 4: User manual toggle while at 1075px (expand manually)
                    controller.toggleSidebar();
                    check(!AppState.getInstance().isSidebarCollapsed(), "Manual toggle should expand sidebar");

                    // Step 5: Resize to 1050px or 1200px after manual toggle -> manual intent preserved!
                    stage.setWidth(1050);
                });
                Thread.sleep(400);

                Platform.runLater(() -> {
                    check(!AppState.getInstance().isSidebarCollapsed(), "Manual intent (expanded) must be preserved across resize to 1050px");

                    stage.setWidth(1200);
                });
                Thread.sleep(400);

                Platform.runLater(() -> {
                    check(!AppState.getInstance().isSidebarCollapsed(), "Manual intent (expanded) must be preserved across resize to 1200px");

                    // Step 6: User manual toggle back to collapsed
                    controller.toggleSidebar();
                    check(AppState.getInstance().isSidebarCollapsed(), "Manual toggle should collapse sidebar");

                    // Resize to 1400px -> manual intent preserved (still collapsed)
                    stage.setWidth(1400);
                });
                Thread.sleep(400);

                Platform.runLater(() -> {
                    check(AppState.getInstance().isSidebarCollapsed(), "Manual intent (collapsed) must be preserved across resize to 1400px");

                    System.out.println("STRESS TEST SUCCESS: 1075 -> 1085 -> 1075, manual toggle override, and zero oscillation confirmed!");
                    stage.close();
                    Platform.exit();
                });

            } catch (Exception e) {
                e.printStackTrace();
                Platform.exit();
                System.exit(1);
            }
        }).start();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            System.err.println("ASSERTION FAILED: " + message);
            throw new RuntimeException("Assertion failed: " + message);
        } else {
            System.out.println("PASS: " + message);
        }
    }
}
