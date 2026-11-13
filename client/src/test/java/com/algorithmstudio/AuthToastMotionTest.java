package com.algorithmstudio;

import com.algorithmstudio.controller.LoginController;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class AuthToastMotionTest {
    private record View(Parent root, Stage stage, LoginController controller) {}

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
        CompletableFuture<Void> result = new CompletableFuture<>();
        fx(() -> {
            PauseTransition wait = new PauseTransition(Duration.millis(milliseconds));
            wait.setOnFinished(event -> result.complete(null));
            wait.play();
            return null;
        });
        result.get(6, TimeUnit.SECONDS);
    }

    private static Timeline animation(LoginController controller) throws Exception {
        var field = LoginController.class.getDeclaredField("toastTransition");
        field.setAccessible(true);
        return (Timeline) field.get(controller);
    }

    private static void showMessage(LoginController controller, String message, String kind) throws Exception {
        var method = LoginController.class.getDeclaredMethod("showToast", String.class, String.class);
        method.setAccessible(true);
        method.invoke(controller, message, kind);
    }

    private View open() throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
        Parent root = loader.load();
        Scene scene = new Scene(root, 1200, 820);
        ThemeManager.setScene(scene);
        ThemeManager.applyTheme("light");
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        return new View(root, stage, loader.getController());
    }

    private static void capture(View view, String name) throws Exception {
        Path folder = Path.of("target", "auth-toast");
        Files.createDirectories(folder);
        view.root().applyCss();
        view.root().layout();
        ImageIO.write(SwingFXUtils.fromFXImage(view.root().snapshot(null, null), null),
                "png", folder.resolve(name + ".png").toFile());
    }

    @Test void toastTravelsThroughReadableCenterAndReplacesMessagesWithoutMovingTheForm() throws Exception {
        Scene previous = ThemeManager.getCurrentScene();
        String previousTheme = AppState.getInstance().getCurrentTheme();
        View view = fx(this::open);
        try {
            settle(450);
            fx(() -> {
                var controller = view.controller();
                Label toast = controller.getAuthToast();
                Region glass = (Region) view.root().lookup("#authGlassCard");
                double height = glass.getHeight();
                controller.getBtnSubmitLogin().fire();
                assertTrue(toast.isVisible());
                assertTrue(toast.getText().contains("tên đăng nhập"));
                assertNull(toast.getGraphic(), "Toast has no icon");
                assertFalse(toast.isFocusTraversable());
                assertEquals(controller.getLoginUsername(), view.stage().getScene().getFocusOwner());
                Timeline motion = animation(controller);
                motion.pause();
                view.root().applyCss();
                view.root().layout();
                assertEquals(height, glass.getHeight(), 0.1);
                motion.jumpTo(Duration.ZERO);
                assertTrue(toast.getBoundsInParent().getMaxX() < 0, "Starts outside the left edge");
                motion.jumpTo(Duration.millis(400));
                double centerStart = toast.getTranslateX();
                assertEquals(1, toast.getOpacity(), 0.001);
                assertTrue(Math.abs(centerStart) < 25);
                motion.jumpTo(Duration.millis(1400));
                assertEquals(1, toast.getOpacity(), 0.001, "Text stays fully visible throughout the slow drift");
                capture(view, "01-warning-center-light");
                motion.jumpTo(Duration.millis(2400));
                assertEquals(1, toast.getOpacity(), 0.001);
                assertTrue(toast.getTranslateX() > centerStart);
                assertTrue(toast.getTranslateX() - centerStart < 50, "Two-second center movement is subtle");
                motion.jumpTo(Duration.millis(2700));
                assertTrue(toast.getBoundsInParent().getMinX() > view.root().getLayoutBounds().getWidth());
                assertEquals(0, toast.getOpacity(), 0.001);
                motion.jumpTo(Duration.millis(1000));
                double replacementStart = toast.getTranslateX();
                controller.getLoginUsername().setText("student");
                controller.getBtnSubmitLogin().fire();
                assertTrue(toast.getText().contains("mật khẩu"));
                assertEquals(replacementStart, toast.getTranslateX(), 0.1, "Replacement preserves current position");
                assertEquals(Animation.Status.STOPPED, motion.getStatus());
                Timeline replacement = animation(controller);
                replacement.pause();
                replacement.jumpTo(Duration.millis(1000));
                toast.getOnMouseEntered().handle(null);
                assertEquals(Animation.Status.PAUSED, replacement.getStatus());
                toast.getOnMouseExited().handle(null);
                assertEquals(Animation.Status.RUNNING, replacement.getStatus());
                controller.setTab("register");
                assertFalse(toast.isVisible());
                assertNull(animation(controller));
                return null;
            });
            settle(450);
            fx(() -> {
                view.stage().setWidth(440);
                view.stage().setHeight(520);
                view.root().getStyleClass().add("compact-height");
                ThemeManager.applyTheme("dark");
                return null;
            });
            settle(200);
            fx(() -> {
                String message = "Không thể kết nối tới máy chủ. Vui lòng kiểm tra kết nối mạng và thử đăng nhập lại sau.";
                showMessage(view.controller(), message, "error");
                Label toast = view.controller().getAuthToast();
                Timeline motion = animation(view.controller());
                motion.pause();
                motion.jumpTo(Duration.millis(1400));
                ScrollPane scroll = (ScrollPane) view.root().lookup("#authScrollPane");
                scroll.setVvalue(1);
                view.root().applyCss();
                view.root().layout();
                var bounds = toast.localToParent(toast.getLayoutBounds());
                assertEquals(view.root().getLayoutBounds().getHeight() - 24, bounds.getMaxY(), 1);
                assertTrue(bounds.getMinX() >= 0);
                assertTrue(bounds.getMaxX() <= view.root().getLayoutBounds().getWidth());
                assertTrue(toast.getHeight() > 50, "Long text wraps inside the small window");
                assertEquals(toast.getText(), toast.getAccessibleText());
                assertTrue(toast.getStyleClass().contains("auth-toast-error"));
                assertNull(toast.getGraphic());
                capture(view, "02-error-dark-compact-scrolled");
                view.controller().dispose();
                assertFalse(toast.isVisible());
                assertEquals(Animation.Status.STOPPED, motion.getStatus());
                assertNull(animation(view.controller()));
                return null;
            });
        } finally {
            fx(() -> {
                view.controller().dispose();
                view.stage().close();
                AppState.getInstance().setCurrentTheme(previousTheme);
                ThemeManager.setScene(previous);
                return null;
            });
        }
    }

    @Test void toastAutomaticallyDismissesAfterEntranceSlowCenterAndExit() throws Exception {
        Scene previous = ThemeManager.getCurrentScene();
        String previousTheme = AppState.getInstance().getCurrentTheme();
        View view = fx(this::open);
        try {
            settle(450);
            fx(() -> {
                showMessage(view.controller(), "Đăng ký thành công! Vui lòng nhập mật khẩu để đăng nhập.", "success");
                animation(view.controller()).play();
                return null;
            });
            settle(650);
            fx(() -> {
                assertTrue(view.controller().getAuthToast().isVisible());
                assertEquals(1, view.controller().getAuthToast().getOpacity(), 0.001);
                capture(view, "03-success-center-light");
                return null;
            });
            settle(2300);
            fx(() -> {
                assertFalse(view.controller().getAuthToast().isVisible());
                assertNull(animation(view.controller()));
                return null;
            });
        } finally {
            fx(() -> {
                view.controller().dispose();
                view.stage().close();
                AppState.getInstance().setCurrentTheme(previousTheme);
                ThemeManager.setScene(previous);
                return null;
            });
        }
    }
}
