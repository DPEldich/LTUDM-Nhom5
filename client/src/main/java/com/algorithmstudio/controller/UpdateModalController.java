package com.algorithmstudio.controller;

import com.algorithmstudio.component.FloatingLabelHelper;
import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.auth.ProfileUpdateRequestDto;
import com.algorithmstudio.service.remote.ClientErrorMapper;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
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

    @FXML private Button btnCancel;
    @FXML private Button btnSave;
    @FXML private Label msgStatus;

    private Runnable onCloseCallback;

    public void setOnCloseCallback(Runnable callback) {
        this.onCloseCallback = callback;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        if (iconModalHead != null) {
            iconModalHead.getChildren().add(IconHelper.createIcon("pencil", 18, "icon-accent"));
        }
        if (btnCloseModal != null) {
            btnCloseModal.setGraphic(IconHelper.createIcon("x", 14, "icon"));
            btnCloseModal.setOnAction(e -> close());
        }

        if (btnCancel != null) {
            btnCancel.setOnAction(e -> close());
        }
        if (btnSave != null) {
            btnSave.setGraphic(IconHelper.createIcon("check", 14, "icon-white"));
            btnSave.setOnAction(e -> handleSave());
        }

        if (cmbGender != null) {
            cmbGender.getItems().addAll("Chưa cập nhật", "Nam", "Nữ", "Khác");
        }

        // Install outlined floating labels (Requirement A)
        if (txtUsername != null) FloatingLabelHelper.wrap(txtUsername, "Username *");
        if (txtFullName != null) FloatingLabelHelper.wrap(txtFullName, "Họ và tên *");
        if (cmbGender != null) FloatingLabelHelper.wrap(cmbGender, "Giới tính");
        if (dpDob != null) FloatingLabelHelper.wrap(dpDob, "Ngày sinh");

        // Live reset validation errors on typing
        if (txtUsername != null) {
            txtUsername.textProperty().addListener((obs, oldVal, newVal) -> {
                txtUsername.getStyleClass().remove("field-error");
                if (msgStatus != null && msgStatus.getStyleClass().contains("field-helper-error")) {
                    msgStatus.setText("");
                    msgStatus.getStyleClass().clear();
                }
            });
        }
        if (txtFullName != null) {
            txtFullName.textProperty().addListener((obs, oldVal, newVal) -> {
                txtFullName.getStyleClass().remove("field-error");
                if (msgStatus != null && msgStatus.getStyleClass().contains("field-helper-error")) {
                    msgStatus.setText("");
                    msgStatus.getStyleClass().clear();
                }
            });
        }

        // Accessible Keyboard: Enter key submits the form
        if (txtUsername != null) {
            txtUsername.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) handleSave();
            });
        }
        if (txtPassword != null) {
            txtPassword.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) handleSave();
            });
        }
        if (txtFullName != null) {
            txtFullName.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) handleSave();
            });
        }
    }

    public void loadCurrentUser() {
        clearFeedback();
        User user = AppState.getInstance().getCurrentUser();
        if (user != null) {
            if (txtUsername != null) {
                txtUsername.setText(user.getUsername());
                txtUsername.setDisable(true);
                txtUsername.setEditable(false);
            }
            if (txtPassword != null) {
                txtPassword.setText("");
                txtPassword.setDisable(true);
                txtPassword.setVisible(false);
                txtPassword.setManaged(false);
            }
            if (txtFullName != null) txtFullName.setText(user.getFullName() != null ? user.getFullName() : "");
            if (cmbGender != null) {
                cmbGender.setValue(user.getGender() != null && !user.getGender().isBlank() ? user.getGender() : "Chưa cập nhật");
            }
            if (dpDob != null) {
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
    }

    private void handleSave() {
        clearFeedback();
        User current = AppState.getInstance().getCurrentUser();
        if (current == null) {
            showError("Chưa đăng nhập.");
            return;
        }

        String name = txtFullName != null ? txtFullName.getText().trim() : "";
        String gender = cmbGender != null ? cmbGender.getValue() : "Chưa cập nhật";
        String dob = (dpDob != null && dpDob.getValue() != null) ? dpDob.getValue().toString() : "";

        if (name.isBlank()) {
            if (txtFullName != null) {
                txtFullName.getStyleClass().add("field-error");
            }
            showError("Họ tên là bắt buộc.");
            return;
        }

        btnSave.setDisable(true);
        btnSave.setText("Đang lưu…");
        btnSave.setGraphic(null);

        final long sessionEpoch = ClientSessionCoordinator.getInstance().getGeneration();
        ProfileUpdateRequestDto req = new ProfileUpdateRequestDto(name, gender, dob);
        ClientSessionCoordinator.getInstance().updateProfile(req)
                .whenComplete((profile, ex) -> {
                    Platform.runLater(() -> {
                        if (sessionEpoch != ClientSessionCoordinator.getInstance().getGeneration()) return;
                        btnSave.setDisable(false);
                        btnSave.setText("Lưu thay đổi");
                        btnSave.setGraphic(IconHelper.createIcon("check", 14, "icon-white"));

                        if (ex != null) {
                            showError(ClientErrorMapper.toUserFriendlyMessage(ex));
                        } else {
                            showSuccess("Thông tin tài khoản đã được cập nhật thành công.");
                        }
                    });
                });
    }

    private void showError(String message) {
        if (msgStatus != null) {
            msgStatus.setText(message);
            msgStatus.getStyleClass().setAll("field-helper-error");
        }
    }

    private void showSuccess(String message) {
        if (msgStatus != null) {
            msgStatus.setText(message);
            msgStatus.getStyleClass().setAll("field-helper-success");
        }
    }

    private void clearFeedback() {
        if (msgStatus != null) {
            msgStatus.setText("");
            msgStatus.getStyleClass().clear();
        }
        if (txtUsername != null) txtUsername.getStyleClass().remove("field-error");
        if (txtFullName != null) txtFullName.getStyleClass().remove("field-error");
    }

    public void close() {
        clearFeedback();
        if (onCloseCallback != null) {
            onCloseCallback.run();
        }
    }
}
