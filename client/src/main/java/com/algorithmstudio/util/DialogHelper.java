package com.algorithmstudio.util;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

/**
 * Shared small-scoped Dialog and Alert styling helper.
 * Enforces the Soft Profile design contract:
 * - 28px rounded corners with transparent window fill
 * - High typographic hierarchy (22px title, 13px muted description, 14px body)
 * - Exact palette tokens:
 *     Light: Surface #E6E9EE, Foreground #5A6399
 *     Dark:  Surface #0A0C21, Foreground #B6BCD4
 * - Pill-shaped action buttons with danger accent for destructive actions
 * - Draggable header (non-interactive header area only, no whole-pane dragging)
 * - Safe escape handling and no automatic Enter execution on destructive alerts
 * - Screen visual bounds clamping and responsive text wrapping/scrolling
 */
public class DialogHelper {

    private DialogHelper() {}

    /** Reuses authentication glass and blurs only the owning window while this dialog is visible. */
    public static void useGlassSurface(Dialog<?> dialog) {
        if (dialog == null || dialog.getDialogPane() == null) return;
        DialogPane pane = dialog.getDialogPane();
        if (pane.getProperties().putIfAbsent("glass-dialog-installed", Boolean.TRUE) != null) return;
        pane.getStyleClass().add("auth-glass-card");
        Node[] backdrop = new Node[1];
        javafx.scene.effect.Effect[] previousEffect = new javafx.scene.effect.Effect[1];
        javafx.scene.effect.GaussianBlur blur = new javafx.scene.effect.GaussianBlur(8);
        dialog.showingProperty().addListener((obs, before, showing) -> {
            if (showing) {
                Window owner = dialog.getOwner();
                if (owner == null || owner.getScene() == null) return;
                Node shell = owner.getScene().lookup("#primaryShell");
                backdrop[0] = shell != null ? shell : owner.getScene().getRoot();
                previousEffect[0] = backdrop[0].getEffect();
                backdrop[0].setEffect(blur);
            } else {
                if (backdrop[0] != null && backdrop[0].getEffect() == blur) {
                    backdrop[0].setEffect(previousEffect[0]);
                }
                backdrop[0] = null;
                previousEffect[0] = null;
            }
        });
    }

