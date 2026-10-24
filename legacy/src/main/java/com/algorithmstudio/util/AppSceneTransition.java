package com.algorithmstudio.util;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.stage.*;
import javafx.util.Duration;

/** One bounded, input-blocking bridge between the authentication and workspace scenes. */
public final class AppSceneTransition {
    private static boolean active;
    private static long generation;
    private static Animation animation;
    private static PauseTransition loadDelay;
    private static Stage owner;
    private static Runnable destination;
    private static String caption;
    private static final String HANDLER_KEY = AppSceneTransition.class.getName();
    private AppSceneTransition() {}
    public static boolean isActive() { return active; }

    public static void start(Stage stage, String message, Runnable load) {
        if (active || stage == null) return;
        if (stage.getScene() == null || !stage.isShowing()) { load.run(); return; }
        active = true; owner = stage; destination = load; caption = message;
        long token = ++generation;
        if (!stage.getProperties().containsKey(HANDLER_KEY)) {
            stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, e -> cancel());
            stage.getProperties().put(HANDLER_KEY, Boolean.TRUE);
        }
        Scene previous = stage.getScene();
        ImageView image = new ImageView(previous.snapshot(null));
        // Replacing Stage.scene does not detach the old Scene's nodes. Dispose
        // explicitly, including the account-page logout route.
        if (previous.getUserData() instanceof com.algorithmstudio.controller.MainController main) main.disposePermanently();
        if (previous.getUserData() instanceof com.algorithmstudio.controller.LoginController login) login.dispose();
        image.setPreserveRatio(false);
        StackPane curtain = curtain(message);
        StackPane bridge = new StackPane(curtain, image);
        image.fitWidthProperty().bind(bridge.widthProperty());
        image.fitHeightProperty().bind(bridge.heightProperty());
        stage.setScene(new Scene(bridge, previous.getWidth(), previous.getHeight()));
        // The old screenshot retreats into the brand screen before FXML is loaded.
        FadeTransition fade = new FadeTransition(Duration.millis(180), image);
        fade.setFromValue(1); fade.setToValue(0);
        fade.setInterpolator(Interpolator.EASE_BOTH);
        fade.setOnFinished(e -> {
            bridge.getChildren().remove(image);
            image.setImage(null);
            loadDelay = new PauseTransition(Duration.millis(90));
            loadDelay.setOnFinished(event -> {
                if (!active || token != generation || !stage.isShowing()) return;
                // Give the bridge a painted pulse; never create JavaFX controls on a worker.
                Platform.runLater(() -> {
                    if (active && token == generation && stage.isShowing()) load.run();
                });
            });
            loadDelay.play();
        });
        animation = fade;
        fade.play();
    }

    public static Scene createScene(Parent root, double width, double height) {
        if (!active) return new Scene(root, width, height);
        StackPane wrapper = new StackPane(root, curtain(caption));
        root.setOpacity(0); root.setTranslateY(10); root.setDisable(true);
        return new Scene(wrapper, width, height);
    }

    public static void destinationReady(Scene scene) {
        if (!active || owner.getScene() != scene) return;
        StackPane wrapper = (StackPane) scene.getRoot();
        Node content = wrapper.getChildren().get(0);
        Node cover = wrapper.getChildren().get(1);
        Timeline reveal = new Timeline(new KeyFrame(Duration.millis(300),
                new KeyValue(content.opacityProperty(), 1, Interpolator.EASE_OUT),
                new KeyValue(content.translateYProperty(), 0, Interpolator.EASE_OUT),
                new KeyValue(cover.opacityProperty(), 0, Interpolator.EASE_BOTH)));
        reveal.setOnFinished(e -> {
            wrapper.getChildren().remove(cover);
            content.setDisable(false);
            Node focus = scene.lookup("#loginUsername");
            if (focus == null) focus = scene.lookup("#btnNavOverview");
            if (focus != null) focus.requestFocus();
            active = false; animation = null; destination = null; owner = null;
        });
        animation = reveal;
        reveal.play();
    }

    public static void failed() {
        if (!active || owner == null) return;
        Stage stage = owner;
        Runnable retry = destination;
        Button button = new Button("Thử lại");
        button.setOnAction(e -> { cancel(); start(stage, caption, retry); });
        VBox box = new VBox(16, new Label("Không thể mở màn hình. Vui lòng thử lại."), button);
        box.setAlignment(Pos.CENTER);
        StackPane panel = new StackPane(box);
        panel.setStyle("-fx-background-color: #edf4ff;");
        stage.setScene(new Scene(panel, stage.getScene().getWidth(), stage.getScene().getHeight()));
    }

    private static StackPane curtain(String message) {
        StackPane mark = new StackPane(IconHelper.createIcon("waypoints", 38, "transition-mark"));
        SVGPath glyph = (SVGPath) ((StackPane) mark.getChildren().get(0)).getChildren().get(0);
        glyph.setFill(Color.TRANSPARENT); glyph.setStroke(Color.web("#5264ae")); glyph.setStrokeWidth(1.6);
        mark.setMinSize(72,72); mark.setPrefSize(72,72); mark.setMaxSize(72,72);
        mark.setStyle("-fx-background-color: #edf2ff; -fx-background-radius: 20;");
        Label title = new Label("Algorithm Studio");
        title.setStyle("-fx-font-size: 22; -fx-font-weight: bold; -fx-text-fill: #233653;");
        Label status = new Label(message);
        status.setStyle("-fx-font-size: 13; -fx-text-fill: #596a86;");
        VBox content = new VBox(16,mark,title,status);
        content.setAlignment(Pos.CENTER);
        StackPane pane = new StackPane(content);
        pane.setId("sceneTransitionCover");
        pane.setStyle("-fx-background-color: linear-gradient(to bottom right, #edf4ff, #f2effa, #ecf8f5);");
        if ("dark".equalsIgnoreCase(AppState.getInstance().getCurrentTheme())) {
            pane.setStyle("-fx-background-color: linear-gradient(to bottom right, #111c30, #211c35, #102d32);");
            mark.setStyle("-fx-background-color: #253149; -fx-background-radius: 20;");
            glyph.setStroke(Color.web("#bdcaff"));
            title.setStyle("-fx-font-size: 22; -fx-font-weight: bold; -fx-text-fill: #edf3ff;");
            status.setStyle("-fx-font-size: 13; -fx-text-fill: #bac6dc;");
        }
        pane.setPickOnBounds(true);
        pane.addEventFilter(javafx.scene.input.KeyEvent.ANY, e -> e.consume());
        pane.addEventFilter(javafx.scene.input.MouseEvent.ANY, e -> e.consume());
        pane.setFocusTraversable(true);
        return pane;
    }

    public static void cancel() {
        ++generation;
        if (animation != null) animation.stop();
        if (loadDelay != null) loadDelay.stop();
        if (owner != null && owner.getScene() != null && owner.getScene().getRoot() instanceof StackPane wrapper
                && wrapper.getChildren().size() == 2 && wrapper.getChildren().get(1).getId() != null
                && wrapper.getChildren().get(1).getId().equals("sceneTransitionCover")) {
            Node content = wrapper.getChildren().get(0);
            content.setOpacity(1); content.setTranslateY(0); content.setDisable(false);
            wrapper.getChildren().remove(1);
        }
        active = false; animation = null; loadDelay = null; owner = null; destination = null;
    }
}
