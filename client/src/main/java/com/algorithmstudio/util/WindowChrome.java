package com.algorithmstudio.util;

import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.WindowEvent;

/** Rounded application window with integrated controls and native close-request semantics. */
public final class WindowChrome {
    private static final double EDGE = 6;
    private final Stage stage;
    private Rectangle clip;
    private Cursor resizing;
    private boolean dragging;
    private double mouseX, mouseY, windowX, windowY, width, height;

    private WindowChrome(Stage stage) {
        this.stage = stage;
        stage.initStyle(StageStyle.TRANSPARENT);
        stage.sceneProperty().addListener((obs, before, after) -> attach(after));
        stage.maximizedProperty().addListener((obs, before, after) -> updateCorners());
        stage.fullScreenProperty().addListener((obs, before, after) -> updateCorners());
        if (stage.getScene() != null) attach(stage.getScene());
    }

    public static void install(Stage stage) {
        if (!stage.getProperties().containsKey(WindowChrome.class)) {
            stage.getProperties().put(WindowChrome.class, new WindowChrome(stage));
        }
    }

    private void attach(Scene scene) {
        if (scene == null) return;
        // Application scenes use a StackPane before entering a Scene, avoiding lifecycle detach/reattach.
        StackPane root = (StackPane) scene.getRoot();
        scene.setFill(Color.TRANSPARENT);
        root.getStyleClass().add("app-window");
        clip = new Rectangle();
        clip.widthProperty().bind(root.widthProperty());
        clip.heightProperty().bind(root.heightProperty());
        root.setClip(clip);
        updateCorners();

        boolean authView = root.lookup(".auth-view") != null;
        Button close = control("windowCloseButton", "Đóng cửa sổ", "×", authView ? "#EAA6A3" : "#F58F8A");
        close.setOnAction(event -> Event.fireEvent(stage, new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST)));
        Button minimize = control("windowMinimizeButton", "Thu nhỏ cửa sổ", "−", authView ? "#EBD39B" : "#F4CE78");
        minimize.setOnAction(event -> stage.setIconified(true));
        Button maximize = control("windowMaximizeButton", "Phóng to hoặc khôi phục cửa sổ", "+", authView ? "#A4D5AE" : "#82D58F");
        maximize.disableProperty().bind(stage.resizableProperty().not());
        maximize.setOnAction(event -> stage.setMaximized(!stage.isMaximized()));
        HBox controls = new HBox(close, minimize, maximize);
        controls.setId("windowControls");
        controls.getStyleClass().add("window-controls");
        controls.setMaxSize(HBox.USE_PREF_SIZE, HBox.USE_PREF_SIZE);
        StackPane.setAlignment(controls, Pos.TOP_LEFT);
        StackPane.setMargin(controls, new Insets(8, 0, 0, 12));
        root.getChildren().add(controls);
        if (root.lookup("#sidebar") instanceof Region sidebar) {
            Runnable alignControls = () -> {
                boolean compact = sidebar.getWidth() > 0 && sidebar.getWidth() < 100;
                controls.getStyleClass().remove("window-controls-compact");
                if (compact) controls.getStyleClass().add("window-controls-compact");
                StackPane.setMargin(controls, new Insets(8, 0, 0, compact ? 4 : 12));
            };
            sidebar.widthProperty().addListener((obs, before, after) -> alignControls.run());
            alignControls.run();
        }

