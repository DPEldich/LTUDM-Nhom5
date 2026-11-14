package com.algorithmstudio.util;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.*;
import javafx.util.Duration;

/** Snapshot crossfade between authentication and the workspace, with guarded loading and retry. */
public final class AppSceneTransition {
    private static boolean active;
    private static Stage owner;
    private static Runnable destination;
    private static String caption;
    private static WritableImage snapshot;
    private static ImageView cover;
    private static Node incoming;
    private static Scene transitioningScene;
    private static Timeline motion;
    private static boolean incomingMouseTransparent;
    private static final EventHandler<KeyEvent> BLOCK_KEYS = event -> event.consume();
    private static final String HANDLER_KEY = AppSceneTransition.class.getName();
    private AppSceneTransition() {}
    public static boolean isActive() { return active; }

    public static void start(Stage stage, String message, Runnable load) {
        if (active || stage == null) return;
        if (stage.getScene() == null || !stage.isShowing()) { load.run(); return; }
        active = true; owner = stage; destination = load; caption = message;
        if (!stage.getProperties().containsKey(HANDLER_KEY)) {
            stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, e -> cancel());
            stage.getProperties().put(HANDLER_KEY, Boolean.TRUE);
        }
        Scene previous = stage.getScene();
        snapshot = previous.snapshot(null);
        // Replacing Stage.scene does not detach the previous scene's controllers.
        if (previous.getUserData() instanceof com.algorithmstudio.controller.MainController main) main.disposePermanently();
        if (previous.getUserData() instanceof com.algorithmstudio.controller.LoginController login) login.dispose();
        load.run();
    }

    public static Scene createScene(Parent root, double width, double height) {
        StackPane shell = new StackPane(root);
        Scene scene = new Scene(shell, width, height);
        if (active && snapshot != null) {
            incoming = root;
            incomingMouseTransparent = root.isMouseTransparent();
            root.setMouseTransparent(true);
            root.setOpacity(0);
            root.setTranslateY(root.getStyleClass().contains("auth-view") ? -12 : 12);
            cover = new ImageView(snapshot);
            cover.setId("sceneTransitionCover");
            cover.setPreserveRatio(false);
            cover.fitWidthProperty().bind(shell.widthProperty());
            cover.fitHeightProperty().bind(shell.heightProperty());
            shell.getChildren().add(cover);
            transitioningScene = scene;
            scene.addEventFilter(KeyEvent.ANY, BLOCK_KEYS);
        }
        return scene;
    }

    public static void destinationReady(Scene scene) {
        if (!active || owner.getScene() != scene) return;
        if (scene != transitioningScene) { finish(scene); return; }
        // Wait for CSS/layout and the destination controller's queued entrance setup before revealing it.
        Platform.runLater(() -> {
            if (!active || transitioningScene != scene || owner.getScene() != scene) return;
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            motion = new Timeline(new KeyFrame(Duration.millis(420),
                    new KeyValue(cover.opacityProperty(), 0, Interpolator.EASE_BOTH),
                    new KeyValue(incoming.opacityProperty(), 1, Interpolator.EASE_BOTH),
                    new KeyValue(incoming.translateYProperty(), 0, Interpolator.EASE_OUT)));
            motion.setOnFinished(event -> finish(scene));
            motion.play();
        });
    }

    private static void finish(Scene scene) {
        cancel();
        Node focus = scene.lookup("#loginUsername");
        if (focus == null) focus = scene.lookup("#btnNavOverview");
        if (focus != null) focus.requestFocus();
    }

    public static void failed() {
        if (!active || owner == null) return;
        Stage stage = owner;
        Runnable retry = destination;
        String message = caption;
        clearMotion();
        Button button = new Button("Thử lại");
        button.setOnAction(e -> { cancel(); start(stage, message, retry); });
        VBox box = new VBox(16, new Label("Không thể mở màn hình. Vui lòng thử lại."), button);
        box.setAlignment(Pos.CENTER);
        StackPane panel = new StackPane(box);
        panel.setStyle("-fx-background-color: #edf4ff;");
        stage.setScene(new Scene(panel, stage.getScene().getWidth(), stage.getScene().getHeight()));
    }

    public static void cancel() {
        clearMotion();
        active = false; owner = null; destination = null;
    }

    private static void clearMotion() {
        if (motion != null) { motion.stop(); motion = null; }
        if (transitioningScene != null) transitioningScene.removeEventFilter(KeyEvent.ANY, BLOCK_KEYS);
        if (incoming != null) {
            incoming.setOpacity(1);
            incoming.setTranslateY(0);
            incoming.setMouseTransparent(incomingMouseTransparent);
        }
        if (cover != null) {
            cover.fitWidthProperty().unbind();
            cover.fitHeightProperty().unbind();
            if (cover.getParent() instanceof StackPane shell) shell.getChildren().remove(cover);
            cover.setImage(null);
        }
        cover = null; snapshot = null; incoming = null; transitioningScene = null;
    }
}
