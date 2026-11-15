package com.algorithmstudio.util;

import com.algorithmstudio.model.User;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Popup;
import javafx.stage.Screen;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;

/**
 * Account Menu floating card popup (matching design contract "ảnh 4").
 * - 20px rounded floating card with subtle border and dropshadow
 * - Header with circular avatar, display name, and activity subtitle
 * - Keyboard navigation (Arrows, Tab, Enter, Space, Escape)
 * - Auto-hide on click outside and focus restoration to trigger node
 *   without stealing focus from item callbacks / next forms
 * - Screen visual bounds clamping with intelligent flipping and long name wrapping
 * - Lifecycle cleanup and theme unregistration
 */
public class AccountMenuPopup {

    private final Popup popup;
    private final VBox rootCard;
    private final ImageView backdrop = new ImageView();
    private final StackPane glassLayer = new StackPane(backdrop);
    private final javafx.scene.Parent popupRoot;
    private final List<Button> actionButtons = new ArrayList<>();
    private Node anchorNode;
    private boolean itemActionTriggered = false;

    public AccountMenuPopup() {
        this.popup = new Popup();
        this.popup.setAutoHide(true);
        this.popup.setHideOnEscape(true);

        this.rootCard = new VBox();
        this.rootCard.getStyleClass().add("account-menu-card");
        backdrop.getStyleClass().add("account-menu-backdrop");
        backdrop.setEffect(new GaussianBlur(18));
        backdrop.fitWidthProperty().bind(glassLayer.widthProperty().add(36));
        backdrop.fitHeightProperty().bind(glassLayer.heightProperty().add(36));
        glassLayer.setManaged(false);
        glassLayer.setMouseTransparent(true);
        Rectangle glassClip = new Rectangle();
        glassClip.widthProperty().bind(glassLayer.widthProperty());
        glassClip.heightProperty().bind(glassLayer.heightProperty());
        glassClip.setArcWidth(40);
        glassClip.setArcHeight(40);
        glassLayer.setClip(glassClip);
        this.popup.getContent().add(new StackPane(glassLayer, rootCard));
        // Button skins may calculate icon CSS before the card's own CSS pass.
        // Theme the Popup Scene root so lookups are already available above them.
        this.popupRoot = this.popup.getScene().getRoot();
        this.popupRoot.getStyleClass().add("account-menu-popup-root");
        ThemeManager.registerSurface(this.popupRoot);
        this.popupRoot.getStyleClass().addListener((javafx.collections.ListChangeListener<String>) change -> {
            if (popup.isShowing()) Platform.runLater(() -> {
                if (popup.isShowing()) updateBackdrop();
            });
        });

        // Escape key handling and focus restoration
        this.rootCard.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                hide();
                event.consume();
            } else if (event.getCode() == KeyCode.DOWN) {
                focusNext(1);
                event.consume();
            } else if (event.getCode() == KeyCode.UP) {
                focusNext(-1);
                event.consume();
            }
        });

        this.popup.setOnHidden(event -> {
            backdrop.setImage(null);
            // Restore focus to anchor ONLY if the popup was dismissed by Escape or clicking outside
            // (i.e., not when an item action was selected, which might have opened a dialog or navigated)
            if (!itemActionTriggered && anchorNode != null) {
                anchorNode.requestFocus();
            }
            itemActionTriggered = false;
        });
    }

    public boolean isShowing() {
        return popup.isShowing();
    }

    public void hide() {
        if (popup.isShowing()) {
            popup.hide();
        }
    }

    public void dispose() {
        hide();
        ThemeManager.unregisterSurface(this.popupRoot);
    }

    public void show(Node trigger, boolean isCollapsedSidebar,
                     Runnable onAccountManage,
                     Runnable onDatasets,
                     Runnable onUpdateProfile,
                     Runnable onLogout,
                     Runnable onLogin,
                     Runnable onRegister) {
        if (trigger == null || trigger.getScene() == null || trigger.getScene().getWindow() == null) {
            return;
        }

        this.anchorNode = trigger;
        this.rootCard.getChildren().clear();
        this.actionButtons.clear();
        this.itemActionTriggered = false;

        boolean loggedIn = AppState.getInstance().isLoggedIn();
        User currentUser = AppState.getInstance().getCurrentUser();

        // 1. Header (Avatar + Name + Subtitle)
        HBox header = new HBox();
        header.getStyleClass().add("account-menu-header");
        header.setMinWidth(0);

        StackPane avatarPane = new StackPane();
        avatarPane.getStyleClass().add("account-menu-avatar");
        String initials = currentUser != null ? currentUser.getInitials() : "?";
        Label avatarText = new Label(initials);
        avatarText.getStyleClass().add("account-menu-avatar-text");
        avatarPane.getChildren().add(avatarText);

        VBox infoBox = new VBox();
        infoBox.getStyleClass().add("account-menu-info");
        infoBox.setMinWidth(0);
        infoBox.setMaxWidth(200);
        HBox.setHgrow(infoBox, Priority.ALWAYS);

        String displayName = currentUser != null && currentUser.getFullName() != null && !currentUser.getFullName().isBlank()
                ? currentUser.getFullName()
                : (currentUser != null ? currentUser.getUsername() : "Chưa đăng nhập");
        Label nameLabel = new Label(displayName);
        nameLabel.getStyleClass().add("account-menu-name");
        nameLabel.setWrapText(true);
        nameLabel.setMinWidth(0);
        nameLabel.setMaxWidth(200);

        String subtitleText = loggedIn ? "Đang hoạt động" : "Tài khoản khách";
        Label subtitleLabel = new Label(subtitleText);
        subtitleLabel.getStyleClass().add("account-menu-subtitle");
        subtitleLabel.setMinWidth(0);
        subtitleLabel.setMaxWidth(200);

        infoBox.getChildren().addAll(nameLabel, subtitleLabel);
        header.getChildren().addAll(avatarPane, infoBox);
        rootCard.getChildren().add(header);

        // 2. Separator
        Region sep1 = new Region();
        sep1.getStyleClass().add("account-menu-separator");
        rootCard.getChildren().add(sep1);

        // 3. Menu Actions
        VBox itemsBox = new VBox();
        itemsBox.getStyleClass().add("account-menu-items");

        // Common items
        itemsBox.getChildren().add(createItem("Quản lý tài khoản", "user-round", false, onAccountManage));
        itemsBox.getChildren().add(createItem("Bộ dữ liệu của tôi", "database", false, onDatasets));

        if (loggedIn) {
            itemsBox.getChildren().add(createItem("Cập nhật thông tin", "settings-2", false, onUpdateProfile));

            Region sep2 = new Region();
            sep2.getStyleClass().add("account-menu-separator");
            itemsBox.getChildren().add(sep2);

            itemsBox.getChildren().add(createItem("Đăng xuất", "log-out", true, onLogout));
        } else {
            Region sep2 = new Region();
            sep2.getStyleClass().add("account-menu-separator");
            itemsBox.getChildren().add(sep2);

            itemsBox.getChildren().add(createItem("Đăng nhập", "log-in", false, onLogin));
            itemsBox.getChildren().add(createItem("Đăng ký", "user-plus", false, onRegister));
        }

        rootCard.getChildren().add(itemsBox);

        Bounds triggerBounds = trigger.localToScreen(trigger.getBoundsInLocal());
        if (triggerBounds == null) return;
        Window window = trigger.getScene().getWindow();
        // A hidden Popup Scene has not completed its CSS lifecycle. Attach/show
        // first, then measure and reposition synchronously before the next pulse.
        popup.show(window, triggerBounds.getMinX(), triggerBounds.getMinY());

        // Measure layout & bounds
        // Process ancestors first; applying CSS only to the card can resolve icon
        // strokes before the Popup root's looked-up colors have been calculated.
        popupRoot.applyCss();
        rootCard.layout();

        double menuWidth = rootCard.prefWidth(-1);
        if (menuWidth <= 0) menuWidth = 260;
        double menuHeight = rootCard.prefHeight(menuWidth);
        if (menuHeight <= 0) menuHeight = 220;

        double targetX;
        double targetY;

        if (isCollapsedSidebar) {
            // Position to the right of collapsed trigger
            targetX = triggerBounds.getMaxX() + 8;
            targetY = triggerBounds.getMaxY() - menuHeight;
        } else {
            // Position directly above expanded trigger
            targetX = triggerBounds.getMinX();
            targetY = triggerBounds.getMinY() - menuHeight - 8;
        }

        // Clamp to screen visual bounds
        Screen screen = Screen.getScreensForRectangle(triggerBounds.getMinX(), triggerBounds.getMinY(),
                triggerBounds.getWidth(), triggerBounds.getHeight()).stream()
                .findFirst().orElse(Screen.getPrimary());
        Rectangle2D visualBounds = screen.getVisualBounds();

        // 1. Flip vertically if overflowing top
        if (targetY < visualBounds.getMinY() + 8) {
            targetY = triggerBounds.getMaxY() + 8;
        }

        // 2. Clamp final actual popup bounds
        if (targetY + menuHeight > visualBounds.getMaxY() - 8) {
            targetY = visualBounds.getMaxY() - menuHeight - 8;
        }
        if (targetY < visualBounds.getMinY() + 8) {
            targetY = visualBounds.getMinY() + 8;
        }
        if (targetX + menuWidth > visualBounds.getMaxX() - 8) {
            targetX = visualBounds.getMaxX() - menuWidth - 8;
        }
        if (targetX < visualBounds.getMinX() + 8) {
            targetX = visualBounds.getMinX() + 8;
        }

        popup.setX(targetX);
        popup.setY(targetY);
        updateBackdrop();

        // Focus first action item
        Platform.runLater(() -> {
            if (popup.isShowing() && !actionButtons.isEmpty()) {
                actionButtons.get(0).requestFocus();
            }
        });
    }

    private void updateBackdrop() {
        if (anchorNode == null || anchorNode.getScene() == null) return;
        popupRoot.applyCss();
        popupRoot.layout();
        javafx.scene.Parent ownerRoot = anchorNode.getScene().getRoot();
        Point2D origin = rootCard.localToScreen(0, 0);
        if (origin == null) return;
        Point2D local = ownerRoot.screenToLocal(origin);
        if (local == null) return;
        glassLayer.resizeRelocate(rootCard.getLayoutX(), rootCard.getLayoutY(), rootCard.getWidth(), rootCard.getHeight());
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setViewport(new Rectangle2D(local.getX() - 18, local.getY() - 18,
                rootCard.getWidth() + 36, rootCard.getHeight() + 36));
        // Blur a padded owner snapshot beneath the tint, keeping menu text and icons sharp.
        backdrop.setImage(ownerRoot.snapshot(parameters, null));
    }

    private Button createItem(String text, String iconName, boolean isDanger, Runnable action) {
        Button btn = new Button(text);
        btn.getStyleClass().add(isDanger ? "account-menu-item-danger" : "account-menu-item");
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setAlignment(Pos.CENTER_LEFT);
        btn.setGraphic(IconHelper.createIcon(iconName, 15, isDanger ? "icon-danger" : "icon"));

        btn.setOnAction(e -> {
            itemActionTriggered = true;
            hide();
            if (action != null) {
                action.run();
            }
        });

        actionButtons.add(btn);
        return btn;
    }

    private void focusNext(int delta) {
        if (actionButtons.isEmpty()) return;
        int currentIdx = -1;
        for (int i = 0; i < actionButtons.size(); i++) {
            if (actionButtons.get(i).isFocused()) {
                currentIdx = i;
                break;
            }
        }
        int nextIdx = (currentIdx + delta + actionButtons.size()) % actionButtons.size();
        actionButtons.get(nextIdx).requestFocus();
    }
}
