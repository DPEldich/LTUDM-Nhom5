package com.algorithmstudio.util;

import javafx.scene.Scene;

/**
 * Manages theme switching (Light / Dark mode) across the JavaFX application.
 */
public class ThemeManager {

    private static Scene currentScene;

    public static void setScene(Scene scene) {
        currentScene = scene;
        applyTheme(AppState.getInstance().getCurrentTheme());
    }

    public static void toggleTheme() {
        String current = AppState.getInstance().getCurrentTheme();
        String next = "dark".equalsIgnoreCase(current) ? "light" : "dark";
        AppState.getInstance().setCurrentTheme(next);
        applyTheme(next);
    }

    public static void applyTheme(String theme) {
        if (currentScene == null) {
            return;
        }

        currentScene.getStylesheets().clear();

        // Base variables and shared styles
        String variablesCss = ThemeManager.class.getResource("/com/algorithmstudio/css/variables.css").toExternalForm();
        String appCss = ThemeManager.class.getResource("/com/algorithmstudio/css/app.css").toExternalForm();

        currentScene.getStylesheets().add(variablesCss);

        if ("dark".equalsIgnoreCase(theme)) {
            String darkCss = ThemeManager.class.getResource("/com/algorithmstudio/css/theme-dark.css").toExternalForm();
            currentScene.getStylesheets().add(darkCss);
        } else {
            String lightCss = ThemeManager.class.getResource("/com/algorithmstudio/css/theme-light.css").toExternalForm();
            currentScene.getStylesheets().add(lightCss);
        }

        currentScene.getStylesheets().add(appCss);
    }
}
