package com.algorithmstudio.controller;

import com.algorithmstudio.util.AppSceneTransition;

import com.algorithmstudio.App;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.service.remote.ClientErrorMapper;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.binding.Bindings;
import javafx.scene.AccessibleAttribute;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import javafx.util.StringConverter;

import java.net.URL;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Controller for the minimal Lavender Login / Register screen (LAVENDER-01).
 * Features full-window lavender background, a glass surface around a centered 380-400px form,
 * native 32px triangle logo, placeholder fields, password visibility toggle,
 * animated toast feedback, sane date parsing, and keyboard accessibility.
 */
public class LoginController implements Initializable {

    @FXML private ScrollPane authScrollPane;
    @FXML private StackPane authRoot;
    @FXML private Label authToast;
    private Timeline toastTransition;
    private final DoubleProperty toastTravel = new SimpleDoubleProperty(-1);
    @FXML private StackPane authBackgroundPane;
    @FXML private HBox brandHeader;
    @FXML private ImageView logoView;
    @FXML private Label lblBrandTitle;
    @FXML private Node authShell;
    @FXML private Region authGlassCard;
    @FXML private GridPane tabSwitcher;
    @FXML private Region authTabIndicator;
    private final DoubleProperty tabSelection = new SimpleDoubleProperty(0);
    private Timeline tabTransition;
    @FXML private StackPane formViewport;

    @FXML private Button tabLogin;
    @FXML private Button tabRegister;

    @FXML private VBox panelLogin;
    @FXML private VBox panelRegister;

    // Login Form Elements
    @FXML private TextField loginUsername;

    @FXML private PasswordField loginPassword;
    @FXML private TextField loginPasswordVisible;
    @FXML private Button btnEyeLogin;

    @FXML private Button btnSubmitLogin;
    @FXML private Button btnUseTrial;

    // Register Form Elements
    @FXML private TextField regUsername;

    @FXML private PasswordField regPassword;
    @FXML private TextField regPasswordVisible;
    @FXML private Button btnEyeRegister;

    @FXML private TextField regFullName;

    @FXML private HBox regGenderDobBox;
    @FXML private ComboBox<String> regGender;

    @FXML private DatePicker regDob;

    @FXML private Button btnSubmitRegister;

    // Legacy / backward-compatibility fields (null-safe)
    @FXML private StackPane brandMark;
    @FXML private VBox authStory;
    @FXML private HBox noteLogin;
    @FXML private HBox noteRegister;

    private Timeline formTransition;
    private Timeline entranceTransition;
    private final java.util.List<Timeline> submitColorTransitions = new java.util.ArrayList<>();
    private final Rectangle formClip = new Rectangle();
    private Scene observedScene;
    private final ChangeListener<Number> widthListener = (obs, before, after) -> updateResponsiveLayout();
    private final AtomicLong loginAttemptCounter = new AtomicLong(0);
    private final AtomicLong registerAttemptCounter = new AtomicLong(0);
    private volatile boolean disposed = false;
    private volatile boolean submitting = false;

    private boolean loginPasswordRevealed = false;
    private boolean regPasswordRevealed = false;
    private boolean syncingLoginPassword = false;
    private boolean syncingRegPassword = false;

    private static Runnable onWorkspaceEnterAction = App::enterWorkspace;

    public Label getAuthToast() { return authToast; }

    public HBox getBrandHeader() { return brandHeader; }
    public ImageView getLogoView() { return logoView; }
    public Label getLblBrandTitle() { return lblBrandTitle; }
    public Button getTabLogin() { return tabLogin; }
    public Button getTabRegister() { return tabRegister; }
    public VBox getPanelLogin() { return panelLogin; }
    public VBox getPanelRegister() { return panelRegister; }
    public TextField getLoginUsername() { return loginUsername; }
    public PasswordField getLoginPassword() { return loginPassword; }
    public TextField getLoginPasswordVisible() { return loginPasswordVisible; }
    public Button getBtnEyeLogin() { return btnEyeLogin; }
    public Button getBtnSubmitLogin() { return btnSubmitLogin; }
    public Button getBtnUseTrial() { return btnUseTrial; }
    public TextField getRegUsername() { return regUsername; }
    public PasswordField getRegPassword() { return regPassword; }
    public TextField getRegPasswordVisible() { return regPasswordVisible; }
    public Button getBtnEyeRegister() { return btnEyeRegister; }
    public TextField getRegFullName() { return regFullName; }
    public ComboBox<String> getRegGender() { return regGender; }
    public DatePicker getRegDob() { return regDob; }
    public HBox getRegGenderDobBox() { return regGenderDobBox; }
    public Button getBtnSubmitRegister() { return btnSubmitRegister; }

