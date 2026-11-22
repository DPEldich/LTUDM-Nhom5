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
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.*;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceThemeLookupTest {
    @Test void groupedGlassSidebarCollapsesCleanlyInBothThemes() throws Exception {
        try { Platform.startup(() -> {}); } catch (IllegalStateException alreadyStarted) {}
        Platform.setImplicitExit(false);
        Scene previousScene = ThemeManager.getCurrentScene();
        User previousUser = AppState.getInstance().getCurrentUser();
        String previousTheme = AppState.getInstance().getCurrentTheme();
        boolean previousCollapsed = AppState.getInstance().isSidebarCollapsed();
        MainController[] controller = new MainController[1];
        try {
            fx(() -> {
                try {
                    AppState.getInstance().setCurrentUser(new User("fixture", "", "Demo User", "", ""));
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    Parent root = loader.load();
                    controller[0] = loader.getController();
                    Scene scene = new Scene(root, 1366, 900);
                    ThemeManager.setScene(scene);
                    for (String theme : List.of("light", "dark")) {
                        AppState.getInstance().setCurrentTheme(theme);
                        ThemeManager.applyTheme(theme);
                        for (boolean collapsed : List.of(false, true, false)) {
                            controller[0].setSidebarState(collapsed);
                            root.applyCss();
                            root.layout();
                            Region sidebar = (Region) root.lookup("#sidebar");
                            assertEquals(collapsed ? 56 : 248, sidebar.getWidth(), 0.1);
                            var base = (javafx.scene.paint.LinearGradient) sidebar.getBackground().getFills().get(0).getFill();
                            assertTrue(base.getStops().stream().allMatch(stop -> Math.abs(stop.getColor().getOpacity() - 0.90) < 0.001),
                                    "Sidebar base must remain translucent in both themes");
                            var captions = sidebar.lookupAll(".sidebar-section-label");
                            assertEquals(3, captions.size());
                            for (var caption : captions) {
                                assertEquals(!collapsed, caption.isVisible());
                                assertEquals(!collapsed, caption.isManaged());
                            }
                            for (var node : sidebar.lookupAll(".nav-button")) {
                                Button nav = (Button) node;
                                assertEquals(collapsed, nav.getText().isEmpty());
                                assertNotNull(nav.getTooltip(), "Collapsed icons retain their labels in tooltips");
                                assertFalse(nav.getAccessibleText().isBlank());
                                assertEquals(24, ((Region) nav.getGraphic()).getPrefWidth());
                            }
                            var snapshotParameters = new javafx.scene.SnapshotParameters();
                            snapshotParameters.setFill(((Region) root).getBackground().getFills().get(0).getFill());
                            var image = sidebar.snapshot(snapshotParameters, null);
                            Color top = image.getPixelReader().getColor(5, 70);
                            Color bottom = image.getPixelReader().getColor(5, (int) image.getHeight() - 70);
                            assertNotEquals(top, bottom, "Glass sidebar must retain its tonal gradient");
                            assertEquals(theme.equals("light"), top.getBrightness() > 0.75, "Surface must adapt to the theme");
                            for (var caption : captions) {
                                if (!caption.isVisible()) continue;
                                var center = sidebar.sceneToLocal(caption.localToScene(0, caption.getLayoutBounds().getHeight() / 2));
                                Color backdrop = image.getPixelReader().getColor((int) image.getWidth() - 14, (int) center.getY());
                                double foreground = luminance((Color) ((Label) caption).getTextFill());
                                double background = luminance(backdrop);
                                double contrast = (Math.max(foreground, background) + 0.05) / (Math.min(foreground, background) + 0.05);
                                assertTrue(contrast >= 4.5, "Section label contrast: " + contrast);
                            }
                            java.io.File directory = new java.io.File("target/sidebar-glass");
                            assertTrue(directory.exists() || directory.mkdirs());
                            assertTrue(javax.imageio.ImageIO.write(javafx.embed.swing.SwingFXUtils.fromFXImage(image, null), "png",
                                    new java.io.File(directory, theme + (collapsed ? "-collapsed.png" : "-expanded.png"))));
                        }
                    }
                } catch (java.io.IOException e) { throw new RuntimeException(e); }
            });
        } finally {
            fx(() -> {
                if (controller[0] != null) controller[0].disposePermanently();
                AppState.getInstance().setSidebarCollapsed(previousCollapsed);
                AppState.getInstance().setCurrentUser(previousUser);
                AppState.getInstance().setCurrentTheme(previousTheme);
                ThemeManager.setScene(previousScene);
            });
        }
    }

    private static double luminance(Color color) {
        double[] values = {color.getRed(), color.getGreen(), color.getBlue()};
        for (int i = 0; i < values.length; i++) {
            double value = values[i];
            values[i] = value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
        }
        return values[0] * 0.2126 + values[1] * 0.7152 + values[2] * 0.0722;
    }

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
                fx(() -> {
                    AppState.getInstance().setCurrentTheme(theme);
                    ThemeManager.applyTheme(theme);
                    Parent root = stage[0].getScene().getRoot();
                    root.applyCss();
                    for (String name : List.of("Overview", "Graph", "Cpu", "Datasets", "Contributions", "Account")) {
                        Button nav = (Button) root.lookup("#btnNav" + name);
                        StackPane graphic = (StackPane) nav.getGraphic();
                        assertEquals(24, graphic.getPrefWidth(), name + " icon width");
                        assertEquals(24, graphic.getPrefHeight(), name + " icon height");
                        assertEquals(1, graphic.lookupAll(".icon-svg").size(), name + " uses one outline path");
                        SVGPath path = (SVGPath) graphic.lookup(".icon-svg");
                        assertEquals(Color.TRANSPARENT, path.getFill(), name + " icon has no fill");
                        assertEquals(1.8, path.getStrokeWidth(), 0.01, name + " icon stroke width");
                    }
                });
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
                        Region material = (Region) card.getParent();
                        javafx.scene.image.ImageView backing = (javafx.scene.image.ImageView) material.lookup(".account-menu-backdrop");
                        assertNotNull(backing.getImage(), "Opening the menu captures its owner backdrop");
                        assertInstanceOf(javafx.scene.effect.GaussianBlur.class, backing.getEffect());
                        assertInstanceOf(javafx.scene.effect.DropShadow.class, card.getEffect(), "Only the backing image is blurred");
                        assertEquals(1, card.getOpacity());
                        var tint = assertInstanceOf(javafx.scene.paint.LinearGradient.class,
                                ((Region) card).getBackground().getFills().get(0).getFill());
                        assertTrue(tint.getStops().stream().allMatch(stop -> stop.getColor().getOpacity() >= 0.86),
                                "The frosted tint stays opaque enough for readable text");
                        var snapshotParameters = new javafx.scene.SnapshotParameters();
                        snapshotParameters.setFill(Color.TRANSPARENT);
                        snapshotParameters.setViewport(new javafx.geometry.Rectangle2D(0, 0, material.getWidth(), material.getHeight()));
                        var rendered = material.snapshot(snapshotParameters, null);
                        var popupParameters = new javafx.scene.SnapshotParameters();
                        popupParameters.setFill(Color.TRANSPARENT);
                        var popupImage = card.getScene().getRoot().snapshot(popupParameters, null);
                        for (int x : new int[]{0, (int) popupImage.getWidth() - 1}) {
                            for (int y : new int[]{0, (int) popupImage.getHeight() - 1}) {
                                assertTrue(popupImage.getPixelReader().getColor(x, y).getOpacity() < 0.1,
                                        "The full popup window must have transparent corners in " + theme);
                            }
                        }
                        for (String selector : List.of(".account-menu-name", ".account-menu-subtitle", ".account-menu-item", ".account-menu-item-danger")) {
                            for (var node : card.lookupAll(selector)) {
                                Labeled label = (Labeled) node;
                                var point = material.sceneToLocal(label.localToScene(0, label.getLayoutBounds().getHeight() / 2));
                                Color background = rendered.getPixelReader().getColor((int) material.getWidth() - 20, (int) point.getY());
                                double fg = luminance((Color) label.getTextFill());
                                double bg = luminance(background);
                                double contrast = (Math.max(fg, bg) + 0.05) / (Math.min(fg, bg) + 0.05);
                                assertTrue(contrast >= 4.5,
                                        theme + " " + label.getText() + " glass contrast: " + contrast + " on " + background);
                            }
                        }
                        java.io.File directory = new java.io.File("target/account-glass");
                        assertTrue(directory.exists() || directory.mkdirs());
                        try {
                            assertTrue(javax.imageio.ImageIO.write(javafx.embed.swing.SwingFXUtils.fromFXImage(rendered, null), "png",
                                    new java.io.File(directory, theme + "-menu.png")));
                            assertTrue(javax.imageio.ImageIO.write(javafx.embed.swing.SwingFXUtils.fromFXImage(popupImage, null), "png",
                                    new java.io.File(directory, theme + "-menu-window.png")));
                        } catch (java.io.IOException e) { throw new RuntimeException(e); }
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



