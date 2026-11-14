package com.algorithmstudio;

import com.algorithmstudio.controller.LoginController;
import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppSceneTransition;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import com.algorithmstudio.util.WindowChrome;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.EventType;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class WindowChromeTest {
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
            PauseTransition pause = new PauseTransition(Duration.millis(milliseconds));
            pause.setOnFinished(event -> result.complete(null));
            pause.play();
            return null;
        });
        result.get(5, TimeUnit.SECONDS);
    }

    private static void capture(Scene scene, String name) throws Exception {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        var image = scene.getRoot().snapshot(parameters, null);
        assertEquals(0, image.getPixelReader().getColor(0, 0).getOpacity(), 0.01, "Rounded corner must be transparent");
        assertTrue(image.getPixelReader().getColor((int) image.getWidth() / 2, 40).getOpacity() > 0.9);
        File directory = new File("target/window-chrome");
        assertTrue(directory.exists() || directory.mkdirs());
        assertTrue(ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", new File(directory, name + ".png")));
    }

    @Test void workspaceAndLoginUseRoundedFramesWithIntegratedControls() throws Exception {
        Scene previousScene = ThemeManager.getCurrentScene();
        User previousUser = AppState.getInstance().getCurrentUser();
        String previousTheme = AppState.getInstance().getCurrentTheme();
        boolean previousCollapsed = AppState.getInstance().isSidebarCollapsed();
        Stage stage = fx(() -> {
            Stage window = new Stage();
            WindowChrome.install(window);
            AppState.getInstance().setCurrentUser(new User("fixture", "", "Demo User", "", ""));
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
            Scene scene = AppSceneTransition.createScene(loader.load(), 1200, 820);
            scene.setUserData(loader.getController());
            ThemeManager.setScene(scene);
            window.setScene(scene);
            window.show();
            return window;
        });
        try {
            settle(350);
            fx(() -> {
                assertEquals(StageStyle.TRANSPARENT, stage.getStyle());
                assertEquals(Color.TRANSPARENT, stage.getScene().getFill());
                assertNull(stage.getScene().lookup(".status-bar"));
                for (String theme : new String[]{"light", "dark"}) {
                    ThemeManager.applyTheme(theme);
                    for (String id : new String[]{"windowCloseButton", "windowMinimizeButton", "windowMaximizeButton"}) {
                        Button button = (Button) stage.getScene().lookup("#" + id);
                        assertNotNull(button);
                        assertFalse(button.getAccessibleText().isBlank());
                        assertNotNull(button.getTooltip());
                    }
                    capture(stage.getScene(), "workspace-" + theme);
                }
                ((MainController) stage.getScene().getUserData()).setSidebarState(true);
                return null;
            });
            settle(300);
            fx(() -> {
                ThemeManager.applyTheme("light");
                Parent root = stage.getScene().getRoot();
                root.applyCss();
                root.layout();
                var sidebar = root.lookup("#sidebar");
                var controls = root.lookup("#windowControls");
                assertTrue(controls.localToScene(controls.getLayoutBounds()).getMaxX()
                        <= sidebar.localToScene(sidebar.getLayoutBounds()).getMaxX(), "Compact window buttons must fit inside the sidebar");
                Button close = (Button) root.lookup("#windowCloseButton");
                var dot = (javafx.scene.shape.Circle) ((StackPane) close.getGraphic()).getChildren().get(0);
                assertEquals(Color.web("#F58F8A"), dot.getFill(), "Close button must use the softer red palette");
                capture(stage.getScene(), "workspace-light-collapsed");
                ((MainController) stage.getScene().getUserData()).disposePermanently();
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                Parent authRoot = loader.load();
                Scene scene = AppSceneTransition.createScene(authRoot, 1200, 820);
                scene.setUserData(loader.getController());
                stage.setScene(scene);
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");
                return null;
            });
            settle(450);
            fx(() -> {
                assertFalse(((LoginController) stage.getScene().getUserData()).isDisposed(), "Framing must not detach or dispose auth content");
                assertNotNull(stage.getScene().lookup("#windowCloseButton"));
                capture(stage.getScene(), "login-light");
                return null;
            });
        } finally {
            fx(() -> {
                Object controller = stage.getScene().getUserData();
                if (controller instanceof MainController main) main.disposePermanently();
                if (controller instanceof LoginController login) login.dispose();
                stage.close();
                AppState.getInstance().setCurrentUser(previousUser);
                AppState.getInstance().setCurrentTheme(previousTheme);
                AppState.getInstance().setSidebarCollapsed(previousCollapsed);
                ThemeManager.setScene(previousScene);
                return null;
            });
        }
    }

    private static void mouse(Parent root, EventType<MouseEvent> type, double x, double y, double screenX, double screenY) {
        root.fireEvent(new MouseEvent(type, x, y, screenX, screenY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, false, false, false,
                new PickResult(root, x, y)));
    }

    @Test void customWindowDragsResizesMaximizesAndHonorsCloseCancellation() throws Exception {
        Stage stage = fx(() -> {
            Stage window = new Stage();
            WindowChrome.install(window);
            window.setMinWidth(400);
            window.setMinHeight(260);
            window.setScene(AppSceneTransition.createScene(new StackPane(new Label("Window test")), 640, 420));
            window.getScene().getStylesheets().setAll(ThemeManager.getThemeStylesheets("light"));
            window.setX(200); window.setY(100);
            window.show();
            return window;
        });
        try {
            fx(() -> {
                Parent root = stage.getScene().getRoot();
                mouse(root, MouseEvent.MOUSE_PRESSED, 120, 20, 320, 120);
                mouse(root, MouseEvent.MOUSE_DRAGGED, 220, 80, 420, 180);
                mouse(root, MouseEvent.MOUSE_RELEASED, 220, 80, 420, 180);
                assertEquals(300, stage.getX(), 1);
                assertEquals(160, stage.getY(), 1);
                double width = stage.getWidth(), height = stage.getHeight();
                mouse(root, MouseEvent.MOUSE_PRESSED, width - 2, height - 2, 300 + width - 2, 160 + height - 2);
                mouse(root, MouseEvent.MOUSE_DRAGGED, width + 78, height + 58, 300 + width + 78, 160 + height + 58);
                mouse(root, MouseEvent.MOUSE_RELEASED, width + 78, height + 58, 300 + width + 78, 160 + height + 58);
                assertEquals(width + 80, stage.getWidth(), 1);
                assertEquals(height + 60, stage.getHeight(), 1);
                width = stage.getWidth();
                mouse(root, MouseEvent.MOUSE_PRESSED, 2, 100, stage.getX() + 2, stage.getY() + 100);
                mouse(root, MouseEvent.MOUSE_DRAGGED, 2002, 100, stage.getX() + 2002, stage.getY() + 100);
                mouse(root, MouseEvent.MOUSE_RELEASED, 2002, 100, stage.getX() + 2002, stage.getY() + 100);
                assertEquals(400, stage.getWidth(), 1, "Resizing must respect minimum width");
                assertEquals(300 + width, stage.getX() + stage.getWidth(), 1, "West-edge resize keeps the right edge fixed");
                ((Button) root.lookup("#windowMaximizeButton")).fire();
                return null;
            });
            settle(200);
            fx(() -> {
                assertTrue(stage.isMaximized());
                assertEquals(0, ((Rectangle) stage.getScene().getRoot().getClip()).getArcWidth());
                ((Button) stage.getScene().lookup("#windowMaximizeButton")).fire();
                return null;
            });
            settle(200);
            fx(() -> {
                assertFalse(stage.isMaximized());
                assertEquals(28, ((Rectangle) stage.getScene().getRoot().getClip()).getArcWidth());
                ((Button) stage.getScene().lookup("#windowMinimizeButton")).fire();
                return null;
            });
            settle(150);
            fx(() -> {
                assertTrue(stage.isIconified(), "Minimize button must iconify the window");
                stage.setIconified(false);
                return null;
            });
            settle(150);
            fx(() -> {
                AtomicInteger requests = new AtomicInteger();
                stage.setOnCloseRequest(event -> { requests.incrementAndGet(); event.consume(); });
                ((Button) stage.getScene().lookup("#windowCloseButton")).fire();
                assertTrue(stage.isShowing(), "A cancelled close request must keep the window open");
                assertEquals(1, requests.get());
                stage.setOnCloseRequest(event -> requests.incrementAndGet());
                ((Button) stage.getScene().lookup("#windowCloseButton")).fire();
                assertEquals(2, requests.get());
                assertFalse(stage.isShowing(), "An accepted close request must close the window");
                return null;
            });
        } finally { fx(() -> { stage.close(); return null; }); }
    }

    @Test void sceneCrossfadePreservesFramesAndSupportsRetryAndCancellation() throws Exception {
        Scene previousThemeScene = ThemeManager.getCurrentScene();
        Stage stage = fx(() -> {
            Stage window = new Stage();
            WindowChrome.install(window);
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Scene scene = AppSceneTransition.createScene(loader.load(), 640, 420);
            scene.setUserData(loader.getController());
            window.setScene(scene);
            window.show();
            return window;
        });
        try {
            fx(() -> {
                Scene source = stage.getScene();
                LoginController login = (LoginController) source.getUserData();
                login.getLoginPassword().setText("FixturePassword");
                AtomicInteger sceneChanges = new AtomicInteger();
                AtomicInteger loads = new AtomicInteger();
                stage.sceneProperty().addListener((obs, before, after) -> sceneChanges.incrementAndGet());
                AppSceneTransition.start(stage, "Direct switch", () -> {
                    loads.incrementAndGet();
                    assertSame(source, stage.getScene(), "Source remains displayed until destination is ready");
                    assertTrue(login.isDisposed(), "Old authentication controller is disposed");
                    assertTrue(login.getLoginPassword().getText().isEmpty());
                    AppSceneTransition.start(stage, "Duplicate", loads::incrementAndGet);
                    Button navigation = new Button("Destination");
                    navigation.setId("btnNavOverview");
                    Scene next = AppSceneTransition.createScene(new StackPane(navigation), 640, 420);
                    assertNotNull(next.lookup("#sceneTransitionCover"));
                    stage.setScene(next);
                    ThemeManager.setScene(next);
                    AppSceneTransition.destinationReady(next);
                });
                assertEquals(1, loads.get(), "Destination loads immediately, once");
                assertEquals(1, sceneChanges.get(), "Only the destination replaces the source");
                assertTrue(AppSceneTransition.isActive());
                assertNotNull(stage.getScene().lookup("#sceneTransitionCover"));
                return null;
            });
            settle(150);
            fx(() -> {
                Node cover = stage.getScene().lookup("#sceneTransitionCover");
                assertNotNull(cover);
                assertTrue(cover.getOpacity() > 0 && cover.getOpacity() < 1, "Crossfade must have intermediate frames");
                StackPane shell = (StackPane) stage.getScene().getRoot();
                Node content = shell.getChildren().get(0);
                assertTrue(content.getTranslateY() > 0 && content.getTranslateY() < 12);
                assertTrue(content.isMouseTransparent(), "Incoming controls must ignore clicks until settled");
                File directory = new File("target/window-chrome");
                assertTrue(directory.exists() || directory.mkdirs());
                ImageIO.write(SwingFXUtils.fromFXImage(stage.getScene().snapshot(null), null), "png",
                        new File(directory, "scene-crossfade-middle.png"));
                return null;
            });
            settle(400);
            fx(() -> {
                assertFalse(AppSceneTransition.isActive());
                assertNull(stage.getScene().lookup("#sceneTransitionCover"));
                assertNotNull(stage.getScene().lookup("#windowCloseButton"));
                StackPane root = (StackPane) stage.getScene().getRoot();
                assertFalse(root.isDisabled());
                assertEquals(1, root.getOpacity(), 0.001);
                assertEquals(0, root.getTranslateY(), 0.001);
                assertEquals(0, root.getChildren().get(0).getTranslateY(), 0.001);
                assertFalse(root.getChildren().get(0).isMouseTransparent());
                assertSame(stage.getScene().lookup("#btnNavOverview"), stage.getScene().getFocusOwner());

                AtomicInteger attempts = new AtomicInteger();
                AppSceneTransition.start(stage, "Retry", () -> {
                    if (attempts.incrementAndGet() == 1) {
                        AppSceneTransition.failed();
                    } else {
                        Scene next = AppSceneTransition.createScene(new StackPane(new Label("Retried")), 640, 420);
                        stage.setScene(next);
                        AppSceneTransition.destinationReady(next);
                    }
                });
                assertTrue(AppSceneTransition.isActive());
                Button retry = stage.getScene().getRoot().lookupAll(".button").stream()
                        .filter(node -> node instanceof Button button && "Thử lại".equals(button.getText()))
                        .map(node -> (Button) node).findFirst().orElseThrow();
                retry.fire();
                assertEquals(2, attempts.get());
                assertTrue(AppSceneTransition.isActive());
                return null;
            });
            settle(550);
            fx(() -> {
                assertFalse(AppSceneTransition.isActive());
                assertNull(stage.getScene().lookup("#sceneTransitionCover"));
                assertNotNull(stage.getScene().lookup("#windowCloseButton"));
                AppSceneTransition.start(stage, "Return to login", () -> {
                    try {
                        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                        Scene next = AppSceneTransition.createScene(loader.load(), 640, 420);
                        next.setUserData(loader.getController());
                        ThemeManager.setScene(next);
                        stage.setScene(next);
                        AppSceneTransition.destinationReady(next);
                    } catch (Exception error) { throw new RuntimeException(error); }
                });
                assertTrue(((StackPane) stage.getScene().getRoot()).getChildren().get(0).getTranslateY() < 0,
                        "Returning to login must reverse the entrance direction");
                return null;
            });
            settle(550);
            fx(() -> {
                assertFalse(AppSceneTransition.isActive());
                assertSame(stage.getScene().lookup("#loginUsername"), stage.getScene().getFocusOwner());
                AppSceneTransition.start(stage, "Cancel during motion", () -> {
                    Scene next = AppSceneTransition.createScene(new StackPane(new Label("Cancelled")), 640, 420);
                    stage.setScene(next);
                    AppSceneTransition.destinationReady(next);
                });
                return null;
            });
            settle(100);
            fx(() -> {
                assertTrue(AppSceneTransition.isActive());
                stage.hide();
                assertFalse(AppSceneTransition.isActive());
                assertNull(stage.getScene().lookup("#sceneTransitionCover"));
                assertEquals(1, ((StackPane) stage.getScene().getRoot()).getChildren().get(0).getOpacity(), 0.001);
                return null;
            });
            settle(500);
            fx(() -> {
                assertFalse(AppSceneTransition.isActive(), "Cancellation must stop queued animation callbacks");
                return null;
            });
        } finally {
            fx(() -> {
                AppSceneTransition.cancel();
                stage.close();
                ThemeManager.setScene(previousThemeScene);
                return null;
            });
        }
    }
}
