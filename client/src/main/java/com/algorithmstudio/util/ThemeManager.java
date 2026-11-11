package com.algorithmstudio.util;

import javafx.scene.Scene;

/**
 * Manages theme switching (Light / Dark mode) across the JavaFX application.
 */
public class ThemeManager {

    private static Scene currentScene;

    private static final java.util.List<java.lang.ref.WeakReference<javafx.scene.Parent>> activeSurfaces = new java.util.ArrayList<>();

    public static void setScene(Scene scene) {
        currentScene = scene;
        applyTheme(AppState.getInstance().getCurrentTheme());
    }

    public static Scene getCurrentScene() {
        return currentScene;
    }

    public static javafx.stage.Window getCurrentWindow() {
        return currentScene != null ? currentScene.getWindow() : null;
    }

    public static void toggleTheme() {
        String current = AppState.getInstance().getCurrentTheme();
        String next = "dark".equalsIgnoreCase(current) ? "light" : "dark";
        AppState.getInstance().setCurrentTheme(next);
        applyTheme(next);
    }

    public static java.util.List<String> getThemeStylesheets() {
        return getThemeStylesheets(AppState.getInstance().getCurrentTheme());
    }

    public static java.util.List<String> getThemeStylesheets(String theme) {
        java.util.List<String> sheets = new java.util.ArrayList<>();

        // 1. Core theme tokens & looked-up colors
        sheets.add(ThemeManager.class.getResource("/com/algorithmstudio/css/theme.css").toExternalForm());

        // 2. Light or Dark mode overrides
        boolean isDark = "dark".equalsIgnoreCase(theme);
        if (isDark) {
            sheets.add(ThemeManager.class.getResource("/com/algorithmstudio/css/theme-dark.css").toExternalForm());
        } else {
            sheets.add(ThemeManager.class.getResource("/com/algorithmstudio/css/theme-light.css").toExternalForm());
        }

        // 3. Reusable semantic components
        sheets.add(ThemeManager.class.getResource("/com/algorithmstudio/css/components.css").toExternalForm());

        // 4. Shell and workspace layout
        sheets.add(ThemeManager.class.getResource("/com/algorithmstudio/css/layout.css").toExternalForm());

        // 5. Phase DIALOG-UI-01 scoped stylesheets
        java.net.URL dialogsCss = ThemeManager.class.getResource("/com/algorithmstudio/css/dialogs.css");
        if (dialogsCss != null) {
            sheets.add(dialogsCss.toExternalForm());
        }
        java.net.URL accountMenuCss = ThemeManager.class.getResource("/com/algorithmstudio/css/account-menu.css");
        if (accountMenuCss != null) {
            sheets.add(accountMenuCss.toExternalForm());
        }

        // 6. Screen-specific stylesheets
        java.net.URL authCss = ThemeManager.class.getResource("/com/algorithmstudio/css/screens/auth.css");
        if (authCss != null) {
            sheets.add(authCss.toExternalForm());
        }
        java.net.URL homeCss = ThemeManager.class.getResource("/com/algorithmstudio/css/screens/home.css");
        if (homeCss != null) {
            sheets.add(homeCss.toExternalForm());
        }
        java.net.URL graphCss = ThemeManager.class.getResource("/com/algorithmstudio/css/screens/graph.css");
        if (graphCss != null) {
            sheets.add(graphCss.toExternalForm());
        }
        java.net.URL cpuCss = ThemeManager.class.getResource("/com/algorithmstudio/css/screens/cpu.css");
        if (cpuCss != null) {
            sheets.add(cpuCss.toExternalForm());
        }
        java.net.URL datasetsCss = ThemeManager.class.getResource("/com/algorithmstudio/css/screens/datasets.css");
        if (datasetsCss != null) {
            sheets.add(datasetsCss.toExternalForm());
        }
        java.net.URL contributionsCss = ThemeManager.class.getResource("/com/algorithmstudio/css/screens/contributions.css");
        if (contributionsCss != null) {
            sheets.add(contributionsCss.toExternalForm());
        }
        java.net.URL accountCss = ThemeManager.class.getResource("/com/algorithmstudio/css/screens/account.css");
        if (accountCss != null) {
            sheets.add(accountCss.toExternalForm());
        }
        java.net.URL advancedInputCss = ThemeManager.class.getResource("/com/algorithmstudio/css/screens/advanced-input.css");
        if (advancedInputCss != null) {
            sheets.add(advancedInputCss.toExternalForm());
        }
        java.net.URL cpuComparisonCss = ThemeManager.class.getResource("/com/algorithmstudio/css/screens/cpu-comparison.css");
        if (cpuComparisonCss != null) {
            sheets.add(cpuComparisonCss.toExternalForm());
        }
        java.net.URL cpuSimulationCss = ThemeManager.class.getResource("/com/algorithmstudio/css/screens/cpu-simulation.css");
        if (cpuSimulationCss != null) {
            sheets.add(cpuSimulationCss.toExternalForm());
        }
        java.net.URL graphSimulationCss = ThemeManager.class.getResource("/com/algorithmstudio/css/screens/graph-simulation.css");
        if (graphSimulationCss != null) {
            sheets.add(graphSimulationCss.toExternalForm());
        }

        // 7. Transitional legacy compatibility layer
        sheets.add(ThemeManager.class.getResource("/com/algorithmstudio/css/app.css").toExternalForm());

        return sheets;
    }

