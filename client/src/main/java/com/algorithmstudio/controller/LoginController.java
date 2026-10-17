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
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.shape.SVGPath;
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
 * Features full-window lavender background, centered 380-400px form without card wrapping,
 * native 32px triangle logo, floating labels when populated, password visibility toggle,
 * inline validation errors, sane date parsing, and keyboard accessibility.
 */
public class LoginController implements Initializable {

    @FXML private ScrollPane authScrollPane;
    @FXML private StackPane authBackgroundPane;
    @FXML private HBox brandHeader;
    @FXML private ImageView logoView;
    @FXML private Label lblBrandTitle;
    @FXML private Node authShell;
    @FXML private GridPane tabSwitcher;
    @FXML private StackPane formViewport;

    @FXML private Button tabLogin;
    @FXML private Button tabRegister;

    @FXML private VBox panelLogin;
    @FXML private VBox panelRegister;

    // Login Form Elements
    @FXML private TextField loginUsername;
    @FXML private Label lblLoginUsername;
    @FXML private Label errLoginUsername;

    @FXML private PasswordField loginPassword;
    @FXML private TextField loginPasswordVisible;
    @FXML private Button btnEyeLogin;
    @FXML private Label lblLoginPassword;
    @FXML private Label errLoginPassword;

    @FXML private Button btnSubmitLogin;
    @FXML private Button btnUseTrial;
    @FXML private Label msgLogin;

    // Register Form Elements
    @FXML private TextField regUsername;
    @FXML private Label lblRegUsername;
    @FXML private Label errRegUsername;

    @FXML private PasswordField regPassword;
    @FXML private TextField regPasswordVisible;
    @FXML private Button btnEyeRegister;
    @FXML private Label lblRegPassword;
    @FXML private Label errRegPassword;

    @FXML private TextField regFullName;
    @FXML private Label lblRegFullName;
    @FXML private Label errRegFullName;

    @FXML private HBox regGenderDobBox;
    @FXML private ComboBox<String> regGender;
    @FXML private Label lblRegGender;
    @FXML private Label errRegGender;

    @FXML private DatePicker regDob;
    @FXML private Label lblRegDob;
    @FXML private Label errRegDob;

    @FXML private Button btnSubmitRegister;
    @FXML private Label msgRegister;

    // Legacy / backward-compatibility fields (null-safe)
    @FXML private StackPane brandMark;
    @FXML private VBox authStory;
    @FXML private HBox noteLogin;
    @FXML private HBox noteRegister;

    private Timeline formTransition;
    private Timeline entranceTransition;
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
    public Label getLblLoginUsername() { return lblLoginUsername; }
    public Label getErrLoginUsername() { return errLoginUsername; }
    public Label getLblLoginPassword() { return lblLoginPassword; }
    public Label getErrLoginPassword() { return errLoginPassword; }
    public Button getBtnSubmitLogin() { return btnSubmitLogin; }
    public Button getBtnUseTrial() { return btnUseTrial; }
    public Label getMsgLogin() { return msgLogin; }
    public TextField getRegUsername() { return regUsername; }
    public PasswordField getRegPassword() { return regPassword; }
    public TextField getRegPasswordVisible() { return regPasswordVisible; }
    public Button getBtnEyeRegister() { return btnEyeRegister; }
    public Label getLblRegUsername() { return lblRegUsername; }
    public Label getErrRegUsername() { return errRegUsername; }
    public Label getLblRegPassword() { return lblRegPassword; }
    public Label getErrRegPassword() { return errRegPassword; }
    public TextField getRegFullName() { return regFullName; }
    public Label getLblRegFullName() { return lblRegFullName; }
    public Label getErrRegFullName() { return errRegFullName; }
    public ComboBox<String> getRegGender() { return regGender; }
    public Label getLblRegGender() { return lblRegGender; }
    public Label getErrRegGender() { return errRegGender; }
    public DatePicker getRegDob() { return regDob; }
    public Label getLblRegDob() { return lblRegDob; }
    public Label getErrRegDob() { return errRegDob; }
    public HBox getRegGenderDobBox() { return regGenderDobBox; }
    public Button getBtnSubmitRegister() { return btnSubmitRegister; }
    public Label getMsgRegister() { return msgRegister; }