        scene.addEventFilter(MouseEvent.MOUSE_MOVED, event -> {
            if (resizing == null && !dragging) scene.setCursor(edgeAt(event));
        });
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() != MouseButton.PRIMARY) return;
            resizing = edgeAt(event);
            if (resizing == Cursor.DEFAULT) resizing = null;
            dragging = resizing == null && canDrag(event) && !stage.isMaximized() && !stage.isFullScreen();
            if (resizing == null && !dragging) return;
            mouseX = event.getScreenX(); mouseY = event.getScreenY();
            windowX = stage.getX(); windowY = stage.getY();
            width = stage.getWidth(); height = stage.getHeight();
            event.consume();
        });
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> {
            if (resizing != null) resize(event.getScreenX() - mouseX, event.getScreenY() - mouseY);
            else if (dragging) {
                stage.setX(windowX + event.getScreenX() - mouseX);
                stage.setY(windowY + event.getScreenY() - mouseY);
            } else return;
            event.consume();
        });
        scene.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (resizing != null || dragging) event.consume();
            resizing = null;
            dragging = false;
            scene.setCursor(Cursor.DEFAULT);
        });
        scene.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2
                    && canDrag(event) && stage.isResizable() && !stage.isFullScreen()) {
                stage.setMaximized(!stage.isMaximized());
                event.consume();
            }
        });
    }

    private Button control(String id, String accessibleText, String glyph, String color) {
        Circle dot = new Circle(6, Color.web(color));
        dot.setStroke(Color.web("#000000", 0.12));
        Label mark = new Label(glyph);
        mark.getStyleClass().add("window-control-glyph");
        mark.setMouseTransparent(true);
        Button button = new Button();
        button.setId(id);
        button.getStyleClass().add("window-control");
        button.setGraphic(new StackPane(dot, mark));
        button.setAccessibleText(accessibleText);
        button.setTooltip(new Tooltip(accessibleText));
        return button;
    }

    private void updateCorners() {
        if (clip == null) return;
        double arc = stage.isMaximized() || stage.isFullScreen() ? 0 : 28;
        clip.setArcWidth(arc);
        clip.setArcHeight(arc);
    }

    private boolean canDrag(MouseEvent event) {
        for (Node node = event.getTarget() instanceof Node target ? target : null; node != null; node = node.getParent()) {
            if (node instanceof ButtonBase || node instanceof TextInputControl || node instanceof ComboBoxBase<?>
                    || node instanceof ScrollBar) return false;
            if (node.getStyleClass().contains("shell-header") || node.getStyleClass().contains("sidebar-brand-box")
                    || "brandHeader".equals(node.getId())) return true;
        }
        return event.getSceneY() < 40;
    }

    private Cursor edgeAt(MouseEvent event) {
        if (!stage.isResizable() || stage.isMaximized() || stage.isFullScreen()) return Cursor.DEFAULT;
        boolean left = event.getSceneX() < EDGE, right = event.getSceneX() > stage.getScene().getWidth() - EDGE;
        boolean top = event.getSceneY() < EDGE, bottom = event.getSceneY() > stage.getScene().getHeight() - EDGE;
        if (top && left) return Cursor.NW_RESIZE;
        if (top && right) return Cursor.NE_RESIZE;
        if (bottom && left) return Cursor.SW_RESIZE;
        if (bottom && right) return Cursor.SE_RESIZE;
        if (left) return Cursor.W_RESIZE;
        if (right) return Cursor.E_RESIZE;
        if (top) return Cursor.N_RESIZE;
        if (bottom) return Cursor.S_RESIZE;
        return Cursor.DEFAULT;
    }

    private void resize(double dx, double dy) {
        boolean west = resizing == Cursor.W_RESIZE || resizing == Cursor.NW_RESIZE || resizing == Cursor.SW_RESIZE;
        boolean east = resizing == Cursor.E_RESIZE || resizing == Cursor.NE_RESIZE || resizing == Cursor.SE_RESIZE;
        boolean north = resizing == Cursor.N_RESIZE || resizing == Cursor.NW_RESIZE || resizing == Cursor.NE_RESIZE;
        boolean south = resizing == Cursor.S_RESIZE || resizing == Cursor.SW_RESIZE || resizing == Cursor.SE_RESIZE;
        if (west || east) {
            double next = Math.max(stage.getMinWidth(), Math.min(stage.getMaxWidth(), width + (west ? -dx : dx)));
            if (west) stage.setX(windowX + width - next);
            stage.setWidth(next);
        }
        if (north || south) {
            double next = Math.max(stage.getMinHeight(), Math.min(stage.getMaxHeight(), height + (north ? -dy : dy)));
            if (north) stage.setY(windowY + height - next);
            stage.setHeight(next);
        }
    }
}
