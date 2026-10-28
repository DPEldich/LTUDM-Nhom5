package com.algorithmstudio.controller;

import com.algorithmstudio.component.FloatingLabelHelper;

import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.service.remote.ClientErrorMapper;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.ResourceBundle;

public class AuthModalController implements Initializable {

    @FXML private StackPane iconModalHead;
    @FXML private Button btnCloseModal;

    @FXML private Button tabLogin;
    @FXML private Button tabRegister;

    @FXML private VBox panelLogin;
    @FXML private VBox panelRegister;

    // Login form fields
    @FXML private TextField loginUsername;
    @FXML private PasswordField loginPassword;
    @FXML private Button btnSubmitLogin;
    @FXML private Label msgLogin;
    @FXML private HBox noteLogin;

    // Register form fields
    @FXML private TextField regUsername;
    @FXML private PasswordField regPassword;
    @FXML private TextField regFullName;
    @FXML private ComboBox<String> regGender;
    @FXML private DatePicker regDob;
    @FXML private Button btnSubmitRegister;
    @FXML private Label msgRegister;
    @FXML private HBox noteRegister;

    private Runnable onCloseCallback;
    private final java.util.concurrent.atomic.AtomicLong loginAttemptCounter = new java.util.concurrent.atomic.AtomicLong(0);
    private volatile boolean disposed = false;

    public void setOnCloseCallback(Runnable callback) {
        this.onCloseCallback = callback;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        if (iconModalHead != null && iconModalHead.getChildren().isEmpty()) {
            iconModalHead.getChildren().add(IconHelper.createIcon("shield-check", 18, "icon-info"));
        }
        if (btnCloseModal != null) {
            btnCloseModal.setGraphic(IconHelper.createIcon("x", 16, "icon"));
            btnCloseModal.setTooltip(new Tooltip("Đóng cửa sổ"));
            btnCloseModal.setAccessibleText("Đóng cửa sổ");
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

        // Install outlined floating labels (Requirement A)
        if (loginUsername != null) FloatingLabelHelper.wrap(loginUsername, "Tên đăng nhập");
        if (loginPassword != null) FloatingLabelHelper.wrap(loginPassword, "Mật khẩu");
        if (regUsername != null) FloatingLabelHelper.wrap(regUsername, "Tên đăng nhập");
        if (regPassword != null) FloatingLabelHelper.wrap(regPassword, "Mật khẩu");
        if (regFullName != null) FloatingLabelHelper.wrap(regFullName, "Họ và tên");
        if (regGender != null) FloatingLabelHelper.wrap(regGender, "Giới tính");
        if (regDob != null) FloatingLabelHelper.wrap(regDob, "Ngày sinh");

        tabLogin.setOnAction(e -> setTab("login"));
        tabRegister.setOnAction(e -> setTab("register"));

        if (btnCloseModal != null) {
            btnCloseModal.setOnAction(e -> close());
        }

        btnSubmitLogin.setOnAction(e -> handleLogin());
        btnSubmitRegister.setOnAction(e -> handleRegister());

        // Press Enter to submit
        loginPassword.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                handleLogin();
            }
        });
        loginUsername.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                loginPassword.requestFocus();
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

        updateCloseButtonVisibility();
    }

    public void updateCloseButtonVisibility() {
        boolean loggedIn = AppState.getInstance().isLoggedIn();
        if (btnCloseModal != null) {
            btnCloseModal.setVisible(loggedIn);
            btnCloseModal.setManaged(loggedIn);
        }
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

        updateCloseButtonVisibility();
        clearMessages();
    }

    private void handleLogin() {
        String u = loginUsername.getText().trim();
        String p = loginPassword.getText();

        if (u.isBlank() || p.isBlank()) {
            setMessage(msgLogin, "Vui lòng nhập đầy đủ username và password.", true);
            return;
        }

        final long attempt = loginAttemptCounter.incrementAndGet();

        btnSubmitLogin.setDisable(true);
        btnSubmitLogin.setText("Đang đăng nhập…");
        btnSubmitLogin.setGraphic(null);
        clearMessages();

        ClientSessionCoordinator.LoginTicket ticket = ClientSessionCoordinator.getInstance().loginWithTicket(u, p);
        final long expectedGen = ticket.generation();

        ticket.future().whenComplete((profile, ex) -> {
            Platform.runLater(() -> {
                if (disposed || attempt != loginAttemptCounter.get()) {
                    return;
                }

                loginPassword.clear();
                btnSubmitLogin.setDisable(false);
                btnSubmitLogin.setText("Đăng nhập");
                btnSubmitLogin.setGraphic(IconHelper.createIcon("log-in", 14, "icon-white"));

                if (ex != null) {
                    String msg = ClientErrorMapper.toUserFriendlyMessage(ex);
                    setMessage(msgLogin, msg, true);
                } else {
                    if (!ClientSessionCoordinator.getInstance().isAuthenticated()
                            || ClientSessionCoordinator.getInstance().getGeneration() != expectedGen) {
                        setMessage(msgLogin, "Phiên đăng nhập đã bị hủy.", true);
                        return;
                    }
                    clearMessages();
                    if (onCloseCallback != null) {
                        onCloseCallback.run();
                    }
                    AppState.getInstance().navigateTo("overview");
                }
            });
        });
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

        btnSubmitRegister.setDisable(true);
        btnSubmitRegister.setText("Đang tạo tài khoản…");
        btnSubmitRegister.setGraphic(null);
        clearMessages();

        RegisterRequestDto req = new RegisterRequestDto(u, p, name, gender, dob);
        ClientSessionCoordinator.getInstance().register(req)
                .whenComplete((profile, ex) -> {
                    Platform.runLater(() -> {
                        regPassword.clear();
                        loginPassword.clear();
                        btnSubmitRegister.setDisable(false);
                        btnSubmitRegister.setText("Tạo tài khoản");
                        btnSubmitRegister.setGraphic(IconHelper.createIcon("user-plus", 14, "icon-white"));

                        if (ex != null) {
                            String msg = ClientErrorMapper.toUserFriendlyMessage(ex);
                            setMessage(msgRegister, msg, true);
                        } else {
                            loginUsername.setText(u);
                            setTab("login");
                            setMessage(msgLogin, "Đăng ký thành công! Vui lòng nhập mật khẩu để đăng nhập.", false);
                        }
                    });
                });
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

    public void close() {
        disposed = true;
        loginAttemptCounter.incrementAndGet();
        if (!AppState.getInstance().isLoggedIn()) {
            // Cannot dismiss auth modal if not logged in!
            return;
        }
        clearMessages();
        if (onCloseCallback != null) {
            onCloseCallback.run();
        }
    }
}
