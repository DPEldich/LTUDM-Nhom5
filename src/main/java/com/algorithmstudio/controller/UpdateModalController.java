package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;

import java.net.URL;
import java.time.LocalDate;
import java.util.ResourceBundle;

public class UpdateModalController implements Initializable {

    @FXML private StackPane iconModalHead;
    @FXML private Button btnCloseModal;

    @FXML private TextField txtUsername;
    @FXML private PasswordField txtPassword;
    @FXML private TextField txtFullName;
    @FXML private ComboBox<String> cmbGender;
    @FXML private DatePicker dpDob;

    @FXML private Button btnReset;
    @FXML private Button btnSave;
    @FXML private Label msgStatus;

    private Runnable onCloseCallback;

    public void setOnCloseCallback(Runnable callback) {
        this.onCloseCallback = callback;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        iconModalHead.getChildren().add(IconHelper.createIcon("pencil", 18, "icon-accent"));
        btnCloseModal.setGraphic(IconHelper.createIcon("x", 16, "icon"));

        btnReset.setGraphic(IconHelper.createIcon("rotate-ccw", 14, "icon"));
        btnSave.setGraphic(IconHelper.createIcon("save", 14, "icon-white"));

        cmbGender.getItems().addAll("Chưa cập nhật", "Nam", "Nữ", "Khác");

        btnCloseModal.setOnAction(e -> close());
        btnReset.setOnAction(e -> loadCurrentUser());
        btnSave.setOnAction(e -> handleSave());
    }

    public void loadCurrentUser() {
        msgStatus.setText("");
        User user = AppState.getInstance().getCurrentUser();
        if (user != null) {
            txtUsername.setText(user.getUsername());
            txtPassword.setText("");
            txtFullName.setText(user.getFullName() != null ? user.getFullName() : "");
            cmbGender.setValue(user.getGender() != null && !user.getGender().isBlank() ? user.getGender() : "Chưa cập nhật");
            try {
                if (user.getDob() != null && !user.getDob().isBlank()) {
                    dpDob.setValue(LocalDate.parse(user.getDob()));
                } else {
                    dpDob.setValue(null);
                }
            } catch (Exception e) {
                dpDob.setValue(null);
            }
        }
    }

    private void handleSave() {
        User current = AppState.getInstance().getCurrentUser();
        if (current == null) {
            msgStatus.setText("Chưa đăng nhập.");
            msgStatus.setStyle("-fx-text-fill: -fx-color-danger;");
            return;
        }

        String u = txtUsername.getText().trim();
        String p = txtPassword.getText();
        String name = txtFullName.getText().trim();
        String gender = cmbGender.getValue();
        String dob = dpDob.getValue() != null ? dpDob.getValue().toString() : "";

        if (u.isBlank() || name.isBlank()) {
            msgStatus.setText("Username và họ tên là bắt buộc.");
            msgStatus.setStyle("-fx-text-fill: -fx-color-danger;");
            return;
        }

        // Check duplicate if username changed
        if (!u.equalsIgnoreCase(current.getUsername()) && AppState.getInstance().findUser(u) != null) {
            msgStatus.setText("Username đã tồn tại. Hãy chọn username khác.");
            msgStatus.setStyle("-fx-text-fill: -fx-color-danger;");
            return;
        }

        current.setUsername(u);
        if (!p.isBlank()) {
            current.setPassword(p);
        }
        current.setFullName(name);
        current.setGender(gender);
        current.setDob(dob);

        AppState.getInstance().notifyUserListeners();

        msgStatus.setText("Thông tin tài khoản đã được cập nhật.");
        msgStatus.setStyle("-fx-text-fill: -fx-color-success-ink;");
    }

    public void close() {
        msgStatus.setText("");
        if (onCloseCallback != null) {
            onCloseCallback.run();
        }
    }
}