    public static void registerSurface(javafx.scene.Parent root) {
        if (root == null) return;
        applyThemeToSurface(root, AppState.getInstance().getCurrentTheme());
        activeSurfaces.removeIf(ref -> {
            javafx.scene.Parent p = ref.get();
            return p == null || p == root;
        });
        activeSurfaces.add(new java.lang.ref.WeakReference<>(root));
    }

    public static void unregisterSurface(javafx.scene.Parent root) {
        if (root == null) return;
        activeSurfaces.removeIf(ref -> {
            javafx.scene.Parent p = ref.get();
            return p == null || p == root;
        });
    }

    public static void applyThemeToSurface(javafx.scene.Parent root, String theme) {
        if (root == null) return;
        // Popup content is often below a separate Scene root. Give the surface its
        // own token scope before attaching stylesheets or calculating icon CSS.
        if (!root.getStyleClass().contains("theme-surface")) {
            root.getStyleClass().add("theme-surface");
        }
        java.util.List<String> sheets = getThemeStylesheets(theme);
        root.getStylesheets().setAll(sheets);

        boolean isDark = "dark".equalsIgnoreCase(theme);
        if (!root.getStyleClass().contains("profile-soft")) {
            root.getStyleClass().add("profile-soft");
        }
        if (isDark) {
            root.getStyleClass().remove("theme-light");
            if (!root.getStyleClass().contains("theme-dark")) {
                root.getStyleClass().add("theme-dark");
            }
        } else {
            root.getStyleClass().remove("theme-dark");
            if (!root.getStyleClass().contains("theme-light")) {
                root.getStyleClass().add("theme-light");
            }
        }
    }

    public static void applyTheme(String theme) {
        java.util.List<String> sheets = getThemeStylesheets(theme);

        if (currentScene != null) {
            // Deterministic atomic replacement (prevents duplicate stylesheets)
            currentScene.getStylesheets().setAll(sheets);

            // Synchronize Soft Profile and theme class on root node
            javafx.scene.Parent root = currentScene.getRoot();
            if (root != null) {
                boolean isDark = "dark".equalsIgnoreCase(theme);
                if (!root.getStyleClass().contains("profile-soft")) {
                    root.getStyleClass().add("profile-soft");
                }
                if (isDark) {
                    root.getStyleClass().remove("theme-light");
                    if (!root.getStyleClass().contains("theme-dark")) {
                        root.getStyleClass().add("theme-dark");
                    }
                } else {
                    root.getStyleClass().remove("theme-dark");
                    if (!root.getStyleClass().contains("theme-light")) {
                        root.getStyleClass().add("theme-light");
                    }
                }
            }
        }

        // Update any active independent dialog or popup surfaces
        java.util.Iterator<java.lang.ref.WeakReference<javafx.scene.Parent>> it = activeSurfaces.iterator();
        while (it.hasNext()) {
            javafx.scene.Parent p = it.next().get();
            if (p == null) {
                it.remove();
            } else {
                applyThemeToSurface(p, theme);
            }
        }
    }
}
