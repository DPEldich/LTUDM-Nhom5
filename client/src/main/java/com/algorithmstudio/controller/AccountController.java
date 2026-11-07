package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.HPos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.ResourceBundle;

public class AccountController implements Initializable {

    // Header & State Badge
    @FXML private HBox badgeAccountState;
    @FXML private Label lblAccountBadge;

    // Profile Identity
    @FXML private GridPane accountIdentity;
    @FXML private HBox identityActionsBox;
    @FXML private Label accountLargeAvatar;
    @FXML private Label accountDisplayName;
    @FXML private Label accountDisplayHandle;
    @FXML private Button btnChangePassword;
    @FXML private Button btnEditProfile;

    // Profile Details
    @FXML private Label accountUsernameValue;
    @FXML private Label accountFullNameValue;
    @FXML private Label accountGenderValue;
    @FXML private Label accountDobValue;

    // Session & Security
    @FXML private Label accountSessionType;
    @FXML private Label accountSessionState;
    @FXML private Button btnLogout;
    @FXML private Button btnLinkEmail;

    // Responsive Containers
    @FXML private VBox accountWorkspace;
    @FXML private VBox accountContainer;
    @FXML private HBox accountColumns;
    @FXML private VBox profileColumn;
    @FXML private VBox securityColumn;

    // Callout / Note
    @FXML private HBox accountNoteBox;

    private MainController mainController;

