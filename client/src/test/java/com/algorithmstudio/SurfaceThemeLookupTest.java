package com.algorithmstudio;

import com.algorithmstudio.model.User;
import com.algorithmstudio.util.*;
import com.algorithmstudio.controller.MainController;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.*;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceThemeLookupTest {
    @Test void sidebarAccountButtonHasNoLookupWarningsFromColdStart() throws Exception {
        try { Platform.startup(() -> {}); } catch (IllegalStateException alreadyStarted) {}
        Platform.setImplicitExit(false);
        List<String> warnings = new CopyOnWriteArrayList<>();
        Logger logger = Logger.getLogger("");
        Handler capture = new Handler() {
            public void publish(LogRecord record) { if (record.getMessage().contains("Could not resolve")) warnings.add(record.getMessage()); }
            public void flush() {}
            public void close() {}
        };
        logger.addHandler(capture);
        Scene previousScene = ThemeManager.getCurrentScene();
        String previousTheme = AppState.getInstance().getCurrentTheme();
        User previousUser = AppState.getInstance().getCurrentUser();
        Stage[] stage = new Stage[1];
        MainController[] controller = new MainController[1];
        Button[] trigger = new Button[1];
        try {
            fx(() -> {
                try {
                    AppState.getInstance().setCurrentUser(new User("fixture", "", "Phan Thanh Nhân", "", ""));
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    Parent root = loader.load();
                    controller[0] = loader.getController();
                    trigger[0] = (Button) loader.getNamespace().get("sidebarAccountRow");
                    stage[0] = new Stage();
                    stage[0].setScene(new Scene(root, 1366, 900));
                    ThemeManager.setScene(stage[0].getScene());
                    stage[0].show();
                } catch (Exception e) { throw new RuntimeException(e); }
            });
            for (String theme : List.of("light", "dark")) {
                fx(() -> { AppState.getInstance().setCurrentTheme(theme); ThemeManager.applyTheme(theme); });
                for (int i = 0; i < 4; i++) {
                    fx(() -> trigger[0].fire());
                    fx(() -> {
                        javafx.scene.Node card = javafx.stage.Window.getWindows().stream()
                                .filter(javafx.stage.Window::isShowing)
                                .map(w -> w.getScene().getRoot().lookup(".account-menu-card"))
                                .filter(Objects::nonNull).findFirst().orElseThrow();
                        assertEquals(4, card.lookupAll(".icon-svg").size());
                        for (javafx.scene.Node node : card.lookupAll(".account-menu-item .icon-svg")) {
                            assertEquals(Color.web(theme.equals("light") ? "#5A6399" : "#B6BCD4"), ((SVGPath) node).getStroke());
                        }
                        SVGPath danger = (SVGPath) card.lookup(".icon-danger .icon-svg");
                        assertNotNull(danger);
                        assertEquals(Color.web(theme.equals("light") ? "#C72E0F" : "#E05252"), danger.getStroke());
                    });
                    fx(() -> stage[0].getScene().getRoot().applyCss());
                    fx(() -> trigger[0].fire());
                }
            }
        } finally {
            fx(() -> {
                if (controller[0] != null) controller[0].disposePermanently();
                if (stage[0] != null) stage[0].close();
                AppState.getInstance().setCurrentTheme(previousTheme);
                AppState.getInstance().setCurrentUser(previousUser);
                ThemeManager.setScene(previousScene);
            });
            logger.removeHandler(capture);
        }
        assertTrue(warnings.isEmpty(), () -> "Sidebar menu CSS warnings: " + warnings);
    }
    private static void fx(Runnable action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> { try { action.run(); done.complete(null); }
            catch (Throwable t) { done.completeExceptionally(t); } });
        done.get(10, TimeUnit.SECONDS);
    }

    @Test void popupAndDialogReopeningAndThemeSwitchHaveNoMissingTokens() throws Exception {
        try { Platform.startup(() -> {}); } catch (IllegalStateException alreadyStarted) {}
        Platform.setImplicitExit(false);
        List<String> warnings = new CopyOnWriteArrayList<>();
        Logger logger = Logger.getLogger("");
        Handler capture = new Handler() {
            public void publish(LogRecord record) { if (record.getMessage().contains("Could not resolve")) warnings.add(record.getMessage()); }
            public void flush() {}
            public void close() {}
        };
        logger.addHandler(capture);
        Scene previousScene = ThemeManager.getCurrentScene();
        String previousTheme = AppState.getInstance().getCurrentTheme();
        User previousUser = AppState.getInstance().getCurrentUser();
        Stage[] stage = new Stage[1];
        AccountMenuPopup[] menu = new AccountMenuPopup[1];
        Button[] trigger = new Button[1];
        try {
            fx(() -> {
                VBox surface = new VBox(IconHelper.createIcon("user-round", 16),
                        IconHelper.createIcon("log-out", 16, "icon-danger"));
                // Like a Popup, this themed surface is nested under an unthemed Scene root.
                new Scene(new StackPane(surface));
                for (String theme : List.of("light", "dark")) {
                    ThemeManager.applyThemeToSurface(surface, theme);
                    surface.applyCss();
                    SVGPath ordinary = (SVGPath) surface.getChildren().get(0).lookup(".icon-svg");
                    SVGPath danger = (SVGPath) surface.getChildren().get(1).lookup(".icon-svg");
                    assertEquals(Color.web(theme.equals("light") ? "#1F1F1F" : "#D4D4D4"), ordinary.getStroke());
                    assertEquals(Color.web(theme.equals("light") ? "#C72E0F" : "#F48771"), danger.getStroke());
                }
            });
            fx(() -> {
                AppState.getInstance().setCurrentUser(new User("fixture", "", "Phan Thanh Nhân", "", ""));
                trigger[0] = new Button("Tài khoản");
                stage[0] = new Stage();
                stage[0].setScene(new Scene(new StackPane(trigger[0]), 800, 600));
                ThemeManager.setScene(stage[0].getScene());
                stage[0].show();
                menu[0] = new AccountMenuPopup();
            });
            for (int i = 0; i < 6; i++) {
                String theme = i % 2 == 0 ? "light" : "dark";
                fx(() -> {
                    AppState.getInstance().setCurrentTheme(theme);
                    ThemeManager.applyTheme(theme);
                    menu[0].show(trigger[0], false, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {});
                });
                fx(() -> {
                    ThemeManager.toggleTheme();
                    stage[0].getScene().getRoot().applyCss();
                    menu[0].hide();
                    Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Thông báo", null, "Kiểm tra màu icon", stage[0]);
                    alert.show();
                    alert.getDialogPane().applyCss();
                    ThemeManager.toggleTheme();
                    alert.getDialogPane().applyCss();
                    alert.close();
                });
            }
            fx(() -> {});
        } finally {
            try {
                fx(() -> {
                    if (menu[0] != null) menu[0].dispose();
                    if (stage[0] != null) stage[0].close();
                    AppState.getInstance().setCurrentTheme(previousTheme);
                    AppState.getInstance().setCurrentUser(previousUser);
                    ThemeManager.setScene(previousScene);
                });
            } finally { logger.removeHandler(capture); }
        }
        assertTrue(warnings.isEmpty(), () -> "Missing CSS tokens: " + warnings);
    }
}