    public static void setOnWorkspaceEnterActionForTesting(Runnable r) {
        onWorkspaceEnterAction = r != null ? r : App::enterWorkspace;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        if (authShell instanceof Region r) {
            r.setMaxHeight(Region.USE_PREF_SIZE);
            r.setMinHeight(Region.USE_PREF_SIZE);
        }

        setupTabs();
        setupFloatingLabelsAndErrors();
        setupPasswordToggles();
        setupWrapperFocus();
        setupDateParsing();
        setupKeyboardNavigation();
        setupEntranceAndLifecycle();
        if (lblBrandTitle != null) {
            try {
                javafx.scene.text.Font brandFont = com.algorithmstudio.util.FontHelper.loadBrandFont(30.0);
                if (brandFont != null) {
                    lblBrandTitle.setFont(brandFont);
                }
            } catch (Exception e) {
                System.err.println("Warning: Could not load Cormorant Garamond brand font: " + e.getMessage());
            }
        }

        if (regGenderDobBox != null && regGenderDobBox.getChildren().size() >= 2) {
            Node col1 = regGenderDobBox.getChildren().get(0);
            Node col2 = regGenderDobBox.getChildren().get(1);
            if (col1 instanceof Region r1 && col2 instanceof Region r2) {
                javafx.beans.binding.DoubleBinding halfWidth = javafx.beans.binding.Bindings.createDoubleBinding(
                        () -> Math.max(0.0, (regGenderDobBox.getWidth() - regGenderDobBox.getSpacing()) / 2.0),
                        regGenderDobBox.widthProperty(), regGenderDobBox.spacingProperty()
                );
                r1.prefWidthProperty().bind(halfWidth);
                r2.prefWidthProperty().bind(halfWidth);
                r1.minWidthProperty().bind(halfWidth);
                r2.minWidthProperty().bind(halfWidth);
            }
        }

        if (regGender != null) {
            regGender.getItems().setAll("Nam", "Nữ", "Khác");
            regGender.setPromptText("Giới tính");
            ListCell<String> buttonCell = new ListCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                    } else {
                        setText(item);
                    }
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
            if (msgLogin != null) {
                msgLogin.setText("Không thể mở Chương trình Trải nghiệm. Vui lòng thử lại.");
                msgLogin.setVisible(true);
                msgLogin.setManaged(true);
            }
        }
    }

    private void setupFloatingLabelsAndErrors() {
        // Login username
        wireFloatingLabel(loginUsername, lblLoginUsername);
        if (loginUsername != null) {
            loginUsername.textProperty().addListener((obs, o, n) -> clearFieldError(errLoginUsername));
        }

        // Register username
        wireFloatingLabel(regUsername, lblRegUsername);
        if (regUsername != null) {
            regUsername.textProperty().addListener((obs, o, n) -> clearFieldError(errRegUsername));
        }

        // Register full name
        wireFloatingLabel(regFullName, lblRegFullName);
        if (regFullName != null) {
            regFullName.textProperty().addListener((obs, o, n) -> clearFieldError(errRegFullName));
        }

        // Register gender
        if (regGender != null && lblRegGender != null) {
            StackPane.setAlignment(lblRegGender, Pos.TOP_LEFT);
            lblRegGender.setMouseTransparent(true);
            lblRegGender.toFront();
            regGender.valueProperty().addListener((obs, o, n) -> {
                boolean hasValue = n != null && !n.trim().isEmpty() && !"Giới tính".equalsIgnoreCase(n.trim());
                lblRegGender.setVisible(hasValue);
                lblRegGender.setManaged(hasValue);
                if (hasValue) {
                    if (!regGender.getStyleClass().contains("has-floating-label")) {
                        regGender.getStyleClass().add("has-floating-label");
                    }
                } else {
                    regGender.getStyleClass().remove("has-floating-label");
                }
                clearFieldError(errRegGender);
            });
            boolean hasValue = regGender.getValue() != null && !regGender.getValue().trim().isEmpty() && !"Giới tính".equalsIgnoreCase(regGender.getValue().trim());
            lblRegGender.setVisible(hasValue);
            lblRegGender.setManaged(hasValue);
        }
    }

    private void wireFloatingLabel(TextInputControl field, Label label) {
        if (field == null || label == null) return;
        StackPane.setAlignment(label, Pos.TOP_LEFT);
        label.setMouseTransparent(true);
        label.toFront();
        Runnable update = () -> {
            boolean hasText = field.getText() != null && !field.getText().isEmpty();
            label.setVisible(hasText);
            label.setManaged(hasText);
            if (hasText) {
                if (!field.getStyleClass().contains("has-floating-label")) {
                    field.getStyleClass().add("has-floating-label");
                }
            } else {
                field.getStyleClass().remove("has-floating-label");
            }
        };
        field.textProperty().addListener((obs, oldV, newV) -> update.run());
        update.run();
    }

    private void setupPasswordToggles() {
        // Login Password Pair
        if (loginPassword != null && loginPasswordVisible != null && btnEyeLogin != null) {
            setupPasswordPair(loginPassword, loginPasswordVisible, btnEyeLogin, lblLoginPassword, errLoginPassword, true);
        }

        // Register Password Pair
        if (regPassword != null && regPasswordVisible != null && btnEyeRegister != null) {
            setupPasswordPair(regPassword, regPasswordVisible, btnEyeRegister, lblRegPassword, errRegPassword, false);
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
        Node iconNode = IconHelper.createIcon(iconName, 16, "lavender-eye-icon");
        if (iconNode instanceof StackPane sp) {
            for (Node child : sp.getChildren()) {
                if (child instanceof SVGPath svg) {
                    svg.setStyle("-fx-stroke: #452b69; -fx-fill: transparent; -fx-stroke-width: 2px;");
                }
            }
        }
        eyeBtn.setGraphic(iconNode);
    }

    private void setupPasswordPair(PasswordField masked, TextField visible, Button eyeBtn,
                                   Label floatingLabel, Label errorLabel, boolean isLogin) {
        applyEyeIcon(eyeBtn, "eye");
        eyeBtn.setTooltip(new Tooltip("Hiện mật khẩu"));
        eyeBtn.setAccessibleText("Hiện mật khẩu");
        eyeBtn.setFocusTraversable(true);

        if (floatingLabel != null) {
            StackPane.setAlignment(floatingLabel, Pos.TOP_LEFT);
            floatingLabel.setMouseTransparent(true);
            floatingLabel.toFront();
        }

        // Text synchronization
        masked.textProperty().addListener((obs, oldV, newV) -> {
            boolean syncing = isLogin ? syncingLoginPassword : syncingRegPassword;
            if (!syncing) {
                setSyncing(isLogin, true);
                visible.setText(newV != null ? newV : "");
                setSyncing(isLogin, false);
            }
            clearFieldError(errorLabel);
        });

        visible.textProperty().addListener((obs, oldV, newV) -> {
            boolean syncing = isLogin ? syncingLoginPassword : syncingRegPassword;
            if (!syncing) {
                setSyncing(isLogin, true);
                masked.setText(newV != null ? newV : "");
                setSyncing(isLogin, false);
            }
            clearFieldError(errorLabel);
        });

        // Floating label wiring for both masked and visible
        wireFloatingLabel(masked, floatingLabel);
        visible.textProperty().addListener((obs, oldV, newV) -> {
            boolean hasText = newV != null && !newV.isEmpty();
            if (floatingLabel != null) {
                floatingLabel.setVisible(hasText);
                floatingLabel.setManaged(hasText);
            }
            if (hasText) {
                if (!visible.getStyleClass().contains("has-floating-label")) {
                    visible.getStyleClass().add("has-floating-label");
                }
            } else {
                visible.getStyleClass().remove("has-floating-label");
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

        if (lblRegDob != null) {
            StackPane.setAlignment(lblRegDob, Pos.TOP_LEFT);
            lblRegDob.setMouseTransparent(true);
            lblRegDob.toFront();
        }

        // Listener for incremental typing in editor without midtyping mutation
        regDob.getEditor().textProperty().addListener((obs, oldV, newV) -> {
            clearFieldError(errRegDob);
            boolean hasText = newV != null && !newV.trim().isEmpty();
            if (lblRegDob != null) {
                lblRegDob.setVisible(hasText);
                lblRegDob.setManaged(hasText);
            }
            if (hasText) {
                if (!regDob.getStyleClass().contains("has-floating-label")) {
                    regDob.getStyleClass().add("has-floating-label");
                }
                if (regDob.getEditor() != null && !regDob.getEditor().getStyleClass().contains("has-floating-label")) {
                    regDob.getEditor().getStyleClass().add("has-floating-label");
                }
            } else {
                regDob.getStyleClass().remove("has-floating-label");
                if (regDob.getEditor() != null) {
                    regDob.getEditor().getStyleClass().remove("has-floating-label");
                }
                regDob.setValue(null);
            }
        });

        regDob.valueProperty().addListener((obs, oldV, newV) -> {
            boolean hasValue = newV != null;
            if (lblRegDob != null) {
                lblRegDob.setVisible(hasValue);
                lblRegDob.setManaged(hasValue);
            }
            if (hasValue) {
                if (!regDob.getStyleClass().contains("has-floating-label")) {
                    regDob.getStyleClass().add("has-floating-label");
                }
                if (regDob.getEditor() != null && !regDob.getEditor().getStyleClass().contains("has-floating-label")) {
                    regDob.getEditor().getStyleClass().add("has-floating-label");
                }
            } else {
                String editorText = regDob.getEditor() != null ? regDob.getEditor().getText() : "";
                if (editorText == null || editorText.trim().isEmpty()) {
                    regDob.getStyleClass().remove("has-floating-label");
                    if (regDob.getEditor() != null) {
                        regDob.getEditor().getStyleClass().remove("has-floating-label");
                    }
                }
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

    private void stopTransitions() {
        if (formTransition != null) formTransition.stop();
        if (entranceTransition != null) entranceTransition.stop();
        if (authShell != null) {
            authShell.setTranslateY(0);
            authShell.setOpacity(1);
        }
        for (Node panel : new Node[]{panelLogin, panelRegister}) {
            if (panel != null) {
                panel.setTranslateX(0);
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
        resetPasswordVisibility();
        if (loginPassword != null) loginPassword.clear();
        if (loginPasswordVisible != null) loginPasswordVisible.clear();
        if (regPassword != null) regPassword.clear();
        if (regPasswordVisible != null) regPasswordVisible.clear();

        if (observedScene != null) observedScene.widthProperty().removeListener(widthListener);
        observedScene = null;
    }

    public void setTab(String tab) {
        boolean isLogin = "login".equalsIgnoreCase(tab);
        boolean changed = (panelLogin != null && panelLogin.isVisible() != isLogin);
        if (formTransition != null) formTransition.stop();
        for (Node panel : new Node[]{panelLogin, panelRegister}) {
            if (panel != null) {
                panel.setTranslateX(0);
                panel.setOpacity(1);
            }
        }
        if (tabLogin != null) {
            tabLogin.getStyleClass().removeAll("auth-segment-btn-active", "btn-primary");
            if (isLogin) tabLogin.getStyleClass().add("auth-segment-btn-active");
        }
        if (tabRegister != null) {
            tabRegister.getStyleClass().removeAll("auth-segment-btn-active", "btn-primary");
            if (!isLogin) tabRegister.getStyleClass().add("auth-segment-btn-active");
        }

        if (panelLogin != null) {
            panelLogin.setVisible(isLogin);
            panelLogin.setManaged(isLogin);
        }
        if (panelRegister != null) {
            panelRegister.setVisible(!isLogin);
            panelRegister.setManaged(!isLogin);
        }

        resetPasswordVisibility();
        clearAllFieldErrors();

        Node incoming = isLogin ? panelLogin : panelRegister;
        Runnable focus = () -> {
            if (isLogin) {
                if (loginUsername != null) loginUsername.requestFocus();
            } else {
                if (regUsername != null) regUsername.requestFocus();
            }
        };

        if (changed && incoming != null && incoming.getScene() != null) {
            incoming.setOpacity(0);
            formTransition = new Timeline(new KeyFrame(Duration.millis(160),
                    new KeyValue(incoming.opacityProperty(), 1, Interpolator.EASE_OUT)));
            formTransition.setOnFinished(e -> focus.run());
            formTransition.play();
        } else {
            focus.run();
        }
    }

    public boolean isDisposed() {
        return disposed;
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
        clearAllFieldErrors();

        String u = loginUsername != null ? loginUsername.getText().trim() : "";
        String p = loginPassword != null ? loginPassword.getText() : "";

        boolean hasError = false;
        if (u.isBlank()) {
            showFieldError(errLoginUsername, "Vui lòng nhập tên đăng nhập.");
            hasError = true;
        }
        if (p.isBlank()) {
            showFieldError(errLoginPassword, "Vui lòng nhập mật khẩu.");
            hasError = true;
        }

        if (hasError) {
            if (u.isBlank() && loginUsername != null) loginUsername.requestFocus();
            else if (loginPassword != null) loginPassword.requestFocus();
            return;
        }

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
                    String msg = ClientErrorMapper.toUserFriendlyMessage(ex);
                    setMessage(msgLogin, msg, true);
                    if (loginPassword != null) loginPassword.requestFocus();
                } else {
                    if (!ClientSessionCoordinator.getInstance().isAuthenticated()
                            || ClientSessionCoordinator.getInstance().getGeneration() != expectedGen) {
                        setMessage(msgLogin, "Phiên đăng nhập đã bị hủy.", true);
                        return;
                    }
                    clearAllFieldErrors();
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
        clearAllFieldErrors();

        String u = regUsername != null ? regUsername.getText().trim() : "";
        String p = regPassword != null ? regPassword.getText() : "";
        String name = regFullName != null ? regFullName.getText().trim() : "";
        String gender = (regGender != null && regGender.getValue() != null && !regGender.getValue().isBlank() && !"Giới tính".equalsIgnoreCase(regGender.getValue().trim()))
                ? regGender.getValue() : "Chưa cập nhật";

        boolean hasError = false;

        if (u.isBlank()) {
            showFieldError(errRegUsername, "Vui lòng nhập tên đăng nhập.");
            hasError = true;
        } else if (u.length() < 3 || u.length() > 32) {
            showFieldError(errRegUsername, "Tên đăng nhập phải từ 3 đến 32 ký tự.");
            hasError = true;
        } else if (!u.matches("^[a-zA-Z0-9._-]+$")) {
            showFieldError(errRegUsername, "Chỉ dùng chữ không dấu, số và các ký tự . _ -");
            hasError = true;
        }

        if (p.isBlank()) {
            showFieldError(errRegPassword, "Vui lòng nhập mật khẩu.");
            hasError = true;
        } else if (p.length() < 8 || p.length() > 128) {
            showFieldError(errRegPassword, "Mật khẩu phải từ 8 đến 128 ký tự.");
            hasError = true;
        }

        if (name.isBlank()) {
            showFieldError(errRegFullName, "Vui lòng nhập họ và tên.");
            hasError = true;
        }

        LocalDate resolvedDob = null;
        if (regDob != null) {
            String dobText = regDob.getEditor() != null ? regDob.getEditor().getText().trim() : "";
            if (!dobText.isEmpty()) {
                resolvedDob = parseStrictDate(dobText);
                if (resolvedDob == null) {
                    showFieldError(errRegDob, "Ngày sinh không đúng định dạng (dd/MM/yyyy).");
                    hasError = true;
                } else if (resolvedDob.isAfter(LocalDate.now())) {
                    showFieldError(errRegDob, "Ngày sinh không được ở tương lai.");
                    hasError = true;
                } else {
                    regDob.setValue(resolvedDob);
                }
            } else if (regDob.getValue() != null) {
                resolvedDob = regDob.getValue();
                if (resolvedDob.isAfter(LocalDate.now())) {
                    showFieldError(errRegDob, "Ngày sinh không được ở tương lai.");
                    hasError = true;
                }
            }
        }
        String dob = resolvedDob != null ? resolvedDob.toString() : "";

        if (hasError) {
            if (u.isBlank() && regUsername != null) regUsername.requestFocus();
            else if (p.isBlank() && regPassword != null) regPassword.requestFocus();
            else if (name.isBlank() && regFullName != null) regFullName.requestFocus();
            else if (resolvedDob == null && regDob != null && regDob.getEditor() != null) regDob.getEditor().requestFocus();
            return;
        }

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
                            String msg = ClientErrorMapper.toUserFriendlyMessage(ex);
                            setMessage(msgRegister, msg, true);
                            if (msg.contains("tồn tại")) {
                                showFieldError(errRegUsername, "Tên đăng nhập đã tồn tại, vui lòng chọn tên khác.");
                                if (regUsername != null) regUsername.requestFocus();
                            }
                        } else {
                            setTab("login");
                            if (loginUsername != null) loginUsername.setText(u);
                            if (loginPassword != null) loginPassword.requestFocus();
                            setMessage(msgLogin, "Đăng ký thành công! Vui lòng nhập mật khẩu để đăng nhập.", false);
                        }
                    });
                });
    }

    private void showFieldError(Label label, String msg) {
        if (label == null) return;
        label.setText(msg);
        label.setVisible(true);
        label.setManaged(true);
    }

    private void clearFieldError(Label label) {
        if (label == null) return;
        label.setText("");
        label.setVisible(false);
        label.setManaged(false);
    }

    private void clearAllFieldErrors() {
        clearFieldError(errLoginUsername);
        clearFieldError(errLoginPassword);
        clearFieldError(errRegUsername);
        clearFieldError(errRegPassword);
        clearFieldError(errRegFullName);
        clearFieldError(errRegGender);
        clearFieldError(errRegDob);
        clearMessages();
    }

    private void clearMessages() {
        if (msgLogin != null) {
            msgLogin.setText("");
            msgLogin.setVisible(false);
            msgLogin.setManaged(false);
            msgLogin.getStyleClass().removeAll("auth-error-msg", "auth-success-msg");
        }
        if (msgRegister != null) {
            msgRegister.setText("");
            msgRegister.setVisible(false);
            msgRegister.setManaged(false);
            msgRegister.getStyleClass().removeAll("auth-error-msg", "auth-success-msg");
        }
    }

    private void setMessage(Label label, String msg, boolean isError) {
        if (label == null) return;
        label.setText(msg);
        label.setVisible(!msg.isBlank());
        label.setManaged(!msg.isBlank());
        label.getStyleClass().removeAll("auth-error-msg", "auth-success-msg");
        label.getStyleClass().add(isError ? "auth-error-msg" : "auth-success-msg");
    }
}
