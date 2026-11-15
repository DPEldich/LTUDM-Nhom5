package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MainNavigationMotionTest {
    @Test void navigationStaysResponsiveAndSettlesAfterRapidSwitchesHideAndDisposal() throws Exception {
        try { Platform.startup(() -> {}); } catch (IllegalStateException alreadyStarted) {}
        Platform.setImplicitExit(false);
        AppState state = AppState.getInstance();
        User previousUser = state.getCurrentUser();
        String previousTheme = state.getCurrentTheme();
        boolean previousCollapsed = state.isSidebarCollapsed();
        Scene previousScene = ThemeManager.getCurrentScene();
        Stage[] stage = new Stage[1];
        MainController[] main = new MainController[1];
        StackPane[] area = new StackPane[1];
        boolean motionEnabled = !Boolean.FALSE.equals(java.awt.Toolkit.getDefaultToolkit()
                .getDesktopProperty("win.clientAreaAnimation"));
        try {
            fx(() -> {
                state.setCurrentUser(new User("motion", "", "Motion Test", "", ""));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Scene scene = new Scene(loader.load(), 1366, 900);
                main[0] = loader.getController();
                area[0] = (StackPane) loader.getNamespace().get("contentArea");
                assertSettled(area[0]);
                ThemeManager.setScene(scene);
                stage[0] = new Stage();
                stage[0].setScene(scene);
                stage[0].show();
            });
            for (String theme : List.of("light", "dark")) {
                fx(() -> {
                    state.setCurrentTheme(theme);
                    ThemeManager.applyTheme(theme);
                    for (String route : List.of("graph", "cpu", "datasets", "contributions", "account", "overview")) {
                        state.setSuppressCalculationOnNavigation(true);
                        main[0].showView(route);
                        assertSingleView(area[0]);
                    }
                    List<Node> cached = List.copyOf(area[0].getChildren());
                    for (String route : List.of("cpu", "graph", "account", "datasets")) {
                        state.setSuppressCalculationOnNavigation(true);
                        main[0].showView(route);
                    }
                    assertEquals(cached, area[0].getChildren(), "Switching keeps cached workspaces attached");
                    assertTrue(cached.stream().allMatch(node -> node.getScene() == stage[0].getScene()));
                    assertSingleView(area[0]);
                    assertFalse(area[0].isDisabled());
                    assertFalse(area[0].isMouseTransparent());
                    stage[0].getScene().getRoot().applyCss();
                    stage[0].getScene().getRoot().layout();
                    TextField search = (TextField) area[0].lookup("#searchField");
                    search.setText("CPU");
                    assertEquals("CPU", search.getText(), "The incoming tab accepts input during motion");
                    if (motionEnabled) {
                        assertTrue(area[0].getOpacity() < 1);
                        assertTrue(area[0].getTranslateY() > 0);
                    } else {
                        assertSettled(area[0]);
                    }
                });
                after(90, () -> {
                    if (motionEnabled) {
                        assertTrue(area[0].getOpacity() > 0.55 && area[0].getOpacity() < 1,
                                "Opacity progresses through intermediate frames");
                        assertTrue(area[0].getTranslateY() > 0 && area[0].getTranslateY() < 10,
                                "The incoming page slides toward its resting position");
                    }
                    double opacity = area[0].getOpacity();
                    main[0].showView("datasets");
                    assertEquals(opacity, area[0].getOpacity(), "Reselecting the active tab does not restart motion");
                });
                after(250, () -> assertSettled(area[0]));
            }
            fx(() -> {
                main[0].showView("overview");
                stage[0].hide();
                assertSettled(area[0]);
                stage[0].show();
                main[0].showView("account");
                main[0].disposePermanently();
                assertSettled(area[0]);
            });
            after(250, () -> assertSettled(area[0]));
        } finally {
            fx(() -> {
                if (main[0] != null) main[0].disposePermanently();
                if (stage[0] != null) stage[0].close();
                state.setCurrentUser(previousUser);
                state.setCurrentTheme(previousTheme);
                state.setSidebarCollapsed(previousCollapsed);
                state.clearSuppressCalculationOnNavigation();
                ThemeManager.setScene(previousScene);
            });
        }
    }

    private static void assertSingleView(StackPane area) {
        assertEquals(1, area.getChildren().stream().filter(Node::isVisible).count());
        assertEquals(1, area.getChildren().stream().filter(Node::isManaged).count());
    }

    private static void assertSettled(StackPane area) {
        assertEquals(1, area.getOpacity(), 0.001);
        assertEquals(0, area.getTranslateY(), 0.001);
    }

    private static void after(double millis, FxAction action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        fx(() -> {
            PauseTransition pause = new PauseTransition(Duration.millis(millis));
            pause.setOnFinished(event -> complete(done, action));
            pause.play();
        });
        done.get(10, TimeUnit.SECONDS);
    }

    private static void fx(FxAction action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> complete(done, action));
        done.get(10, TimeUnit.SECONDS);
    }

    private static void complete(CompletableFuture<Void> done, FxAction action) {
        try { action.run(); done.complete(null); }
        catch (Throwable error) { done.completeExceptionally(error); }
    }

    @FunctionalInterface private interface FxAction { void run() throws Exception; }
}