    public void setMainController(MainController mainController) {
        this.mainController = mainController;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // 1. Setup Icons for active controls
        if (badgeAccountState != null && badgeAccountState.getChildren().size() <= 1) {
            badgeAccountState.getChildren().add(0, IconHelper.createIcon("check-circle-2", 12, "icon-success"));
        }

        if (btnChangePassword != null) {
            btnChangePassword.setGraphic(IconHelper.createIcon("key", 14, "icon-mint"));
            btnChangePassword.setOnAction(e -> {
                if (mainController != null) {
                    mainController.openPasswordModal(btnChangePassword);
                }
            });
        }

        if (btnEditProfile != null) {
            btnEditProfile.setGraphic(IconHelper.createIcon("pencil", 14, "icon-mint"));
            btnEditProfile.setText("");
            btnEditProfile.setOnAction(e -> {
                if (mainController != null) {
                    mainController.openUpdateModal();
                }
            });
        }

        if (btnLinkEmail != null) {
            btnLinkEmail.setOnAction(event -> {
                if (mainController != null) mainController.openEmailLinkModal(btnLinkEmail);
            });
        }

        if (btnLogout != null) {
            btnLogout.setGraphic(IconHelper.createIcon("log-out", 14, "icon-white"));
            btnLogout.setOnAction(e -> {
                com.algorithmstudio.App.logout();
            });
        }

        if (accountNoteBox != null && accountNoteBox.getChildren().size() <= 1) {
            accountNoteBox.getChildren().add(0, IconHelper.createIcon("info", 16, "icon-info"));
        }

        // 2. Setup responsive composition (2-column on desktop >= 920px, stacked on < 920px)
        if (accountContainer != null) {
            accountContainer.widthProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal != null) {
                    updateResponsiveComposition(newVal.doubleValue());
                }
            });
        }

        if (accountIdentity != null) {
            accountIdentity.widthProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal != null) {
                    updateIdentityLayout(newVal.doubleValue());
                }
            });
        }

        // 3. Sync with AppState active user
        AppState.getInstance().addUserListener(this::syncUserData);
        syncUserData(AppState.getInstance().getCurrentUser());
    }

    public void updateIdentityLayout(double width) {
        if (accountIdentity == null || identityActionsBox == null) return;
        if (width < 540.0) {
            GridPane.setRowIndex(identityActionsBox, 1);
            GridPane.setColumnIndex(identityActionsBox, 0);
            GridPane.setColumnSpan(identityActionsBox, 3);
            GridPane.setHalignment(identityActionsBox, HPos.RIGHT);
        } else {
            GridPane.setRowIndex(identityActionsBox, 0);
            GridPane.setColumnIndex(identityActionsBox, 2);
            GridPane.setColumnSpan(identityActionsBox, 1);
            GridPane.setHalignment(identityActionsBox, HPos.RIGHT);
        }
    }

    private void updateResponsiveComposition(double width) {
        if (accountContainer == null || accountColumns == null || profileColumn == null || securityColumn == null) return;
        if (width >= 920) {
            // 2-column composition
            if (!accountColumns.getChildren().contains(profileColumn)) {
                accountColumns.getChildren().setAll(profileColumn, securityColumn);
            }
            if (!accountContainer.getChildren().contains(accountColumns)) {
                accountContainer.getChildren().remove(profileColumn);
                accountContainer.getChildren().remove(securityColumn);
                accountContainer.getChildren().add(accountColumns);
            }
            HBox.setHgrow(profileColumn, javafx.scene.layout.Priority.ALWAYS);
            profileColumn.setMaxWidth(Double.MAX_VALUE);
            securityColumn.setPrefWidth(460);
            securityColumn.setMinWidth(400);
            securityColumn.setMaxWidth(480);
        } else {
            // Stacked vertically on compact
            if (accountContainer.getChildren().contains(accountColumns)) {
                accountContainer.getChildren().remove(accountColumns);
                accountContainer.getChildren().addAll(profileColumn, securityColumn);
            }
            profileColumn.setMaxWidth(Double.MAX_VALUE);
            securityColumn.setPrefWidth(Double.MAX_VALUE);
            securityColumn.setMinWidth(0);
            securityColumn.setMaxWidth(Double.MAX_VALUE);
        }
    }

    public void syncUserData(User user) {
        if (user != null) {
            if (lblAccountBadge != null) lblAccountBadge.setText("Đang hoạt động");
            if (badgeAccountState != null) {
                badgeAccountState.getStyleClass().removeAll("warning", "danger", "neutral");
                if (!badgeAccountState.getStyleClass().contains("success")) {
                    badgeAccountState.getStyleClass().add("success");
                }
            }

            if (accountLargeAvatar != null) accountLargeAvatar.setText(user.getInitials());
            if (accountDisplayName != null) {
                String name = user.getFullName() != null && !user.getFullName().isBlank() ? user.getFullName() : user.getUsername();
                accountDisplayName.setText(name);
            }
            if (accountDisplayHandle != null) accountDisplayHandle.setText("@" + user.getUsername());

            if (accountUsernameValue != null) accountUsernameValue.setText(user.getUsername());
            if (accountFullNameValue != null) {
                accountFullNameValue.setText(user.getFullName() != null && !user.getFullName().isBlank() ? user.getFullName() : "Chưa cập nhật");
            }
            if (accountGenderValue != null) {
                accountGenderValue.setText(user.getGender() != null && !user.getGender().isBlank() ? user.getGender() : "Chưa cập nhật");
            }
            if (accountDobValue != null) {
                accountDobValue.setText(user.getFormattedDob() != null && !user.getFormattedDob().isBlank() ? user.getFormattedDob() : "Chưa cập nhật");
            }

            if (accountSessionType != null) accountSessionType.setText("Kết nối TCP mã hóa (RSA-3072 + AES-GCM)");
            if (accountSessionState != null) {
                var coord = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance();
                accountSessionState.setText(coord.isAuthenticated() ? "Đã xác thực máy chủ" : "Chưa xác thực");
            }
        } else {
            if (lblAccountBadge != null) lblAccountBadge.setText("Khách (Guest)");
            if (badgeAccountState != null) {
                badgeAccountState.getStyleClass().removeAll("success", "danger");
                if (!badgeAccountState.getStyleClass().contains("neutral")) {
                    badgeAccountState.getStyleClass().add("neutral");
                }
            }

            if (accountLargeAvatar != null) accountLargeAvatar.setText("?");
            if (accountDisplayName != null) accountDisplayName.setText("Chưa đăng nhập");
            if (accountDisplayHandle != null) accountDisplayHandle.setText("@guest");

            if (accountUsernameValue != null) accountUsernameValue.setText("Chưa đăng nhập");
            if (accountFullNameValue != null) accountFullNameValue.setText("Chưa cập nhật");
            if (accountGenderValue != null) accountGenderValue.setText("Chưa cập nhật");
            if (accountDobValue != null) accountDobValue.setText("Chưa cập nhật");

            if (accountSessionType != null) accountSessionType.setText("Không có phiên");
            if (accountSessionState != null) accountSessionState.setText("Chưa xác thực");
        }

        boolean isAuthUser = user != null && !AppState.getInstance().isTrial();
        if (btnLinkEmail != null) btnLinkEmail.setDisable(!isAuthUser);
        if (btnChangePassword != null) {
            btnChangePassword.setDisable(!isAuthUser);
        }
        if (btnEditProfile != null) {
            btnEditProfile.setDisable(!isAuthUser);
        }
    }

    public Button getBtnChangePassword() {
        return btnChangePassword;
    }

    public Button getBtnEditProfile() {
        return btnEditProfile;
    }

    public GridPane getAccountIdentity() {
        return accountIdentity;
    }

    public HBox getIdentityActionsBox() {
        return identityActionsBox;
    }
}