    /**
     * Styles any JavaFX Dialog or Alert according to the Soft Profile contract.
     */
    public static void styleDialog(Dialog<?> dialog, Window owner) {
        if (dialog == null) return;

        if (owner != null) {
            try {
                dialog.initOwner(owner);
            } catch (IllegalStateException ignored) {
                // Window/stage already initialized
            }
        } else if (ThemeManager.getCurrentWindow() != null) {
            try {
                dialog.initOwner(ThemeManager.getCurrentWindow());
            } catch (IllegalStateException ignored) {
                // Window/stage already initialized
            }
        }

        try {
            dialog.initStyle(StageStyle.TRANSPARENT);
        } catch (IllegalStateException ignored) {
            // Stage style already initialized
        }

        DialogPane pane = dialog.getDialogPane();
        if (pane == null) return;

        pane.getStyleClass().add("custom-dialog-pane");
        ThemeManager.registerSurface(pane);

        // Cap surface width and height to visual bounds
        Rectangle2D vb = Screen.getPrimary().getVisualBounds();
        if (owner != null && owner.getScene() != null) {
            Screen s = Screen.getScreensForRectangle(owner.getX(), owner.getY(), owner.getWidth(), owner.getHeight())
                    .stream().findFirst().orElse(Screen.getPrimary());
            vb = s.getVisualBounds();
        }
        double maxSurfaceW = Math.min(560.0, vb.getWidth() - 48);
        double maxSurfaceH = Math.min(680.0, vb.getHeight() - 48);

        pane.setMinWidth(360.0);
        pane.setPrefWidth(maxSurfaceW);
        pane.setMaxWidth(maxSurfaceW);
        pane.setMaxHeight(maxSurfaceH);

        // Ensure transparent scene fill for true outer rounded corners
        pane.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.setFill(Color.TRANSPARENT);
            }
        });
        if (pane.getScene() != null) {
            pane.getScene().setFill(Color.TRANSPARENT);
        }

        // Apply button styles and clamp window position when shown
        dialog.showingProperty().addListener((obs, wasShowing, isNowShowing) -> {
            if (isNowShowing) {
                Platform.runLater(() -> {
                    applyButtonStyles(pane);
                    Window w = pane.getScene() != null ? pane.getScene().getWindow() : null;
                    if (w != null) {
                        Rectangle2D screenVb = Screen.getPrimary().getVisualBounds();
                        if (owner != null && owner.getScene() != null) {
                            Screen s = Screen.getScreensForRectangle(owner.getX(), owner.getY(), owner.getWidth(), owner.getHeight())
                                    .stream().findFirst().orElse(Screen.getPrimary());
                            screenVb = s.getVisualBounds();
                        }
                        if (w.getX() < screenVb.getMinX() || w.getX() + w.getWidth() > screenVb.getMaxX()
                                || w.getY() < screenVb.getMinY() || w.getY() + w.getHeight() > screenVb.getMaxY()) {
                            double newX = Math.max(screenVb.getMinX() + 16, Math.min(w.getX(), screenVb.getMaxX() - w.getWidth() - 16));
                            double newY = Math.max(screenVb.getMinY() + 16, Math.min(w.getY(), screenVb.getMaxY() - w.getHeight() - 16));
                            w.setX(newX);
                            w.setY(newY);
                        }
                    }
                });
            }
        });
    }

    /**
     * Applies pill button classes to DialogPane buttons.
     */
    public static void applyButtonStyles(DialogPane pane) {
        if (pane == null) return;
        for (ButtonType bt : pane.getButtonTypes()) {
            Node btnNode = pane.lookupButton(bt);
            if (btnNode instanceof Button btn) {
                ButtonBar.setButtonUniformSize(btn, false);
                btn.setMinHeight(38);
                btn.setPrefHeight(38);
                if (bt.getButtonData() == ButtonBar.ButtonData.OK_DONE) {
                    if (btn.getStyleClass().contains("dialog-btn-danger")) {
                        btn.setDefaultButton(false);
                        btn.setMinWidth(88);
                    } else {
                        if (!btn.getStyleClass().contains("dialog-btn-primary")) {
                            btn.getStyleClass().add("dialog-btn-primary");
                        }
                        btn.setMinWidth(110);
                    }
                } else if (bt.getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE) {
                    if (!btn.getStyleClass().contains("dialog-btn-secondary")) {
                        btn.getStyleClass().add("dialog-btn-secondary");
                    }
                    btn.setMinWidth(88);
                }
            }
        }
    }

    /**
     * Creates an alert with Soft Profile styling, clear typography, and a Vietnamese 'Đóng' button.
     */
    public static Alert createAlert(Alert.AlertType type, String title, String header, String content, Window owner) {
        Alert alert = new Alert(type);
        alert.setTitle(title != null ? title : "Thông báo");

        ButtonType btnClose = new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(btnClose);

        Node headerNode = createDialogHeader(title, header, type, alert::close);
        alert.getDialogPane().setHeader(headerNode);

        Label lblContent = new Label(content != null ? content : "");
        lblContent.getStyleClass().add("dialog-message-label");
        lblContent.setWrapText(true);
        lblContent.setMinWidth(0);
        lblContent.setMaxWidth(Double.MAX_VALUE);
        lblContent.setPadding(new Insets(4, 4, 16, 4));

        ScrollPane scroll = new ScrollPane(lblContent);
        scroll.getStyleClass().add("dialog-content-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setMaxHeight(320);

        VBox contentBox = new VBox(scroll);
        contentBox.getStyleClass().add("dialog-content-body");
        contentBox.setMinWidth(0);
        contentBox.setMaxWidth(Double.MAX_VALUE);
        contentBox.setPadding(new Insets(8, 0, 8, 0));

        alert.getDialogPane().setContent(contentBox);
        styleDialog(alert, owner);

        return alert;
    }

    /**
     * Creates a confirmation dialog with Soft Profile styling, entity title/header, consequence text,
     * and pill buttons. If isDestructive is true, the confirm button has danger accent and is not default.
     */
    public static Alert createConfirmation(String title, String header, String content, String confirmLabel,
                                           boolean isDestructive, Window owner) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle(title != null ? title : "Xác nhận");

        ButtonType btnConfirm = new ButtonType(confirmLabel != null ? confirmLabel : "Xác nhận", ButtonBar.ButtonData.OK_DONE);
        ButtonType btnCancel = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
        confirm.getButtonTypes().setAll(btnConfirm, btnCancel);

        Node headerNode = createDialogHeader(title, header, isDestructive ? Alert.AlertType.WARNING : Alert.AlertType.CONFIRMATION, confirm::close);
        confirm.getDialogPane().setHeader(headerNode);

        Label lblContent = new Label(content != null ? content : "");
        lblContent.getStyleClass().add("dialog-message-label");
        lblContent.setWrapText(true);
        lblContent.setMinWidth(0);
        lblContent.setMaxWidth(Double.MAX_VALUE);
        lblContent.setPadding(new Insets(4, 4, 16, 4));

        ScrollPane scroll = new ScrollPane(lblContent);
        scroll.getStyleClass().add("dialog-content-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setMaxHeight(300);

        VBox contentBox = new VBox(scroll);
        contentBox.getStyleClass().add("dialog-content-body");
        contentBox.setMinWidth(0);
        contentBox.setMaxWidth(Double.MAX_VALUE);
        contentBox.setPadding(new Insets(8, 0, 8, 0));

        confirm.getDialogPane().setContent(contentBox);
        styleDialog(confirm, owner);

        if (isDestructive) {
            confirm.setOnShown(e -> {
                Node confirmBtn = confirm.getDialogPane().lookupButton(btnConfirm);
                if (confirmBtn instanceof Button btn) {
                    btn.setDefaultButton(false);
                    btn.getStyleClass().remove("dialog-btn-primary");
                    if (!btn.getStyleClass().contains("dialog-btn-danger")) {
                        btn.getStyleClass().add("dialog-btn-danger");
                    }
                }
            });
            confirm.showingProperty().addListener((obs, wasShowing, isNowShowing) -> {
                if (isNowShowing) {
                    Node confirmBtn = confirm.getDialogPane().lookupButton(btnConfirm);
                    if (confirmBtn instanceof Button btn) {
                        btn.setDefaultButton(false);
                        btn.getStyleClass().remove("dialog-btn-primary");
                        if (!btn.getStyleClass().contains("dialog-btn-danger")) {
                            btn.getStyleClass().add("dialog-btn-danger");
                        }
                    }
                }
            });
        }

        return confirm;
    }

    /**
     * Creates a standard dialog header with optional icon/subtitle and a close ('X') button.
     * Restricts window dragging solely to the non-interactive title area.
     */
    public static Node createDialogHeader(String title, String subtitle, Object iconTypeOrName, Runnable onClose) {
        HBox header = new HBox();
        header.getStyleClass().add("dialog-header-box");
        header.setAlignment(Pos.CENTER_LEFT);
        header.setSpacing(12);
        header.setMinWidth(0);
        header.setMaxWidth(Double.MAX_VALUE);

        header.setMinHeight(Region.USE_PREF_SIZE);

        // Icon Box
        StackPane iconBox = new StackPane();
        iconBox.getStyleClass().add("dialog-icon-container");

        String iconName = "info";
        String iconClass = "icon-info";
        if (iconTypeOrName instanceof Alert.AlertType at) {
            switch (at) {
                case ERROR -> {
                    iconName = "alert-circle";
                    iconClass = "icon-danger";
                    iconBox.getStyleClass().add("icon-danger");
                }
                case WARNING -> {
                    iconName = "alert-triangle";
                    iconClass = "icon-warning";
                    iconBox.getStyleClass().add("icon-warning");
                }
                case CONFIRMATION -> {
                    iconName = "help-circle";
                    iconClass = "icon-info";
                    iconBox.getStyleClass().add("icon-info");
                }
                default -> {
                    iconName = "info";
                    iconClass = "icon-info";
                    iconBox.getStyleClass().add("icon-info");
                }
            }
        } else if (iconTypeOrName instanceof String s && !s.isBlank()) {
            iconName = s;
            iconClass = "icon";
        }
        if (iconTypeOrName != null) {
            iconBox.getChildren().add(IconHelper.createIcon(iconName, 18, iconClass));
            header.getChildren().add(iconBox);
        }

        // Title and description
        VBox titleBox = new VBox();
        titleBox.setSpacing(2);
        titleBox.setMinWidth(0);
        titleBox.setMaxWidth(Double.MAX_VALUE);
        titleBox.setMinHeight(Region.USE_PREF_SIZE);
        HBox.setHgrow(titleBox, Priority.ALWAYS);

        Label lblTitle = new Label(title != null ? title : "");
        lblTitle.getStyleClass().add("dialog-header-title");
        lblTitle.setWrapText(true);
        lblTitle.setMinWidth(0);
        lblTitle.setMaxWidth(Double.MAX_VALUE);
        lblTitle.setMinHeight(Region.USE_PREF_SIZE);
        titleBox.getChildren().add(lblTitle);

        if (subtitle != null && !subtitle.isBlank()) {
            Label lblDesc = new Label(subtitle);
            lblDesc.getStyleClass().add("dialog-header-desc");
            lblDesc.setWrapText(true);
            lblDesc.setMinWidth(0);
            lblDesc.setMaxWidth(Double.MAX_VALUE);
            lblDesc.setMinHeight(Region.USE_PREF_SIZE);
            titleBox.getChildren().add(lblDesc);
        }

        // Close 'X' button
        Button btnClose = new Button();
        btnClose.getStyleClass().add("dialog-close-btn");
        btnClose.setGraphic(IconHelper.createIcon("x", 14, "icon"));
        btnClose.setTooltip(new Tooltip("Đóng (Escape)"));
        btnClose.setAccessibleText("Đóng hộp thoại");
        if (onClose != null) {
            btnClose.setOnAction(e -> onClose.run());
        }

        header.getChildren().addAll(titleBox, btnClose);

        // Enable dragging the window ONLY from the non-interactive header title area
        final double[] dragDelta = new double[2];
        titleBox.setOnMousePressed(mouseEvent -> {
            Window w = titleBox.getScene() != null ? titleBox.getScene().getWindow() : null;
            if (w != null) {
                dragDelta[0] = w.getX() - mouseEvent.getScreenX();
                dragDelta[1] = w.getY() - mouseEvent.getScreenY();
            }
        });
        titleBox.setOnMouseDragged(mouseEvent -> {
            Window w = titleBox.getScene() != null ? titleBox.getScene().getWindow() : null;
            if (w != null) {
                w.setX(mouseEvent.getScreenX() + dragDelta[0]);
                w.setY(mouseEvent.getScreenY() + dragDelta[1]);
            }
        });

        return header;
    }
}
