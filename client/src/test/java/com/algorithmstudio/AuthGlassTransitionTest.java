package com.algorithmstudio;

import com.algorithmstudio.controller.LoginController;
import com.algorithmstudio.util.ThemeManager;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.RadialGradient;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class AuthGlassTransitionTest {
    private record Fixture(Parent root, Scene scene, Stage stage, LoginController controller, Region glass, Region viewport) {}

    @BeforeAll static void startFx() {
        try { Platform.startup(() -> {}); } catch (IllegalStateException alreadyStarted) {}
        Platform.setImplicitExit(false);
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { result.complete(action.call()); }
            catch (Throwable error) { result.completeExceptionally(error); }
        });
        return result.get(10, TimeUnit.SECONDS);
    }

    private static void settle(double milliseconds) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        fx(() -> {
            PauseTransition pause = new PauseTransition(Duration.millis(milliseconds));
            pause.setOnFinished(event -> done.complete(null));
            pause.play();
            return null;
        });
        done.get(5, TimeUnit.SECONDS);
    }

    private static void capture(Fixture view, String name) throws Exception {
        view.root().applyCss();
        view.root().layout();
        File directory = new File("target/auth-glass");
        assertTrue(directory.exists() || directory.mkdirs());
        assertTrue(ImageIO.write(SwingFXUtils.fromFXImage(view.root().snapshot(null, null), null), "png",
                new File(directory, name + ".png")));
    }

    private static void assertFits(Fixture view) {
        view.root().applyCss();
        view.root().layout();
        Region shell = (Region) view.root().lookup("#authShell");
        assertEquals((shell.getWidth() + 72) * 1.10, view.glass().getWidth(), 1);
        assertEquals(shell.getHeight() + 64, view.glass().getHeight(), 1);
        assertEquals(Region.USE_COMPUTED_SIZE, view.viewport().getPrefHeight());
        assertNull(view.viewport().getClip(), "Settled fields and error messages must not be clipped");
        var surface = view.glass().localToScene(view.glass().getLayoutBounds());
        var content = shell.localToScene(shell.getLayoutBounds());
        assertTrue(content.getMinY() >= surface.getMinY() + 30);
        assertTrue(content.getMaxY() <= surface.getMaxY() - 30);
    }

    private static void assertTabSelection(Fixture view, Button selected) {
        view.root().applyCss();
        view.root().layout();
        Region indicator = (Region) view.root().lookup("#authTabIndicator");
        assertEquals(selected.getLayoutX(), indicator.getLayoutX(), 0.5);
        assertEquals(selected.getLayoutY(), indicator.getLayoutY(), 0.5);
        assertEquals(selected.getWidth(), indicator.getWidth(), 0.5);
        assertEquals(selected.getHeight(), indicator.getHeight(), 0.5);
        assertTrue(indicator.isMouseTransparent());
        assertEquals(16, selected.getFont().getSize(), 0.01);
        assertEquals(javafx.scene.text.Font.getDefault().getFamily(), selected.getFont().getFamily());
    }

    private static void assertGlassFill(Button button) {
        button.applyCss();
        var fills = button.getBackground().getFills();
        assertEquals(2, fills.size());
        Color tint = assertInstanceOf(Color.class, fills.get(0).getFill());
        assertTrue(tint.getOpacity() > 0 && tint.getOpacity() < 1);
        assertInstanceOf(RadialGradient.class, fills.get(1).getFill());
        assertNull(button.getEffect());
    }

    @Test void submitButtonsShareTranslucentGlassWithoutShadows() throws Exception {
        LoginController[] controller = new LoginController[1];
        Parent root = fx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent loaded = loader.load();
            controller[0] = loader.getController();
            new Scene(loaded, 1200, 820).getStylesheets().setAll(ThemeManager.getThemeStylesheets("light"));
            loaded.applyCss();
            loaded.layout();
            return loaded;
        });
        try {
            fx(() -> {
                assertNull(root.lookup("#lblBrandTitle").getEffect());
                for (String id : List.of("#btnSubmitLogin", "#btnSubmitRegister")) {
                    Button submit = (Button) root.lookup(id);
                    assertEquals(controller[0].getLoginUsername().getFont().getFamily(), submit.getFont().getFamily());
                    assertTrue(submit.getFont().getStyle().contains("Bold"));
                    assertGlassFill(submit);
                    for (String state : List.of("hover", "pressed", "armed", "focused")) {
                        PseudoClass pseudoClass = PseudoClass.getPseudoClass(state);
                        submit.pseudoClassStateChanged(pseudoClass, true);
                        assertGlassFill(submit);
                        submit.pseudoClassStateChanged(pseudoClass, false);
                    }
                }
                return null;
            });
        } finally {
            fx(() -> { controller[0].dispose(); return null; });
        }
    }

    @Test void glassFollowsBothFormsAndSurvivesInterruptedTransitionsAndShortWindows() throws Exception {
        Scene previousScene = ThemeManager.getCurrentScene();
        String previousTheme = com.algorithmstudio.util.AppState.getInstance().getCurrentTheme();
        Fixture view = fx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root, 1200, 820);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();
            return new Fixture(root, scene, stage, loader.getController(),
                    (Region) root.lookup("#authGlassCard"), (Region) root.lookup("#formViewport"));
        });
        try {
            settle(450);
            double loginHeight = fx(() -> {
                assertFits(view);
                assertTabSelection(view, view.controller().getTabLogin());
                capture(view, "01-login-light");
                view.controller().getLoginUsername().setText("saved_username");
                return view.glass().getHeight();
            });
            List<Double> heights = new CopyOnWriteArrayList<>();
            fx(() -> {
                view.glass().heightProperty().addListener((obs, before, after) -> heights.add(after.doubleValue()));
                view.controller().getTabRegister().fire();
                return null;
            });
            settle(130);
            fx(() -> {
                Region indicator = (Region) view.root().lookup("#authTabIndicator");
                assertTrue(indicator.getLayoutX() > view.controller().getTabLogin().getLayoutX() + 1);
                assertTrue(indicator.getLayoutX() < view.controller().getTabRegister().getLayoutX() - 1);
                capture(view, "02-switching-to-register");
                double currentX = indicator.getLayoutX();
                view.controller().getTabLogin().fire();
                assertEquals(currentX, indicator.getLayoutX(), 0.5, "Reversal must start at the current position");
                view.controller().getTabRegister().fire();
                assertEquals(currentX, indicator.getLayoutX(), 0.5);
                return null;
            });
            settle(350);
            double registerHeight = fx(() -> {
                assertFits(view);
                assertTabSelection(view, view.controller().getTabRegister());
                assertTrue(view.controller().getPanelRegister().isVisible());
                assertEquals(1, view.controller().getPanelRegister().getOpacity(), 0.001);
                assertTrue(view.glass().getHeight() > loginHeight + 60, "Glass must grow to fit registration");
                capture(view, "03-register-light");
                return view.glass().getHeight();
            });
            assertTrue(heights.stream().anyMatch(height -> height > loginHeight + 1 && height < registerHeight - 1),
                    "Glass must animate through intermediate heights");

            fx(() -> {
                view.controller().setTab("login");
                view.controller().setTab("register");
                view.controller().setTab("login");
                return null;
            });
            settle(450);
            fx(() -> {
                assertFits(view);
                assertEquals(loginHeight, view.glass().getHeight(), 2, "Rapid switches must settle on the last form");
                assertTabSelection(view, view.controller().getTabLogin());
                assertEquals("saved_username", view.controller().getLoginUsername().getText());
                view.controller().setTab("register");
                return null;
            });
            settle(450);
            fx(() -> {
                view.controller().getBtnSubmitRegister().fire(); // Empty fields exercise local validation only.
                view.root().applyCss();
                view.root().layout();
                assertFits(view);
                assertEquals(registerHeight, view.glass().getHeight(), 1, "Toast feedback must not expand the glass");
                assertTrue(view.controller().getAuthToast().isVisible());
                capture(view, "04-register-validation");
                view.root().getStyleClass().add("compact-height");
                view.stage().setWidth(760);
                view.stage().setHeight(520);
                return null;
            });
            settle(200);
            fx(() -> {
                ScrollPane scroll = (ScrollPane) view.root().lookup("#authScrollPane");
                scroll.setVvalue(1);
                view.root().applyCss();
                view.root().layout();
                assertFits(view);
                assertTabSelection(view, view.controller().getTabRegister());
                var viewport = scroll.lookup(".viewport");
                var visibleBounds = viewport.localToScene(viewport.getLayoutBounds());
                var submit = view.controller().getBtnSubmitRegister();
                var submitBounds = submit.localToScene(submit.getLayoutBounds());
                assertTrue(submitBounds.getMinY() >= visibleBounds.getMinY() - 1);
                assertTrue(submitBounds.getMaxY() <= visibleBounds.getMaxY() + 1, "Submit must remain reachable by scrolling");
                capture(view, "05-register-compact-scrolled");
                ThemeManager.applyTheme("dark");
                view.root().getStyleClass().remove("compact-height");
                view.stage().setWidth(1216);
                view.stage().setHeight(859);
                view.controller().setTab("register");
                return null;
            });
            settle(450);
            fx(() -> {
                ((ScrollPane) view.root().lookup("#authScrollPane")).setVvalue(0);
                assertFits(view);
                assertTabSelection(view, view.controller().getTabRegister());
                capture(view, "06-register-dark");
                view.controller().setTab("login");
                return null;
            });
            settle(130);
            fx(() -> {
                Region indicator = (Region) view.root().lookup("#authTabIndicator");
                boolean overLogin = indicator.getLayoutX() < (view.controller().getTabLogin().getLayoutX()
                        + view.controller().getTabRegister().getLayoutX()) / 2;
                assertEquals(overLogin, view.controller().getTabLogin().getStyleClass().contains("auth-segment-btn-active"));
                capture(view, "07-tabs-dark-motion");
                view.controller().setTab("login");
                view.controller().dispose();
                assertTabSelection(view, view.controller().getTabLogin());
                assertNull(view.viewport().getClip());
                assertEquals(Region.USE_COMPUTED_SIZE, view.viewport().getPrefHeight());
                capture(view, "08-login-dark");
                return null;
            });
        } finally {
            fx(() -> {
                view.controller().dispose();
                view.stage().close();
                com.algorithmstudio.util.AppState.getInstance().setCurrentTheme(previousTheme);
                ThemeManager.setScene(previousScene);
                return null;
            });
        }
    }
}
