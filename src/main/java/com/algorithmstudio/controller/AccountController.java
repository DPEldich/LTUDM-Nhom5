package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.ResourceBundle;

public class AccountController implements Initializable {

    @FXML private HBox metricTop1;
    @FXML private HBox metricTop2;
    @FXML private HBox metricTop3;

    @FXML private Label accountStatusMetric;
    @FXML private Label accountUsernameMetric;

    @FXML private StackPane iconProfileCard;
    @FXML private HBox badgeAccountState;
    @FXML private Label lblAccountBadge;

    @FXML private Label accountLargeAvatar;
    @FXML private Label accountDisplayName;
    @FXML private Label accountDisplayHandle;

    @FXML private StackPane detailIconUser;
    @FXML private StackPane detailIconId;
    @FXML private StackPane detailIconGender;
    @FXML private StackPane detailIconDob;

    @FXML private Label accountUsernameValue;
    @FXML private Label accountFullNameValue;
    @FXML private Label accountGenderValue;
    @FXML private Label accountDobValue;

    @FXML private HBox accountNoteBox;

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
        // Icons
        metricTop1.getChildren().add(0, IconHelper.createIcon("shield-check", 14, "icon-accent"));
        metricTop2.getChildren().add(0, IconHelper.createIcon("user-round", 14, "icon-info"));
        metricTop3.getChildren().add(0, IconHelper.createIcon("check-circle-2", 14, "icon-success"));

        iconProfileCard.getChildren().add(IconHelper.createIcon("user-round", 18, "icon-info"));
        badgeAccountState.getChildren().add(0, IconHelper.createIcon("check-circle-2", 12, "icon-success"));

        detailIconUser.getChildren().add(IconHelper.createIcon("user", 16, "icon-accent"));
        detailIconId.getChildren().add(IconHelper.createIcon("id-card", 16, "icon-accent"));
        detailIconGender.getChildren().add(IconHelper.createIcon("venus-and-mars", 16, "icon-accent"));
        detailIconDob.getChildren().add(IconHelper.createIcon("calendar-days", 16, "icon-accent"));

        accountNoteBox.getChildren().add(0, IconHelper.createIcon("info", 16, "icon-info"));
        iconManagerCard.getChildren().add(IconHelper.createIcon("settings-2", 18, "icon"));

        actionIconUpdate.getChildren().add(IconHelper.createIcon("pencil", 18, "icon-accent"));
        actionIconLogin.getChildren().add(IconHelper.createIcon("log-in", 18, "icon-info"));
        actionIconRegister.getChildren().add(IconHelper.createIcon("user-plus", 18, "icon-success"));

        arrowUpdate.getChildren().add(IconHelper.createIcon("arrow-right", 14, "icon-accent"));
        arrowLogin.getChildren().add(IconHelper.createIcon("arrow-right", 14, "icon-muted"));
        arrowRegister.getChildren().add(IconHelper.createIcon("arrow-right", 14, "icon-muted"));

        // Actions
        actionCardUpdate.setOnMouseClicked(e -> {
            if (mainController != null) {
                mainController.openUpdateModal();
            }
        });
        actionCardLogin.setOnMouseClicked(e -> {
            com.algorithmstudio.App.logout();
        });
        actionCardRegister.setOnMouseClicked(e -> {
            com.algorithmstudio.App.logout();
        });

        // Sync with app state
        AppState.getInstance().addUserListener(u -> syncUserData(u));
        syncUserData(AppState.getInstance().getCurrentUser());
    }

    public void syncUserData(User user) {
        if (user != null) {
            accountStatusMetric.setText("Đang dùng");
            accountUsernameMetric.setText(user.getUsername());
            lblAccountBadge.setText("Đang hoạt động");

            accountLargeAvatar.setText(user.getInitials());
            accountDisplayName.setText(user.getFullName() != null && !user.getFullName().isBlank() ? user.getFullName() : user.getUsername());
            accountDisplayHandle.setText("@" + user.getUsername());

            accountUsernameValue.setText(user.getUsername());
            accountFullNameValue.setText(user.getFullName() != null ? user.getFullName() : "Chưa cập nhật");
            accountGenderValue.setText(user.getGender() != null && !user.getGender().isBlank() ? user.getGender() : "Chưa cập nhật");
            accountDobValue.setText(user.getFormattedDob());
        } else {
            accountStatusMetric.setText("Chưa đăng nhập");
            accountUsernameMetric.setText("guest");
            lblAccountBadge.setText("Guest");

            accountLargeAvatar.setText("?");
            accountDisplayName.setText("Chưa đăng nhập");
            accountDisplayHandle.setText("@guest");

            accountUsernameValue.setText("Chưa đăng nhập");
            accountFullNameValue.setText("Chưa cập nhật");
            accountGenderValue.setText("Chưa cập nhật");
            accountDobValue.setText("Chưa cập nhật");
        }
    }
}
