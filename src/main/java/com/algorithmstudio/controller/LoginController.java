package com.algorithmstudio.controller;

import com.algorithmstudio.App;
import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.ResourceBundle;

public class LoginController implements Initializable {

    @FXML private StackPane brandMark;
    @FXML private StackPane iconModalHead;

    @FXML private Button tabLogin;
    @FXML private Button tabRegister;

    @FXML private VBox panelLogin;
    @FXML private VBox panelRegister;

    // Login form
    @FXML private TextField loginUsername;
    @FXML private PasswordField loginPassword;
    @FXML private Button btnSubmitLogin;
    @FXML private Label msgLogin;
    @FXML private HBox noteLogin;

    // Register form
    @FXML private TextField regUsername;
    @FXML private PasswordField regPassword;
    @FXML private TextField regFullName;
    @FXML private ComboBox<String> regGender;
    @FXML private DatePicker regDob;
    @FXML private Button btnSubmitRegister;
    @FXML private Label msgRegister;
    @FXML private HBox noteRegister;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        if (brandMark != null && brandMark.getChildren().isEmpty()) {
            brandMark.getChildren().add(IconHelper.createIcon("waypoints", 20, "icon-white"));
        }
        if (iconModalHead != null && iconModalHead.getChildren().isEmpty()) {
            iconModalHead.getChildren().add(IconHelper.createIcon("shield-check", 18, "icon-info"));
        }

        if (noteLogin != null && noteLogin.getChildren().size() <= 1) {
            noteLogin.getChildren().add(0, IconHelper.createIcon("info", 14, "icon-info"));
        }
        if (noteRegister != null && noteRegister.getChildren().size() <= 1) {
            noteRegister.getChildren().add(0, IconHelper.createIcon("mail-check", 14, "icon-success"));
        }

        btnSubmitLogin.setGraphic(IconHelper.createIcon("log-in", 14, "icon-white"));
        btnSubmitRegister.setGraphic(IconHelper.createIcon("user-plus", 14, "icon-white"));

        regGender.getItems().addAll("Chưa cập nhật", "Nam", "Nữ", "Khác");
        regGender.setValue("Chưa cập nhật");

        tabLogin.setOnAction(e -> setTab("login"));
        tabRegister.setOnAction(e -> setTab("register"));

        btnSubmitLogin.setOnAction(e -> handleLogin());
        btnSubmitRegister.setOnAction(e -> handleRegister());

        // Keyboard shortcuts: Press Enter to submit or move to next field
        loginUsername.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                loginPassword.requestFocus();
            }
        });
        loginPassword.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                handleLogin();
            }
        });

        regUsername.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                regPassword.requestFocus();
            }
        });
        regPassword.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                regFullName.requestFocus();
            }
        });
        regFullName.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                handleRegister();
            }
        });

        // Pre-fill demo account for quick testing
        loginUsername.setText("demo");
        loginPassword.setText("demo123");
    }

    public void setTab(String tab) {
        boolean isLogin = "login".equalsIgnoreCase(tab);
        tabLogin.getStyleClass().removeAll("auth-segment-btn-active", "btn-primary");
        tabRegister.getStyleClass().removeAll("auth-segment-btn-active", "btn-primary");

        if (isLogin) {
            tabLogin.getStyleClass().add("auth-segment-btn-active");
            if (loginUsername != null) loginUsername.requestFocus();
        } else {
            tabRegister.getStyleClass().add("auth-segment-btn-active");
            if (regUsername != null) regUsername.requestFocus();
        }

        panelLogin.setVisible(isLogin);
        panelLogin.setManaged(isLogin);

        panelRegister.setVisible(!isLogin);
        panelRegister.setManaged(!isLogin);

        clearMessages();
    }

    private void handleLogin() {
        String u = loginUsername.getText().trim();
        String p = loginPassword.getText();

        if (u.isBlank() || p.isBlank()) {
            setMessage(msgLogin, "Vui lòng nhập đầy đủ username và password.", true);
            return;
        }

        User user = AppState.getInstance().findUser(u);
        if (user == null || !p.equals(user.getPassword())) {
            setMessage(msgLogin, "Username hoặc password không đúng.", true);
            return;
        }

        AppState.getInstance().setCurrentUser(user);
        setMessage(msgLogin, "Đăng nhập thành công!", false);

        // Transition from separate Login Screen into the Main Application
        App.showMainView();
    }

    private void handleRegister() {
        String u = regUsername.getText().trim();
        String p = regPassword.getText();
        String name = regFullName.getText().trim();
        String gender = regGender.getValue();
        String dob = regDob.getValue() != null ? regDob.getValue().toString() : "";

        if (u.isBlank() || p.isBlank() || name.isBlank()) {
            setMessage(msgRegister, "Username, password và họ tên là bắt buộc.", true);
            return;
        }

        if (AppState.getInstance().findUser(u) != null) {
            setMessage(msgRegister, "Username đã tồn tại. Hãy chọn username khác.", true);
            return;
        }

        User newUser = new User(u, p, name, gender, dob);
        AppState.getInstance().addUser(newUser);

        loginUsername.setText(u);
        loginPassword.setText(p);

        setTab("login");
        setMessage(msgLogin, "Đăng ký thành công! Hãy nhấn Đăng nhập để vào hệ thống.", false);
    }

    private void clearMessages() {
        if (msgLogin != null) {
            msgLogin.setText("");
            msgLogin.getStyleClass().removeAll("auth-error-msg", "auth-success-msg");
        }
        if (msgRegister != null) {
            msgRegister.setText("");
            msgRegister.getStyleClass().removeAll("auth-error-msg", "auth-success-msg");
        }
    }

    private void setMessage(Label label, String msg, boolean isError) {
        if (label == null) return;
        label.setText(msg);
        label.getStyleClass().removeAll("auth-error-msg", "auth-success-msg");
        label.getStyleClass().add(isError ? "auth-error-msg" : "auth-success-msg");
        label.setStyle(""); // remove any legacy inline styles
    }
}
