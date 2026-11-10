package com.algorithmstudio.util;

import com.algorithmstudio.App;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Shared Trial Lock Helper (TRIAL-05).
 * Enforces visual lock state on restricted controls, wraps controls in keyboard & mouse
 * accessible wrappers, and manages exactly one modal prompt dialog:
 * "Đăng nhập để sử dụng tính năng này" with options "Hủy" and "Đăng nhập".
 */
public final class TrialLockHelper {

    private static final AtomicBoolean dialogShowing = new AtomicBoolean(false);
    private static Alert activeDialog = null;

    private TrialLockHelper() {}

    public static boolean isDialogShowing() {
        return dialogShowing.get();
    }

    /**
     * Closes any active prompt dialog (for cleanup/tests).
     */
    public static void closeActiveDialog() {
        if (activeDialog != null) {
            try {
                activeDialog.close();
            } catch (Throwable ignored) {
            }
            activeDialog = null;
        }
        dialogShowing.set(false);
    }

    /**
     * Opens the Trial restriction prompt dialog if not already open.
     */
    public static void showTrialLoginPrompt() {
        showTrialLoginPrompt(null);
    }

    public static void showTrialRestrictionDialog() {
        showTrialLoginPrompt(null);
    }

    public static void showTrialRestrictionDialog(Window owner) {
        showTrialLoginPrompt(owner);
    }

    public static void showTrialLoginPrompt(Window owner) {
        if (!AppState.getInstance().isTrial()) {
            return;
        }

        if (!dialogShowing.compareAndSet(false, true)) {
            // A dialog is already active; do not open a duplicate
            if (activeDialog != null && activeDialog.isShowing()) {
                activeDialog.getDialogPane().requestFocus();
            }
            return;
        }

        try {
            Alert alert = new Alert(Alert.AlertType.NONE);
            activeDialog = alert;
            alert.setTitle("Thông báo");

            ButtonType btnLogin = new ButtonType("Đăng nhập", ButtonBar.ButtonData.OK_DONE);
            ButtonType btnCancel = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
            alert.getButtonTypes().setAll(btnCancel, btnLogin);

            Node headerNode = DialogHelper.createDialogHeader(
                    "Đăng nhập để sử dụng tính năng này",
                    null,
                    "lock",
                    alert::close
            );
            alert.getDialogPane().setHeader(headerNode);

            // Style with Soft Profile contract
            DialogHelper.styleDialog(alert, owner != null ? owner : ThemeManager.getCurrentWindow());

            alert.showingProperty().addListener((obs, oldVal, isNowShowing) -> {
                if (!isNowShowing) {
                    dialogShowing.set(false);
                    activeDialog = null;
                }
            });

            Optional<ButtonType> result = alert.showAndWait();
            if (result.isPresent() && result.get() == btnLogin) {
                // Exit Trial and return to login screen
                App.exitTrialToLogin();
            }
        } finally {
            dialogShowing.set(false);
            activeDialog = null;
        }
    }

    /**
     * Creates a new StackPane wrapper enclosing the button, configured for Trial locking.
     */
    public static StackPane createLockWrapper(ButtonBase button) {
        StackPane wrapper = new StackPane(button);
        wrapper.getStyleClass().add("trial-lock-wrapper");
        setupLockWrapper(wrapper, button);
        return wrapper;
    }

    /**
     * Configures a wrapper StackPane and its enclosed button for Trial lock behavior.
     */
    public static void setupLockWrapper(StackPane wrapper, ButtonBase innerButton) {
        if (wrapper == null || innerButton == null) return;

        if (!wrapper.getStyleClass().contains("trial-lock-wrapper")) {
            wrapper.getStyleClass().add("trial-lock-wrapper");
        }

        // Mouse click on wrapper triggers prompt if in Trial mode
        wrapper.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (AppState.getInstance().isTrial()) {
                event.consume();
                Window owner = wrapper.getScene() != null ? wrapper.getScene().getWindow() : null;
                showTrialLoginPrompt(owner);
            }
        });

        // Keyboard press (ENTER or SPACE) on wrapper triggers prompt if in Trial mode
        wrapper.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (AppState.getInstance().isTrial()) {
                if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                    event.consume();
                    Window owner = wrapper.getScene() != null ? wrapper.getScene().getWindow() : null;
                    showTrialLoginPrompt(owner);
                }
            }
        });

        syncLockState(wrapper, innerButton);
    }

    /**
     * Synchronizes the disabled state of the inner button and focusTraversable state of wrapper.
     */
    public static void syncLockState(StackPane wrapper, ButtonBase innerButton) {
        if (innerButton == null) return;
        boolean isTrial = AppState.getInstance().isTrial();
        if (isTrial) {
            innerButton.setDisable(true);
            if (wrapper != null) {
                wrapper.setFocusTraversable(true);
                wrapper.setAccessibleText("Chức năng bị khóa: Đăng nhập để sử dụng tính năng này");
            }
        } else {
            if (wrapper != null) {
                wrapper.setFocusTraversable(false);
            }
        }
    }
}
