package com.algorithmstudio.controller;

import com.algorithmstudio.App;
import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.service.remote.ClientErrorMapper;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.scene.Scene;
import javafx.scene.Node;
import javafx.util.Duration;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.ResourceBundle;

public class LoginController implements Initializable {

    @FXML private StackPane brandMark;
    @FXML private HBox authShell;
    @FXML private VBox authStory;
    @FXML private StackPane formViewport;
    private Timeline formTransition;
    private Timeline entranceTransition;
    private Scene observedScene;
    private final ChangeListener<Number> widthListener = (obs, before, after) -> updateResponsiveLayout();
    private final java.util.concurrent.atomic.AtomicLong loginAttemptCounter = new java.util.concurrent.atomic.AtomicLong(0);
    private volatile boolean disposed = false;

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

        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(formViewport.widthProperty());
        clip.heightProperty().bind(formViewport.heightProperty());
        formViewport.setClip(clip);
        authShell.sceneProperty().addListener((obs, before, after) -> {
            if (observedScene != null) observedScene.widthProperty().removeListener(widthListener);
            observedScene = after;
            stopTransitions();
            if (after != null) {
                after.widthProperty().addListener(widthListener);
                updateResponsiveLayout();
                after.windowProperty().addListener((wObs, wBefore, wAfter) -> {
                    if (wAfter == null) {
                        dispose();
                    }
                });
                Platform.runLater(() -> {
                    if (authShell.getScene() != after) return;
                    authShell.setTranslateY(18);
                    authShell.setOpacity(0);
                    entranceTransition = new Timeline(new KeyFrame(Duration.millis(360),
                            new KeyValue(authShell.translateYProperty(), 0, Interpolator.EASE_OUT),
                            new KeyValue(authShell.opacityProperty(), 1, Interpolator.EASE_OUT)));
                    entranceTransition.play();
                });
            } else {
                dispose();
            }
        });
    }

    private void updateResponsiveLayout() {
        boolean wide = observedScene != null && observedScene.getWidth() >= 860;
        authStory.setVisible(wide);
        authStory.setManaged(wide);
        authShell.setMaxWidth(wide ? 900 : 480);
    }

    private void stopTransitions() {
        if (formTransition != null) formTransition.stop();
        if (entranceTransition != null) entranceTransition.stop();
        authShell.setTranslateY(0);
        authShell.setOpacity(1);
        for (Node panel : new Node[]{panelLogin, panelRegister}) {
            panel.setTranslateX(0);
            panel.setOpacity(1);
        }
    }

    public void dispose() {
        disposed = true;
        loginAttemptCounter.incrementAndGet();
        stopTransitions();
        if (observedScene != null) observedScene.widthProperty().removeListener(widthListener);
        observedScene = null;
    }

    public void setTab(String tab) {
        boolean isLogin = "login".equalsIgnoreCase(tab);
        boolean changed = panelLogin.isVisible() != isLogin;
        if (formTransition != null) formTransition.stop();
        for (Node panel : new Node[]{panelLogin, panelRegister}) {
            panel.setTranslateX(0);
            panel.setOpacity(1);
        }
        tabLogin.getStyleClass().removeAll("auth-segment-btn-active", "btn-primary");
        tabRegister.getStyleClass().removeAll("auth-segment-btn-active", "btn-primary");

        if (isLogin) {
            tabLogin.getStyleClass().add("auth-segment-btn-active");
        } else {
            tabRegister.getStyleClass().add("auth-segment-btn-active");
        }

        panelLogin.setVisible(isLogin);
        panelLogin.setManaged(isLogin);

        panelRegister.setVisible(!isLogin);
        panelRegister.setManaged(!isLogin);

        clearMessages();
        Node incoming = isLogin ? panelLogin : panelRegister;
        Runnable focus = () -> { if (isLogin) loginUsername.requestFocus(); else regUsername.requestFocus(); };
        if (changed && incoming.getScene() != null) {
            incoming.setTranslateX(isLogin ? -28 : 28);
            incoming.setOpacity(0);
            formTransition = new Timeline(new KeyFrame(Duration.millis(240),
                    new KeyValue(incoming.translateXProperty(), 0, Interpolator.EASE_OUT),
                    new KeyValue(incoming.opacityProperty(), 1, Interpolator.EASE_OUT)));
            formTransition.setOnFinished(e -> focus.run());
            formTransition.play();
        } else focus.run();
    }

    private static Runnable onWorkspaceEnterAction = App::enterWorkspace;

    public static void setOnWorkspaceEnterActionForTesting(Runnable r) {
        onWorkspaceEnterAction = r != null ? r : App::enterWorkspace;
    }

    public boolean isDisposed() {
        return disposed;
    }

    public void triggerLoginForTesting(String username, String password) {
        loginUsername.setText(username);
        loginPassword.setText(password);
        handleLogin();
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
                    onWorkspaceEnterAction.run();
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
                            setTab("login");
                            loginUsername.setText(u);
                            loginPassword.requestFocus();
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
}