    public static void setOnWorkspaceEnterActionForTesting(Runnable r) {
        onWorkspaceEnterAction = r != null ? r : App::enterWorkspace;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        if (authShell instanceof Region r) {
            r.setMaxHeight(Region.USE_PREF_SIZE);
            r.setMinHeight(Region.USE_PREF_SIZE);
            r.setMinWidth(340.0);
            r.setPrefWidth(380.0);
            r.setMaxWidth(400.0);
            if (authGlassCard != null) {
                authGlassCard.prefWidthProperty().bind(r.widthProperty().add(72).multiply(1.10));
                authGlassCard.prefHeightProperty().bind(r.heightProperty().add(64));
                authGlassCard.opacityProperty().bind(r.opacityProperty());
            }
        }
        if (formViewport != null) {
            formViewport.setMinWidth(340.0);
            formViewport.setPrefWidth(380.0);
            formViewport.setMaxWidth(400.0);
            formClip.setX(-12);
            formClip.setY(-12);
            formClip.widthProperty().bind(formViewport.widthProperty().add(24));
            formClip.heightProperty().bind(formViewport.heightProperty().add(12));
        }
        if (panelLogin != null) {
            panelLogin.setMinWidth(340.0);
            panelLogin.setPrefWidth(380.0);
            panelLogin.setMaxWidth(400.0);
        }
        if (panelRegister != null) {
            panelRegister.setMinWidth(340.0);
            panelRegister.setPrefWidth(380.0);
            panelRegister.setMaxWidth(400.0);
        }

        setupToast();
        setupSubmitColorTransition(btnSubmitLogin);
        setupSubmitColorTransition(btnSubmitRegister);
        setupTabs();
        setupPasswordToggles();
        setupWrapperFocus();
        setupDateParsing();
        setupKeyboardNavigation();
        setupEntranceAndLifecycle();
        if (lblBrandTitle != null) {
            try {
                javafx.scene.text.Font brandFont = javafx.scene.text.Font.loadFont(
                        getClass().getResource("/com/algorithmstudio/fonts/google-sans/GoogleSans-Bold.ttf").toExternalForm(), 28.0);
                if (brandFont != null) {
                    lblBrandTitle.setFont(brandFont);
                }
            } catch (Exception e) {
                System.err.println("Warning: Could not load Google Sans brand font: " + e.getMessage());
            }
        }

        if (regGenderDobBox != null && regGenderDobBox.getChildren().size() >= 2) {
            regGenderDobBox.setMaxWidth(400.0);
            Node col1 = regGenderDobBox.getChildren().get(0);
            Node col2 = regGenderDobBox.getChildren().get(1);
            if (col1 instanceof Region r1 && col2 instanceof Region r2) {
                javafx.beans.binding.DoubleBinding halfWidth = javafx.beans.binding.Bindings.createDoubleBinding(
                        () -> {
                            double boxW = regGenderDobBox.getWidth();
                            if (boxW <= 0) boxW = 380.0;
                            double clampedW = Math.min(400.0, boxW);
                            return Math.max(0.0, (clampedW - regGenderDobBox.getSpacing()) / 2.0);
                        },
                        regGenderDobBox.widthProperty(), regGenderDobBox.spacingProperty()
                );
                r1.prefWidthProperty().bind(halfWidth);
                r2.prefWidthProperty().bind(halfWidth);
                r1.maxWidthProperty().bind(halfWidth);
                r2.maxWidthProperty().bind(halfWidth);
                r1.setMinWidth(0);
                r2.setMinWidth(0);
            }
        }

        if (regGender != null) {
            regGender.getItems().setAll("Nam", "Nữ", "Khác");
            regGender.setPromptText("Giới tính");
            ListCell<String> buttonCell = new ListCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(empty || item == null ? regGender.getPromptText() : item);
                }
            };
            buttonCell.getStyleClass().add("lavender-combo-button-cell");
            regGender.setButtonCell(buttonCell);
            regGender.setValue(null);
        }
    }

    private void setupTabs() {
        if (tabLogin != null) tabLogin.setOnAction(e -> setTab("login"));
        if (tabRegister != null) tabRegister.setOnAction(e -> setTab("register"));
        if (btnSubmitLogin != null) btnSubmitLogin.setOnAction(e -> handleLogin());
        if (btnUseTrial != null) btnUseTrial.setOnAction(e -> handleUseTrial());
        if (btnSubmitRegister != null) btnSubmitRegister.setOnAction(e -> handleRegister());
        tabSelection.addListener((obs, before, after) -> {
            if ((before.doubleValue() < 0.5) != (after.doubleValue() < 0.5)) {
                updateTabStyles(after.doubleValue() < 0.5);
            }
        });
        if (authTabIndicator != null && tabLogin != null && tabRegister != null) {
            authTabIndicator.layoutXProperty().bind(tabLogin.layoutXProperty().add(
                    tabRegister.layoutXProperty().subtract(tabLogin.layoutXProperty()).multiply(tabSelection)));
            authTabIndicator.layoutYProperty().bind(tabLogin.layoutYProperty());
            Runnable resize = () -> authTabIndicator.resize(tabLogin.getWidth(), tabLogin.getHeight());
            tabLogin.widthProperty().addListener((obs, before, after) -> resize.run());
            tabLogin.heightProperty().addListener((obs, before, after) -> resize.run());
            resize.run();
        }
    }

    private void updateTabStyles(boolean isLogin) {
        if (tabLogin != null) {
            tabLogin.getStyleClass().removeAll("auth-segment-btn-active", "btn-primary");
            if (isLogin) tabLogin.getStyleClass().add("auth-segment-btn-active");
        }
        if (tabRegister != null) {
            tabRegister.getStyleClass().removeAll("auth-segment-btn-active", "btn-primary");
            if (!isLogin) tabRegister.getStyleClass().add("auth-segment-btn-active");
        }
    }

    private void slideTabSelection(boolean isLogin, boolean changed) {
        double target = isLogin ? 0 : 1;
        if (!changed) return;
        double current = tabSelection.get();
        if (tabTransition != null) tabTransition.stop();
        tabSelection.set(current);
        if (tabSwitcher == null || tabSwitcher.getScene() == null || tabSwitcher.getWidth() <= 0) {
            tabSelection.set(target);
            return;
        }
        tabTransition = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(tabSelection, current)),
                new KeyFrame(Duration.millis(260), new KeyValue(tabSelection, target, Interpolator.EASE_BOTH)));
        tabTransition.play();
    }

    private void handleUseTrial() {
        if (disposed || submitting || AppSceneTransition.isActive()) {
            return;
        }
        try {
            submitting = true;
            if (btnUseTrial != null) btnUseTrial.setDisable(true);
            if (btnSubmitLogin != null) btnSubmitLogin.setDisable(true);
            App.enterTrial();
        } catch (RuntimeException failure) {
            submitting = false;
            if (btnUseTrial != null) btnUseTrial.setDisable(false);
            if (btnSubmitLogin != null) btnSubmitLogin.setDisable(false);
            showToast("Không thể mở Chương trình Trải nghiệm. Vui lòng thử lại.", "error");
        }
    }

    private void setupPasswordToggles() {
        // Login Password Pair
        if (loginPassword != null && loginPasswordVisible != null && btnEyeLogin != null) {
            setupPasswordPair(loginPassword, loginPasswordVisible, btnEyeLogin, true);
        }

        // Register Password Pair
        if (regPassword != null && regPasswordVisible != null && btnEyeRegister != null) {
            setupPasswordPair(regPassword, regPasswordVisible, btnEyeRegister, false);
        }
    }

    private static final PseudoClass PSEUDO_FIELD_FOCUSED = PseudoClass.getPseudoClass("field-focused");

    private void setupWrapperFocus() {
        if (loginUsername != null) {
            wireWrapperFocus(loginUsername.getParent(), loginUsername);
        }
        if (loginPassword != null && loginPasswordVisible != null) {
            wireWrapperFocus(loginPassword.getParent(), loginPassword, loginPasswordVisible);
        }
        if (regUsername != null) {
            wireWrapperFocus(regUsername.getParent(), regUsername);
        }
        if (regPassword != null && regPasswordVisible != null) {
            wireWrapperFocus(regPassword.getParent(), regPassword, regPasswordVisible);
        }
        if (regFullName != null) {
            wireWrapperFocus(regFullName.getParent(), regFullName);
        }
        if (regGender != null) {
            wireWrapperFocus(regGender.getParent(), regGender);
        }
        if (regDob != null) {
            wireWrapperFocus(regDob.getParent(), regDob, regDob.getEditor());
        }
    }

    private void wireWrapperFocus(Node wrapper, Node... inputs) {
        if (wrapper == null) return;
        for (Node input : inputs) {
            if (input == null) continue;
            input.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
                boolean anyFocused = Boolean.TRUE.equals(isFocused);
                if (!anyFocused) {
                    for (Node n : inputs) {
                        if (n != null && n.isFocused()) {
                            anyFocused = true;
                            break;
                        }
                    }
                }
                updateWrapperFocusState(wrapper, anyFocused);
            });
        }
    }

    public static void updateWrapperFocusState(Node wrapper, boolean focused) {
        if (wrapper == null) return;
        wrapper.pseudoClassStateChanged(PSEUDO_FIELD_FOCUSED, focused);
        if (focused) {
            if (!wrapper.getStyleClass().contains("field-focused")) {
                wrapper.getStyleClass().add("field-focused");
            }
        } else {
            wrapper.getStyleClass().remove("field-focused");
        }
    }

    private void applyEyeIcon(Button eyeBtn, String iconName) {
        eyeBtn.setGraphic(IconHelper.createIcon(iconName, 16, "lavender-eye-icon"));
    }

    private void setupPasswordPair(PasswordField masked, TextField visible, Button eyeBtn,
                                   boolean isLogin) {
        applyEyeIcon(eyeBtn, "eye");
        eyeBtn.setTooltip(new Tooltip("Hiện mật khẩu"));
        eyeBtn.setAccessibleText("Hiện mật khẩu");
        eyeBtn.setFocusTraversable(true);

        if (!isLogin) {
            masked.setTooltip(new Tooltip("Mật khẩu từ 8 đến 128 ký tự"));
            visible.setTooltip(new Tooltip("Mật khẩu từ 8 đến 128 ký tự"));
        }

        // Text synchronization
        masked.textProperty().addListener((obs, oldV, newV) -> {
            boolean syncing = isLogin ? syncingLoginPassword : syncingRegPassword;
            if (!syncing) {
                setSyncing(isLogin, true);
                visible.setText(newV != null ? newV : "");
                setSyncing(isLogin, false);
            }

        });

        visible.textProperty().addListener((obs, oldV, newV) -> {
            boolean syncing = isLogin ? syncingLoginPassword : syncingRegPassword;
            if (!syncing) {
                setSyncing(isLogin, true);
                masked.setText(newV != null ? newV : "");
                setSyncing(isLogin, false);
            }

        });

        eyeBtn.setOnAction(e -> {
            boolean currentlyRevealed = isLogin ? loginPasswordRevealed : regPasswordRevealed;
            boolean nextRevealed = !currentlyRevealed;
            if (isLogin) loginPasswordRevealed = nextRevealed;
            else regPasswordRevealed = nextRevealed;
            applyPasswordReveal(masked, visible, eyeBtn, nextRevealed);
        });
    }

    private void setSyncing(boolean isLogin, boolean syncing) {
        if (isLogin) syncingLoginPassword = syncing;
        else syncingRegPassword = syncing;
    }

    private void applyPasswordReveal(PasswordField masked, TextField visible, Button eyeBtn, boolean revealed) {
        if (revealed) {
            int caret = masked.getCaretPosition();
            IndexRange selection = masked.getSelection();
            boolean hadFieldFocus = masked.isFocused();
            boolean hadEyeFocus = eyeBtn.isFocused();

            masked.setVisible(false);
            masked.setManaged(false);
            visible.setVisible(true);
            visible.setManaged(true);

            if (selection != null && selection.getLength() > 0) {
                visible.selectRange(selection.getStart(), selection.getEnd());
            } else {
                visible.positionCaret(Math.min(caret, visible.getText().length()));
            }

            if (hadFieldFocus) {
                visible.requestFocus();
            } else if (hadEyeFocus) {
                eyeBtn.requestFocus();
            }

            applyEyeIcon(eyeBtn, "eye-off");
            eyeBtn.setTooltip(new Tooltip("Ẩn mật khẩu"));
            eyeBtn.setAccessibleText("Ẩn mật khẩu");
        } else {
            int caret = visible.getCaretPosition();
            IndexRange selection = visible.getSelection();
            boolean hadFieldFocus = visible.isFocused();
            boolean hadEyeFocus = eyeBtn.isFocused();

            visible.setVisible(false);
            visible.setManaged(false);
            masked.setVisible(true);
            masked.setManaged(true);

            if (selection != null && selection.getLength() > 0) {
                masked.selectRange(selection.getStart(), selection.getEnd());
            } else {
                masked.positionCaret(Math.min(caret, masked.getText().length()));
            }

            if (hadFieldFocus) {
                masked.requestFocus();
            } else if (hadEyeFocus) {
                eyeBtn.requestFocus();
            }

            applyEyeIcon(eyeBtn, "eye");
            eyeBtn.setTooltip(new Tooltip("Hiện mật khẩu"));
            eyeBtn.setAccessibleText("Hiện mật khẩu");
        }
    }

    public void resetPasswordVisibility() {
        if (loginPasswordRevealed && loginPassword != null && loginPasswordVisible != null && btnEyeLogin != null) {
            loginPasswordRevealed = false;
            applyPasswordReveal(loginPassword, loginPasswordVisible, btnEyeLogin, false);
        }
        if (regPasswordRevealed && regPassword != null && regPasswordVisible != null && btnEyeRegister != null) {
            regPasswordRevealed = false;
            applyPasswordReveal(regPassword, regPasswordVisible, btnEyeRegister, false);
        }
    }

    private static final DateTimeFormatter[] STRICT_DATE_PARSERS = new DateTimeFormatter[]{
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("d-M-uuuu").withResolverStyle(ResolverStyle.STRICT)
    };
    private static final DateTimeFormatter STRICT_DISPLAY_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    public static LocalDate parseStrictDate(String string) {
        if (string == null || string.trim().isEmpty()) {
            return null;
        }
        String s = string.trim();
        for (DateTimeFormatter dtf : STRICT_DATE_PARSERS) {
            try {
                return LocalDate.parse(s, dtf);
            } catch (DateTimeParseException ignored) {
            }
        }
        return null;
    }

    private void setupDateParsing() {
        if (regDob == null) return;

        StringConverter<LocalDate> converter = new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return date != null ? STRICT_DISPLAY_FORMATTER.format(date) : "";
            }

            @Override
            public LocalDate fromString(String string) {
                return parseStrictDate(string);
            }
        };

        regDob.setConverter(converter);
        regDob.setPromptText("Ngày sinh");
        regDob.setTooltip(new Tooltip("Ngày sinh (dd/MM/yyyy)"));
        regDob.setAccessibleHelp("Nhập ngày sinh theo định dạng dd/MM/yyyy.");

        // Listener for incremental typing in editor without midtyping mutation
        regDob.getEditor().textProperty().addListener((obs, oldV, newV) -> {
            if (newV == null || newV.trim().isEmpty()) {
                regDob.setValue(null);
            }
        });

    }

    private void setupKeyboardNavigation() {
        if (loginUsername != null) {
            loginUsername.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) {
                    if (loginPasswordRevealed && loginPasswordVisible != null) {
                        loginPasswordVisible.requestFocus();
                    } else if (loginPassword != null) {
                        loginPassword.requestFocus();
                    }
                }
            });
        }
        if (loginPassword != null) {
            loginPassword.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) handleLogin();
            });
        }
        if (loginPasswordVisible != null) {
            loginPasswordVisible.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) handleLogin();
            });
        }

        if (regUsername != null) {
            regUsername.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) {
                    if (regPasswordRevealed && regPasswordVisible != null) {
                        regPasswordVisible.requestFocus();
                    } else if (regPassword != null) {
                        regPassword.requestFocus();
                    }
                }
            });
        }
        if (regPassword != null) {
            regPassword.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER && regFullName != null) {
                    regFullName.requestFocus();
                }
            });
        }
        if (regPasswordVisible != null) {
            regPasswordVisible.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER && regFullName != null) {
                    regFullName.requestFocus();
                }
            });
        }
        if (regFullName != null) {
            regFullName.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) {
                    if (regGender != null) regGender.requestFocus();
                    else handleRegister();
                }
            });
        }
        if (regDob != null && regDob.getEditor() != null) {
            regDob.getEditor().setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) handleRegister();
            });
        }
    }

    private void setupEntranceAndLifecycle() {
        if (authShell != null) {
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
                        authShell.setOpacity(0);
                        entranceTransition = new Timeline(new KeyFrame(Duration.millis(320),
                                new KeyValue(authShell.opacityProperty(), 1, Interpolator.EASE_OUT)));
                        entranceTransition.play();
                    });
                } else {
                    dispose();
                }
            });
        }
    }

    private void updateResponsiveLayout() {
        if (authStory != null) {
            authStory.setVisible(false);
            authStory.setManaged(false);
        }
    }

    private void setupSubmitColorTransition(Button button) {
        if (button == null) return;
        DoubleProperty blend = new SimpleDoubleProperty(0);
        Color neon = Color.web("#00EDDC");
        Color white = Color.WHITE;
        Color hoverNeon = Color.web("#27FFE6");
        blend.addListener((obs, before, after) -> button.setStyle(
                "-auth-button-start: " + neon.interpolate(hoverNeon, after.doubleValue()).toString().replace("0x", "#")
                + "; -auth-button-end: " + white.toString().replace("0x", "#") + ";"));
        Timeline transition = new Timeline();
        submitColorTransitions.add(transition);
        button.hoverProperty().addListener((obs, before, hovered) -> {
            if (disposed) return;
            transition.stop();
            transition.getKeyFrames().setAll(
                    new KeyFrame(Duration.ZERO, new KeyValue(blend, blend.get())),
                    new KeyFrame(Duration.millis(240), new KeyValue(blend, hovered ? 1 : 0, Interpolator.EASE_BOTH)));
            transition.play();
        });
    }

    private void stopTransitions() {
        submitColorTransitions.forEach(Timeline::stop);
        if (tabTransition != null) tabTransition.stop();
        tabSelection.set(panelRegister != null && panelRegister.isVisible() ? 1 : 0);
        if (formTransition != null) formTransition.stop();
        releaseFormSize();
        if (entranceTransition != null) entranceTransition.stop();
        if (authShell != null) {
            authShell.setTranslateY(0);
            authShell.setOpacity(1);
        }
        for (Node panel : new Node[]{panelLogin, panelRegister}) {
            if (panel != null) {
                panel.setTranslateX(0);
                panel.setTranslateY(0);
                panel.setOpacity(1);
            }
        }
    }

    public void dispose() {
        disposed = true;
        submitting = false;
        loginAttemptCounter.incrementAndGet();
        registerAttemptCounter.incrementAndGet();
        stopTransitions();
        hideToast();
        resetPasswordVisibility();
        if (loginPassword != null) loginPassword.clear();
        if (loginPasswordVisible != null) loginPasswordVisible.clear();
        if (regPassword != null) regPassword.clear();
        if (regPasswordVisible != null) regPasswordVisible.clear();

        if (observedScene != null) observedScene.widthProperty().removeListener(widthListener);
        observedScene = null;
    }

    public void setTab(String tab) {
        if (disposed) return;
        boolean isLogin = "login".equalsIgnoreCase(tab);
        boolean changed = (panelLogin != null && panelLogin.isVisible() != isLogin);
        double previousHeight = formViewport != null ? formViewport.getHeight() : 0;
        if (formTransition != null) formTransition.stop();
        releaseFormSize();
        for (Node panel : new Node[]{panelLogin, panelRegister}) {
            if (panel != null) {
                panel.setTranslateX(0);
                panel.setTranslateY(0);
                panel.setOpacity(1);
            }
        }
        slideTabSelection(isLogin, changed);

        if (panelLogin != null) {
            panelLogin.setVisible(isLogin);
            panelLogin.setManaged(isLogin);
        }
        if (panelRegister != null) {
            panelRegister.setVisible(!isLogin);
            panelRegister.setManaged(!isLogin);
        }

        resetPasswordVisibility();
        hideToast();

        VBox incoming = isLogin ? panelLogin : panelRegister;
        Runnable focus = () -> {
            if (isLogin) {
                if (loginUsername != null) loginUsername.requestFocus();
            } else {
                if (regUsername != null) regUsername.requestFocus();
            }
        };

        if (changed && incoming != null && incoming.getScene() != null && formViewport != null && previousHeight > 0) {
            incoming.applyCss();
            double targetHeight = incoming.prefHeight(formViewport.getWidth());
            formViewport.setMinHeight(0);
            formViewport.setMaxHeight(Region.USE_PREF_SIZE);
            formViewport.setPrefHeight(previousHeight);
            formViewport.setClip(formClip);
            incoming.setOpacity(0);
            incoming.setTranslateY(10);
            formTransition = new Timeline(new KeyFrame(Duration.millis(320),
                    new KeyValue(formViewport.prefHeightProperty(), targetHeight, Interpolator.EASE_BOTH),
                    new KeyValue(incoming.opacityProperty(), 1, Interpolator.EASE_OUT),
                    new KeyValue(incoming.translateYProperty(), 0, Interpolator.EASE_OUT)));
            formTransition.setOnFinished(e -> {
                releaseFormSize();
                focus.run();
            });
            formTransition.play();
        } else {
            focus.run();
        }
    }

    public boolean isDisposed() {
        return disposed;
    }

    private void releaseFormSize() {
        if (formViewport == null) return;
        formViewport.setMinHeight(Region.USE_COMPUTED_SIZE);
        formViewport.setPrefHeight(Region.USE_COMPUTED_SIZE);
        formViewport.setMaxHeight(Double.MAX_VALUE);
        formViewport.setClip(null);
    }

    public void triggerLoginForTesting(String username, String password) {
        if (loginUsername != null) loginUsername.setText(username);
        if (loginPassword != null) loginPassword.setText(password);
        handleLogin();
    }

    private void handleLogin() {
        if (disposed || submitting) {
            return;
        }

        resetPasswordVisibility();

        String u = loginUsername != null ? loginUsername.getText().trim() : "";
        String p = loginPassword != null ? loginPassword.getText() : "";

        if (u.isBlank()) {
            rejectInput(loginUsername, "Vui lòng nhập tên đăng nhập.");
            return;
        }
        if (p.isBlank()) {
            rejectInput(loginPassword, "Vui lòng nhập mật khẩu.");
            return;
        }

        hideToast();
        submitting = true;
        final long attempt = loginAttemptCounter.incrementAndGet();

        if (btnSubmitLogin != null) {
            btnSubmitLogin.setDisable(true);
            btnSubmitLogin.setText("Đang đăng nhập…");
        }
        if (btnUseTrial != null) {
            btnUseTrial.setDisable(true);
        }

        ClientSessionCoordinator.LoginTicket ticket = ClientSessionCoordinator.getInstance().loginWithTicket(u, p);
        final long expectedGen = ticket.generation();

        ticket.future().whenComplete((profile, ex) -> {
            Platform.runLater(() -> {
                submitting = false;
                if (disposed || attempt != loginAttemptCounter.get()) {
                    return;
                }

                resetPasswordVisibility();
                if (loginPassword != null) loginPassword.clear();
                if (loginPasswordVisible != null) loginPasswordVisible.clear();

                if (btnSubmitLogin != null) {
                    btnSubmitLogin.setDisable(false);
                    btnSubmitLogin.setText("Đăng nhập");
                }
                if (btnUseTrial != null) {
                    btnUseTrial.setDisable(false);
                }

                if (ex != null) {
                    if (panelLogin != null && !panelLogin.isVisible()) return;
                    String msg = ClientErrorMapper.toUserFriendlyMessage(ex);
                    showToast(msg, "error");
                    if (loginPassword != null) loginPassword.requestFocus();
                } else {
                    if (!ClientSessionCoordinator.getInstance().isAuthenticated()
                            || ClientSessionCoordinator.getInstance().getGeneration() != expectedGen) {
                        showToast("Phiên đăng nhập đã bị hủy.", "warning");
                        return;
                    }
                    hideToast();
                    onWorkspaceEnterAction.run();
                }
            });
        });
    }

    private void handleRegister() {
        if (disposed || submitting) {
            return;
        }

        resetPasswordVisibility();

        String u = regUsername != null ? regUsername.getText().trim() : "";
        String p = regPassword != null ? regPassword.getText() : "";
        String name = regFullName != null ? regFullName.getText().trim() : "";
        String gender = (regGender != null && regGender.getValue() != null && !regGender.getValue().isBlank() && !"Giới tính".equalsIgnoreCase(regGender.getValue().trim()))
                ? regGender.getValue() : "Chưa cập nhật";

        if (u.isBlank()) {
            rejectInput(regUsername, "Vui lòng nhập tên đăng nhập.");
            return;
        } else if (u.length() < 3 || u.length() > 32) {
            rejectInput(regUsername, "Tên đăng nhập phải từ 3 đến 32 ký tự.");
            return;
        } else if (!u.matches("^[a-zA-Z0-9._-]+$")) {
            rejectInput(regUsername, "Chỉ dùng chữ không dấu, số và các ký tự . _ -");
            return;
        }

        if (p.isBlank()) {
            rejectInput(regPassword, "Vui lòng nhập mật khẩu.");
            return;
        } else if (p.length() < 8 || p.length() > 128) {
            rejectInput(regPassword, "Mật khẩu phải từ 8 đến 128 ký tự.");
            return;
        }

        if (name.isBlank()) {
            rejectInput(regFullName, "Vui lòng nhập họ và tên.");
            return;
        }

        LocalDate resolvedDob = null;
        if (regDob != null) {
            String dobText = regDob.getEditor() != null ? regDob.getEditor().getText().trim() : "";
            if (!dobText.isEmpty()) {
                resolvedDob = parseStrictDate(dobText);
                if (resolvedDob == null) {
                    rejectInput(regDob.getEditor(), "Ngày sinh không đúng định dạng (dd/MM/yyyy).");
                    return;
                }
            } else {
                resolvedDob = regDob.getValue();
            }
            if (resolvedDob != null) {
                if (resolvedDob.isAfter(LocalDate.now())) {
                    rejectInput(regDob.getEditor(), "Ngày sinh không được ở tương lai.");
                    return;
                }
                regDob.setValue(resolvedDob);
            }
        }
        String dob = resolvedDob != null ? resolvedDob.toString() : "";

        hideToast();
        submitting = true;
        final long attempt = registerAttemptCounter.incrementAndGet();

        if (btnSubmitRegister != null) {
            btnSubmitRegister.setDisable(true);
            btnSubmitRegister.setText("Đang tạo tài khoản…");
        }

        RegisterRequestDto req = new RegisterRequestDto(u, p, name, gender, dob);
        ClientSessionCoordinator.getInstance().register(req)
                .whenComplete((profile, ex) -> {
                    Platform.runLater(() -> {
                        submitting = false;
                        if (disposed || attempt != registerAttemptCounter.get()) {
                            return;
                        }

                        resetPasswordVisibility();
                        if (regPassword != null) regPassword.clear();
                        if (regPasswordVisible != null) regPasswordVisible.clear();
                        if (loginPassword != null) loginPassword.clear();
                        if (loginPasswordVisible != null) loginPasswordVisible.clear();

                        if (btnSubmitRegister != null) {
                            btnSubmitRegister.setDisable(false);
                            btnSubmitRegister.setText("Tạo tài khoản");
                        }

                        if (ex != null) {
                            if (panelRegister != null && !panelRegister.isVisible()) return;
                            String msg = ClientErrorMapper.toUserFriendlyMessage(ex);
                            if (msg.contains("tồn tại")) {
                                msg = "Tên đăng nhập đã tồn tại, vui lòng chọn tên khác.";
                                if (regUsername != null) regUsername.requestFocus();
                            }
                            showToast(msg, "error");
                        } else {
                            setTab("login");
                            if (loginUsername != null) loginUsername.setText(u);
                            if (loginPassword != null) loginPassword.requestFocus();
                            showToast("Đăng ký thành công! Vui lòng nhập mật khẩu để đăng nhập.", "success");
                        }
                    });
                });
    }

    private void rejectInput(Node field, String message) {
        if (field != null) field.requestFocus();
        showToast(message, "warning");
    }

    private void setupToast() {
        if (authToast == null || authRoot == null) return;
        authToast.maxWidthProperty().bind(Bindings.min(480, Bindings.max(0, authRoot.widthProperty().subtract(32))));
        // Normalized travel keeps both ends outside the window even during resizing.
        authToast.translateXProperty().bind(toastTravel.multiply(
                authRoot.widthProperty().add(authToast.widthProperty()).divide(2).add(32)));
        authToast.setOnMouseEntered(event -> {
            if (toastTransition != null) toastTransition.pause();
        });
        authToast.setOnMouseExited(event -> {
            if (toastTransition != null && toastTransition.getStatus() == Animation.Status.PAUSED) {
                toastTransition.play();
            }
        });
    }

    private void showToast(String message, String kind) {
        if (disposed || authToast == null || message == null || message.isBlank()) return;
        boolean replacing = authToast.isVisible();
        double currentTravel = toastTravel.get();
        double currentOpacity = authToast.getOpacity();
        if (toastTransition != null) toastTransition.stop();
        toastTravel.set(replacing ? currentTravel : -1);
        authToast.setOpacity(replacing ? currentOpacity : 0);
        String heading = switch (kind) {
            case "warning" -> "Cần kiểm tra: ";
            case "success" -> "Thành công: ";
            default -> "Lỗi: ";
        };
        authToast.setText(heading + message);
        authToast.setAccessibleText(heading + message);
        authToast.getStyleClass().removeAll("auth-toast-error", "auth-toast-warning", "auth-toast-success");
        authToast.getStyleClass().add("auth-toast-" + kind);
        authToast.setVisible(true);
        authToast.notifyAccessibleAttributeChanged(AccessibleAttribute.TEXT);
        toastTransition = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(toastTravel, toastTravel.get()),
                        new KeyValue(authToast.opacityProperty(), authToast.getOpacity())),
                new KeyFrame(Duration.millis(400),
                        new KeyValue(toastTravel, -0.02, Interpolator.EASE_OUT),
                        new KeyValue(authToast.opacityProperty(), 1, Interpolator.EASE_OUT)),
                new KeyFrame(Duration.millis(2400),
                        new KeyValue(toastTravel, 0.02, Interpolator.LINEAR),
                        new KeyValue(authToast.opacityProperty(), 1)),
                new KeyFrame(Duration.millis(2700),
                        new KeyValue(toastTravel, 1, Interpolator.EASE_IN),
                        new KeyValue(authToast.opacityProperty(), 0, Interpolator.EASE_IN)));
        toastTransition.setOnFinished(event -> hideToast());
        toastTransition.play();
        if (authToast.isHover()) toastTransition.pause();
    }

    private void hideToast() {
        if (toastTransition != null) {
            toastTransition.stop();
            toastTransition = null;
        }
        if (authToast != null) {
            authToast.setVisible(false);
            authToast.setOpacity(0);
        }
        toastTravel.set(-1);
    }
}
