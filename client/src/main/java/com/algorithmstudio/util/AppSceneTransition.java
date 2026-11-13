package com.algorithmstudio.util;

import javafx.geometry.Pos;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

/** Direct scene changes between authentication and the workspace, with guarded loading and retry. */
public final class AppSceneTransition {
    private static boolean active;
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
        if (!stage.getProperties().containsKey(HANDLER_KEY)) {
            stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, e -> cancel());
            stage.getProperties().put(HANDLER_KEY, Boolean.TRUE);
        }
        Scene previous = stage.getScene();
        // Replacing Stage.scene does not detach the previous scene's controllers.
        if (previous.getUserData() instanceof com.algorithmstudio.controller.MainController main) main.disposePermanently();
        if (previous.getUserData() instanceof com.algorithmstudio.controller.LoginController login) login.dispose();
        load.run();
    }

    public static Scene createScene(Parent root, double width, double height) {
        return new Scene(root instanceof StackPane ? root : new StackPane(root), width, height);
    }

    public static void destinationReady(Scene scene) {
        if (!active || owner.getScene() != scene) return;
        Node focus = scene.lookup("#loginUsername");
        if (focus == null) focus = scene.lookup("#btnNavOverview");
        if (focus != null) focus.requestFocus();
        active = false; destination = null; owner = null;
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

    public static void cancel() {
        active = false; owner = null; destination = null;
    }
}
