package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.ResourceBundle;

public class AccountController implements Initializable {

    // Header & State Badge
    @FXML private HBox badgeAccountState;
    @FXML private Label lblAccountBadge;

    // Profile Identity
    @FXML private Label accountLargeAvatar;
    @FXML private Label accountDisplayName;
    @FXML private Label accountDisplayHandle;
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

    // Responsive Containers
    @FXML private VBox accountWorkspace;
    @FXML private VBox accountContainer;
    @FXML private HBox accountColumns;
    @FXML private VBox profileColumn;
    @FXML private VBox securityColumn;

    // Callout / Note
    @FXML private HBox accountNoteBox;

    // Legacy / Compatibility bindings (nullable for backward safety)
    @FXML private HBox metricTop1;
    @FXML private HBox metricTop2;
    @FXML private HBox metricTop3;
    @FXML private Label accountStatusMetric;
    @FXML private Label accountUsernameMetric;
    @FXML private StackPane iconProfileCard;
    @FXML private StackPane detailIconUser;
    @FXML private StackPane detailIconId;
    @FXML private StackPane detailIconGender;
    @FXML private StackPane detailIconDob;
    @FXML private StackPane iconManagerCard;
    @FXML private VBox actionCardUpdate;
    @FXML private VBox actionCardLogin;
    @FXML private VBox actionCardRegister;
    @FXML private StackPane actionIconUpdate;
    @FXML private StackPane actionIconLogin;
    @FXML private StackPane actionIconRegister;
    @FXML private StackPane arrowUpdate;
    @FXML private StackPane arrowLogin;
    @FXML private StackPane arrowRegister;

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

        if (btnEditProfile != null) {
            btnEditProfile.setGraphic(IconHelper.createIcon("pencil", 14, "icon"));
            btnEditProfile.setOnAction(e -> {
                if (mainController != null) {
                    mainController.openUpdateModal();
                }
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

        // 2. Legacy icons (if legacy FXML nodes are present)
        if (metricTop1 != null) metricTop1.getChildren().add(0, IconHelper.createIcon("shield-check", 14, "icon-accent"));
        if (metricTop2 != null) metricTop2.getChildren().add(0, IconHelper.createIcon("user-round", 14, "icon-info"));
        if (metricTop3 != null) metricTop3.getChildren().add(0, IconHelper.createIcon("check-circle-2", 14, "icon-success"));
        if (iconProfileCard != null) iconProfileCard.getChildren().add(IconHelper.createIcon("user-round", 18, "icon-info"));
        if (detailIconUser != null) detailIconUser.getChildren().add(IconHelper.createIcon("user", 16, "icon-accent"));
        if (detailIconId != null) detailIconId.getChildren().add(IconHelper.createIcon("id-card", 16, "icon-accent"));
        if (detailIconGender != null) detailIconGender.getChildren().add(IconHelper.createIcon("venus-and-mars", 16, "icon-accent"));
        if (detailIconDob != null) detailIconDob.getChildren().add(IconHelper.createIcon("calendar-days", 16, "icon-accent"));
        if (iconManagerCard != null) iconManagerCard.getChildren().add(IconHelper.createIcon("settings-2", 18, "icon"));
        if (actionIconUpdate != null) actionIconUpdate.getChildren().add(IconHelper.createIcon("pencil", 18, "icon-accent"));
        if (actionIconLogin != null) actionIconLogin.getChildren().add(IconHelper.createIcon("log-in", 18, "icon-info"));
        if (actionIconRegister != null) actionIconRegister.getChildren().add(IconHelper.createIcon("user-plus", 18, "icon-success"));
        if (arrowUpdate != null) arrowUpdate.getChildren().add(IconHelper.createIcon("arrow-right", 14, "icon-accent"));
        if (arrowLogin != null) arrowLogin.getChildren().add(IconHelper.createIcon("arrow-right", 14, "icon-muted"));
        if (arrowRegister != null) arrowRegister.getChildren().add(IconHelper.createIcon("arrow-right", 14, "icon-muted"));

        if (actionCardUpdate != null) {
            actionCardUpdate.setOnMouseClicked(e -> {
                if (mainController != null) mainController.openUpdateModal();
            });
        }
        if (actionCardLogin != null) {
            actionCardLogin.setOnMouseClicked(e -> com.algorithmstudio.App.logout());
        }
        if (actionCardRegister != null) {
            actionCardRegister.setOnMouseClicked(e -> com.algorithmstudio.App.logout());
        }

        // 3. Setup responsive composition (2-column on desktop >= 1180px, stacked on < 1180px)
        if (accountContainer != null) {
            accountContainer.widthProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal != null) {
                    updateResponsiveComposition(newVal.doubleValue());
                }
            });
        }

        // 4. Sync with AppState active user
        AppState.getInstance().addUserListener(this::syncUserData);
        syncUserData(AppState.getInstance().getCurrentUser());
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

            if (accountSessionType != null) accountSessionType.setText("Phiên cục bộ trên thiết bị này");
            if (accountSessionState != null) accountSessionState.setText("Đang hoạt động");

            // Legacy sync
            if (accountStatusMetric != null) accountStatusMetric.setText("Đang dùng");
            if (accountUsernameMetric != null) accountUsernameMetric.setText(user.getUsername());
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

            // Legacy sync
            if (accountStatusMetric != null) accountStatusMetric.setText("Chưa đăng nhập");
            if (accountUsernameMetric != null) accountUsernameMetric.setText("guest");
        }
    }
}
