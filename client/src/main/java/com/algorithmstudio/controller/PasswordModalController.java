package com.algorithmstudio.controller;

import com.algorithmstudio.component.FloatingLabelHelper;

import com.algorithmstudio.protocol.dto.auth.PasswordChangeRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolException;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.protocol.transport.TransportException;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.util.IconHelper;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Controller for the 2-step password update modal.
 * Single overlay shell, sequential dialog steps.
 */
public class PasswordModalController implements Initializable {

    public enum ModalState {
        IDLE_STEP1,
        VERIFYING,
        IDLE_STEP2,
        COMMITTING,
        SUCCESS,
        OUTCOME_UNKNOWN,
        DISPOSED
    }

    /**
     * Dependency injection seam for password remote operations.
     */
    public interface PasswordService {
        CompletableFuture<SuccessResponseDto> verifyPassword(PasswordVerifyRequestDto reqDto);
        CompletableFuture<SuccessResponseDto> changePassword(PasswordChangeRequestDto reqDto);
        long getSessionEpoch();
        boolean isAuthenticated();
    }

    public static class DefaultPasswordService implements PasswordService {
        @Override
        public CompletableFuture<SuccessResponseDto> verifyPassword(PasswordVerifyRequestDto reqDto) {
            return ClientSessionCoordinator.getInstance().verifyPassword(reqDto);
        }

        @Override
        public CompletableFuture<SuccessResponseDto> changePassword(PasswordChangeRequestDto reqDto) {
            return ClientSessionCoordinator.getInstance().changePassword(reqDto);
        }

        @Override
        public long getSessionEpoch() {
            return ClientSessionCoordinator.getInstance().getGeneration();
        }

        @Override
        public boolean isAuthenticated() {
            return ClientSessionCoordinator.getInstance().isAuthenticated();
        }
    }

    // Header Controls
    @FXML private StackPane iconModalHead;
    @FXML private Label lblModalTitle;
    @FXML private Label lblModalSubtitle;
    @FXML private Button btnCloseModal;

    // Step 1 Controls
    @FXML private VBox step1Container;
    @FXML private PasswordField txtCurrentPassword;
    @FXML private TextField txtCurrentPasswordVisible;
    @FXML private Button btnToggleCurrentPassword;
    @FXML private Label lblCurrentPasswordError;

    @FXML private PasswordField txtNewPassword;
    @FXML private TextField txtNewPasswordVisible;
    @FXML private Button btnToggleNewPassword;
    @FXML private Label lblNewPasswordError;

    @FXML private Label lblStep1Status;
    @FXML private Button btnCancelStep1;
    @FXML private Button btnContinueStep1;

    // Step 2 Controls
    @FXML private VBox step2Container;
    @FXML private PasswordField txtConfirmPassword;
    @FXML private TextField txtConfirmPasswordVisible;
    @FXML private Button btnToggleConfirmPassword;
    @FXML private Label lblConfirmPasswordError;

    @FXML private Label lblStep2Status;
    @FXML private Button btnBackStep2;
    @FXML private Button btnCancelStep2;
    @FXML private Button btnSubmitStep2;

    // State & Lifecycle
    private ModalState state = ModalState.IDLE_STEP1;
    private final AtomicLong modalLifecycleEpoch = new AtomicLong(0);
    private final AtomicLong verifyRequestSeq = new AtomicLong(0);
    private CompletableFuture<?> inFlightFuture = null;
    private PasswordService passwordService = new DefaultPasswordService();
    private Runnable onCloseCallback;

    private boolean step1Verified = false;
    private String verifiedCurrentPassword = null;
    private String proposedNewPassword = null;

    private boolean currentPasswordRevealed = false;
    private boolean newPasswordRevealed = false;
    private boolean confirmPasswordRevealed = false;

    private boolean syncingCurrentPassword = false;
    private boolean syncingNewPassword = false;
    private boolean syncingConfirmPassword = false;

    public void setPasswordService(PasswordService service) {
        this.passwordService = service != null ? service : new DefaultPasswordService();
    }

    public void setOnCloseCallback(Runnable callback) {
        this.onCloseCallback = callback;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        if (iconModalHead != null && iconModalHead.getChildren().isEmpty()) {
            iconModalHead.getChildren().add(IconHelper.createIcon("key", 18, "icon-accent"));
        }
        if (btnCloseModal != null) {
            btnCloseModal.setGraphic(IconHelper.createIcon("x", 14, "icon"));
            btnCloseModal.setOnAction(e -> handleClose());
        }

        setupPasswordPair(
                txtCurrentPassword,
                txtCurrentPasswordVisible,
                btnToggleCurrentPassword,
                lblCurrentPasswordError,
                () -> currentPasswordRevealed,
                v -> currentPasswordRevealed = v,
                () -> syncingCurrentPassword,
                v -> syncingCurrentPassword = v,
                true
        );

        setupPasswordPair(
                txtNewPassword,
                txtNewPasswordVisible,
                btnToggleNewPassword,
                lblNewPasswordError,
                () -> newPasswordRevealed,
                v -> newPasswordRevealed = v,
                () -> syncingNewPassword,
                v -> syncingNewPassword = v,
                true
        );

        setupPasswordPair(
                txtConfirmPassword,
                txtConfirmPasswordVisible,
                btnToggleConfirmPassword,
                lblConfirmPasswordError,
                () -> confirmPasswordRevealed,
                v -> confirmPasswordRevealed = v,
                () -> syncingConfirmPassword,
                v -> syncingConfirmPassword = v,
                false
        );

        if (btnCancelStep1 != null) {
            btnCancelStep1.setOnAction(e -> handleClose());
        }
        if (btnContinueStep1 != null) {
            btnContinueStep1.setOnAction(e -> handleContinueStep1());
        }

        if (btnBackStep2 != null) {
            btnBackStep2.setOnAction(e -> handleBackStep2());
        }
        if (btnCancelStep2 != null) {
            btnCancelStep2.setOnAction(e -> handleClose());
        }
        if (btnSubmitStep2 != null) {
            btnSubmitStep2.setGraphic(IconHelper.createIcon("check", 14, "icon-white"));
            btnSubmitStep2.setOnAction(e -> handleSubmitStep2());
        }

        setupEnterKeyHandler(txtCurrentPassword, this::handleContinueStep1);
        setupEnterKeyHandler(txtCurrentPasswordVisible, this::handleContinueStep1);
        setupEnterKeyHandler(txtNewPassword, this::handleContinueStep1);
        setupEnterKeyHandler(txtNewPasswordVisible, this::handleContinueStep1);

        setupEnterKeyHandler(txtConfirmPassword, this::handleSubmitStep2);
        setupEnterKeyHandler(txtConfirmPasswordVisible, this::handleSubmitStep2);

        // Install outlined floating labels on password fields (Requirement A)
        installFloatingPassword(txtCurrentPassword, txtCurrentPasswordVisible, btnToggleCurrentPassword, "Mật khẩu hiện tại *");
        installFloatingPassword(txtNewPassword, txtNewPasswordVisible, btnToggleNewPassword, "Mật khẩu mới *");
        installFloatingPassword(txtConfirmPassword, txtConfirmPasswordVisible, btnToggleConfirmPassword, "Xác thực mật khẩu *");
    }

    private void installFloatingPassword(PasswordField masked, TextField visible, Button eyeBtn, String title) {
        if (masked == null || !(masked.getParent() instanceof StackPane wrapper)) return;
        Label label = null;
        if (wrapper.getParent() instanceof javafx.scene.layout.Pane parentPane) {
            int idx = parentPane.getChildren().indexOf(wrapper);
            if (idx > 0) {
                javafx.scene.Node prev = parentPane.getChildren().get(idx - 1);
                if (prev instanceof Label lbl) {
                    label = lbl;
                    parentPane.getChildren().remove(lbl);
                }
            }
        }
        if (label == null) {
            label = new Label(title);
        }
        label.getStyleClass().add("floating-field-label");
        if (!wrapper.getChildren().contains(label)) {
            wrapper.getChildren().add(label);
        }
        String prompt = masked.getPromptText();
        FloatingLabelHelper.installPassword(wrapper, masked, visible, eyeBtn, label, prompt);
    }

    private void setupEnterKeyHandler(TextField field, Runnable action) {
        if (field != null) {
            field.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() == KeyCode.ENTER) {
                    action.run();
                    e.consume();
                }
            });
        }
    }

    private void setupPasswordPair(
            PasswordField masked,
            TextField visible,
            Button eyeBtn,
            Label errorLabel,
            java.util.function.Supplier<Boolean> isRevealed,
            java.util.function.Consumer<Boolean> setRevealed,
            java.util.function.Supplier<Boolean> isSyncing,
            java.util.function.Consumer<Boolean> setSyncing,
            boolean invalidatesVerificationOnChange
    ) {
        if (masked == null || visible == null || eyeBtn == null) return;

        eyeBtn.setGraphic(IconHelper.createIcon("eye", 14, "icon-muted"));

        masked.textProperty().addListener((obs, oldV, newV) -> {
            if (!isSyncing.get()) {
                setSyncing.accept(true);
                visible.setText(newV != null ? newV : "");
                setSyncing.accept(false);
            }
            clearFieldError(masked, visible, errorLabel);
            if (invalidatesVerificationOnChange) {
                invalidateStep1Verification();
            }
        });

        visible.textProperty().addListener((obs, oldV, newV) -> {
            if (!isSyncing.get()) {
                setSyncing.accept(true);
                masked.setText(newV != null ? newV : "");
                setSyncing.accept(false);
            }
            clearFieldError(masked, visible, errorLabel);
            if (invalidatesVerificationOnChange) {
                invalidateStep1Verification();
            }
        });

        eyeBtn.setOnAction(e -> {
            boolean nextRevealed = !isRevealed.get();
            setRevealed.accept(nextRevealed);
            applyPasswordReveal(masked, visible, eyeBtn, nextRevealed);
        });
    }

    private void applyPasswordReveal(PasswordField masked, TextField visible, Button eyeBtn, boolean revealed) {
        if (masked == null || visible == null || eyeBtn == null) return;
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

            eyeBtn.setGraphic(IconHelper.createIcon("eye-off", 14, "icon-muted"));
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

            eyeBtn.setGraphic(IconHelper.createIcon("eye", 14, "icon-muted"));
            eyeBtn.setTooltip(new Tooltip("Hiện mật khẩu"));
            eyeBtn.setAccessibleText("Hiện mật khẩu");
        }
    }

    private void clearFieldError(PasswordField masked, TextField visible, Label errorLabel) {
        if (masked != null) masked.getStyleClass().remove("field-error");
        if (visible != null) visible.getStyleClass().remove("field-error");
        if (errorLabel != null) {
            errorLabel.setText("");
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
        }
    }

    private void invalidateStep1Verification() {
        verifyRequestSeq.incrementAndGet();
        step1Verified = false;
        verifiedCurrentPassword = null;
        proposedNewPassword = null;
        if (state == ModalState.VERIFYING) {
            cancelInFlightTask();
            state = ModalState.IDLE_STEP1;
            setStep1Loading(false);
        }
    }

    private void cancelInFlightTask() {
        if (inFlightFuture != null && !inFlightFuture.isDone()) {
            inFlightFuture.cancel(true);
            inFlightFuture = null;
        }
    }

    public void resetModal() {
        modalLifecycleEpoch.incrementAndGet();
        verifyRequestSeq.incrementAndGet();
        cancelInFlightTask();
        clearSecrets();

        this.state = ModalState.IDLE_STEP1;
        this.step1Verified = false;
        this.verifiedCurrentPassword = null;
        this.proposedNewPassword = null;

        // Reset reveals to masked
        if (currentPasswordRevealed) {
            currentPasswordRevealed = false;
            applyPasswordReveal(txtCurrentPassword, txtCurrentPasswordVisible, btnToggleCurrentPassword, false);
        }
        if (newPasswordRevealed) {
            newPasswordRevealed = false;
            applyPasswordReveal(txtNewPassword, txtNewPasswordVisible, btnToggleNewPassword, false);
        }
        if (confirmPasswordRevealed) {
            confirmPasswordRevealed = false;
            applyPasswordReveal(txtConfirmPassword, txtConfirmPasswordVisible, btnToggleConfirmPassword, false);
        }

        setStep1Loading(false);
        setStep2Loading(false);

        // Reset Step 2 Buttons
        if (btnBackStep2 != null) {
            btnBackStep2.setVisible(true);
            btnBackStep2.setManaged(true);
            btnBackStep2.setDisable(false);
        }
        if (btnCancelStep2 != null) {
            btnCancelStep2.setVisible(true);
            btnCancelStep2.setManaged(true);
            btnCancelStep2.setText("Hủy");
            btnCancelStep2.setDisable(false);
        }
        if (btnSubmitStep2 != null) {
            btnSubmitStep2.setVisible(true);
            btnSubmitStep2.setManaged(true);
            btnSubmitStep2.setDisable(false);
            btnSubmitStep2.setText("Đổi mật khẩu");
            btnSubmitStep2.setGraphic(IconHelper.createIcon("check", 14, "icon-white"));
        }

        clearStatusMessages();
        clearFieldError(txtCurrentPassword, txtCurrentPasswordVisible, lblCurrentPasswordError);
        clearFieldError(txtNewPassword, txtNewPasswordVisible, lblNewPasswordError);
        clearFieldError(txtConfirmPassword, txtConfirmPasswordVisible, lblConfirmPasswordError);

        goToStep(1);
    }

    public void goToStep(int step) {
        if (step == 1) {
            this.state = ModalState.IDLE_STEP1;
            if (lblModalTitle != null) lblModalTitle.setText("Thay đổi mật khẩu");
            if (lblModalSubtitle != null) lblModalSubtitle.setText("Bước 1: Nhập mật khẩu hiện tại và mật khẩu mới");
            if (step1Container != null) {
                step1Container.setVisible(true);
                step1Container.setManaged(true);
            }
            if (step2Container != null) {
                step2Container.setVisible(false);
                step2Container.setManaged(false);
            }
            Platform.runLater(() -> {
                if (txtCurrentPassword != null && txtCurrentPassword.isVisible()) {
                    txtCurrentPassword.requestFocus();
                } else if (txtCurrentPasswordVisible != null && txtCurrentPasswordVisible.isVisible()) {
                    txtCurrentPasswordVisible.requestFocus();
                }
            });
        } else if (step == 2) {
            this.state = ModalState.IDLE_STEP2;
            if (lblModalTitle != null) lblModalTitle.setText("Xác thực mật khẩu");
            if (lblModalSubtitle != null) lblModalSubtitle.setText("Bước 2: Nhập lại mật khẩu mới để xác nhận thay đổi");
            if (step1Container != null) {
                step1Container.setVisible(false);
                step1Container.setManaged(false);
            }
            if (step2Container != null) {
                step2Container.setVisible(true);
                step2Container.setManaged(true);
            }

            if (txtConfirmPassword != null) {
                txtConfirmPassword.setText("");
                txtConfirmPassword.setDisable(false);
            }
            if (txtConfirmPasswordVisible != null) {
                txtConfirmPasswordVisible.setText("");
                txtConfirmPasswordVisible.setDisable(false);
            }
            clearFieldError(txtConfirmPassword, txtConfirmPasswordVisible, lblConfirmPasswordError);
            if (lblStep2Status != null) {
                lblStep2Status.setText("");
                lblStep2Status.getStyleClass().clear();
            }

            // Restore Step 2 standard buttons
            if (btnBackStep2 != null) {
                btnBackStep2.setVisible(true);
                btnBackStep2.setManaged(true);
                btnBackStep2.setDisable(false);
            }
            if (btnCancelStep2 != null) {
                btnCancelStep2.setVisible(true);
                btnCancelStep2.setManaged(true);
                btnCancelStep2.setText("Hủy");
                btnCancelStep2.setDisable(false);
            }
            if (btnSubmitStep2 != null) {
                btnSubmitStep2.setVisible(true);
                btnSubmitStep2.setManaged(true);
                btnSubmitStep2.setDisable(false);
                btnSubmitStep2.setText("Đổi mật khẩu");
                btnSubmitStep2.setGraphic(IconHelper.createIcon("check", 14, "icon-white"));
            }

            Platform.runLater(() -> {
                if (txtConfirmPassword != null && txtConfirmPassword.isVisible()) {
                    txtConfirmPassword.requestFocus();
                } else if (txtConfirmPasswordVisible != null && txtConfirmPasswordVisible.isVisible()) {
                    txtConfirmPasswordVisible.requestFocus();
                }
            });
        }
    }

    public void handleContinueStep1() {
        if (state != ModalState.IDLE_STEP1) {
            return;
        }
        clearStatusMessages();

        String currentPass = getEffectivePassword(txtCurrentPassword, txtCurrentPasswordVisible);
        String newPass = getEffectivePassword(txtNewPassword, txtNewPasswordVisible);

        boolean hasError = false;

        // Validation for current password
        if (currentPass == null || currentPass.isEmpty()) {
            showFieldError(txtCurrentPassword, txtCurrentPasswordVisible, lblCurrentPasswordError, "Mật khẩu hiện tại không được để trống.");
            hasError = true;
        } else if (currentPass.length() < 8 || currentPass.length() > 128) {
            showFieldError(txtCurrentPassword, txtCurrentPasswordVisible, lblCurrentPasswordError, "Mật khẩu hiện tại phải từ 8 đến 128 ký tự.");
            hasError = true;
        }

        // Validation for new password
        if (newPass == null || newPass.isEmpty()) {
            showFieldError(txtNewPassword, txtNewPasswordVisible, lblNewPasswordError, "Mật khẩu mới không được để trống.");
            hasError = true;
        } else if (newPass.length() < 8 || newPass.length() > 128) {
            showFieldError(txtNewPassword, txtNewPasswordVisible, lblNewPasswordError, "Mật khẩu mới phải từ 8 đến 128 ký tự.");
            hasError = true;
        } else if (newPass.equals(currentPass)) {
            // Defense in depth check: new password exact matches current password
            showFieldError(txtNewPassword, txtNewPasswordVisible, lblNewPasswordError, "Mật khẩu mới không được trùng với mật khẩu hiện tại.");
            hasError = true;
        }

        if (hasError) {
            return;
        }

        // If current password was already verified and has not changed, proceed directly
        if (step1Verified && Objects.equals(verifiedCurrentPassword, currentPass) && Objects.equals(proposedNewPassword, newPass)) {
            goToStep(2);
            return;
        }

        // Set busy state BEFORE dispatching RPC to prevent duplicate Enter
        state = ModalState.VERIFYING;
        setStep1Loading(true);

        final long reqId = verifyRequestSeq.incrementAndGet();
        final long modalEpoch = modalLifecycleEpoch.get();
        final long sessionEpoch = passwordService.getSessionEpoch();

        CompletableFuture<SuccessResponseDto> future = passwordService.verifyPassword(new PasswordVerifyRequestDto(currentPass));
        this.inFlightFuture = future;

        future.whenComplete((resp, ex) -> runOnFxThread(() -> {
            // Discard stale callbacks if modal was reset, reopened, text edited, or request sequence moved.
            // ZERO MUTATION: return immediately without altering state or loading indicators!
            if (modalLifecycleEpoch.get() != modalEpoch
                    || reqId != verifyRequestSeq.get()
                    || state != ModalState.VERIFYING) {
                return;
            }

            // Separate same-request auth loss from stale request handling
            if (passwordService.getSessionEpoch() != sessionEpoch || !passwordService.isAuthenticated()) {
                clearSecrets();
                state = ModalState.IDLE_STEP1;
                setStep1Loading(false);
                inFlightFuture = null;
                showStep1StatusError("Phiên làm việc đã hết hạn. Vui lòng đăng nhập lại.");
                return;
            }

            setStep1Loading(false);
            inFlightFuture = null;

            if (ex != null) {
                step1Verified = false;
                verifiedCurrentPassword = null;
                proposedNewPassword = null;
                state = ModalState.IDLE_STEP1;
                handleVerifyError(ex);
            } else if (resp != null && resp.isSuccess()) {
                step1Verified = true;
                verifiedCurrentPassword = currentPass;
                proposedNewPassword = newPass;
                goToStep(2);
            } else {
                step1Verified = false;
                verifiedCurrentPassword = null;
                proposedNewPassword = null;
                state = ModalState.IDLE_STEP1;
                showStep1StatusError("Xác thực mật khẩu không thành công.");
            }
        }));
    }

    private void handleVerifyError(Throwable rawEx) {
        Throwable ex = unwrapException(rawEx);
        if (ex instanceof CancellationException) {
            return;
        }

        if (ex instanceof ProtocolSyntaxException pse) {
            ErrorCode code = pse.getErrorCode();
            if (code == ErrorCode.INVALID_CREDENTIALS || code == ErrorCode.UNAUTHENTICATED) {
                showFieldError(txtCurrentPassword, txtCurrentPasswordVisible, lblCurrentPasswordError, "Mật khẩu hiện tại không chính xác.");
                return;
            } else if (code == ErrorCode.RESOURCE_LIMIT || code == ErrorCode.SERVER_BUSY) {
                showStep1StatusError("Quá nhiều yêu cầu thử lại. Vui lòng thử lại sau.");
                return;
            } else if (code == ErrorCode.TIMEOUT) {
                showStep1StatusError("Hết thời gian chờ phản hồi từ máy chủ. Vui lòng thử lại.");
                return;
            } else if (code == ErrorCode.VALIDATION_FAILED) {
                showStep1StatusError(pse.getMessage() != null && !pse.getMessage().isBlank()
                        ? pse.getMessage() : "Mật khẩu không hợp lệ.");
                return;
            }
        }

        if (ex instanceof TimeoutException) {
            showStep1StatusError("Hết thời gian chờ phản hồi từ máy chủ. Vui lòng thử lại.");
            return;
        }
        if (ex instanceof IOException || ex instanceof TransportException) {
            showStep1StatusError("Lỗi kết nối máy chủ. Vui lòng thử lại.");
            return;
        }

        showStep1StatusError("Kiểm tra mật khẩu thất bại. Vui lòng thử lại.");
    }

    public void handleBackStep2() {
        if (state != ModalState.IDLE_STEP2) return;
        clearFieldError(txtConfirmPassword, txtConfirmPasswordVisible, lblConfirmPasswordError);
        if (txtConfirmPassword != null) txtConfirmPassword.setText("");
        if (txtConfirmPasswordVisible != null) txtConfirmPasswordVisible.setText("");
        goToStep(1);
    }

    public void handleSubmitStep2() {
        if (state != ModalState.IDLE_STEP2) {
            return; // Disallow Enter when COMMITTING, SUCCESS, or OUTCOME_UNKNOWN
        }
        clearStatusMessages();

        String currentPass = getEffectivePassword(txtCurrentPassword, txtCurrentPasswordVisible);
        String newPass = getEffectivePassword(txtNewPassword, txtNewPasswordVisible);
        String confirmPass = getEffectivePassword(txtConfirmPassword, txtConfirmPasswordVisible);

        // Validation for confirmation matching
        if (confirmPass == null || confirmPass.isEmpty()) {
            showFieldError(txtConfirmPassword, txtConfirmPasswordVisible, lblConfirmPasswordError, "Vui lòng xác thực mật khẩu mới.");
            return;
        }

        if (!Objects.equals(newPass, confirmPass)) {
            showFieldError(txtConfirmPassword, txtConfirmPasswordVisible, lblConfirmPasswordError, "Mật khẩu xác thực không khớp với mật khẩu mới.");
            return;
        }

        // Reverification requirement check
        if (!step1Verified || !Objects.equals(verifiedCurrentPassword, currentPass) || !Objects.equals(proposedNewPassword, newPass)) {
            goToStep(1);
            showStep1StatusError("Mật khẩu hiện tại cần được kiểm tra lại.");
            return;
        }

        // Set state to COMMITTING before dispatching RPC
        state = ModalState.COMMITTING;
        setStep2Loading(true);

        final long modalEpoch = modalLifecycleEpoch.get();
        final long sessionEpoch = passwordService.getSessionEpoch();

        CompletableFuture<SuccessResponseDto> future = passwordService.changePassword(new PasswordChangeRequestDto(currentPass, newPass));
        this.inFlightFuture = future;

        future.whenComplete((resp, ex) -> runOnFxThread(() -> {
            // Guard: If modal was reset, reopened or disposed while in flight
            if (modalLifecycleEpoch.get() != modalEpoch || state != ModalState.COMMITTING) {
                return;
            }

            inFlightFuture = null;

            // Epoch changed or user logged out during final commit:
            // Since request was already transmitted, the outcome is UNKNOWN! Do not silently close or pretend success!
            if (passwordService.getSessionEpoch() != sessionEpoch || !passwordService.isAuthenticated()) {
                transitionToOutcomeUnknown("Phiên làm việc đã thay đổi sau khi gửi yêu cầu đổi mật khẩu. Kết quả chưa được xác định; vui lòng kiểm tra đăng nhập bằng mật khẩu mới.");
                return;
            }

            if (ex != null) {
                handleChangePasswordError(ex);
            } else if (resp != null && resp.isSuccess()) {
                transitionToSuccess();
            } else {
                state = ModalState.IDLE_STEP2;
                setStep2Loading(false);
                showStep2StatusError("Đổi mật khẩu thất bại từ máy chủ.");
            }
        }));
    }

    private void handleChangePasswordError(Throwable rawEx) {
        Throwable ex = unwrapException(rawEx);

        if (ex instanceof ProtocolSyntaxException pse) {
            ErrorCode code = pse.getErrorCode();
            if (code == ErrorCode.INVALID_CREDENTIALS || code == ErrorCode.UNAUTHENTICATED) {
                state = ModalState.IDLE_STEP2;
                setStep2Loading(false);
                showStep2StatusError("Mật khẩu hiện tại không chính xác hoặc đã thay đổi.");
                return;
            } else if (code == ErrorCode.VALIDATION_FAILED) {
                state = ModalState.IDLE_STEP2;
                setStep2Loading(false);
                showStep2StatusError(pse.getMessage() != null && !pse.getMessage().isBlank()
                        ? pse.getMessage() : "Mật khẩu không hợp lệ.");
                return;
            } else if (code == ErrorCode.RESOURCE_LIMIT || code == ErrorCode.SERVER_BUSY) {
                state = ModalState.IDLE_STEP2;
                setStep2Loading(false);
                showStep2StatusError("Quá nhiều yêu cầu thử lại. Vui lòng thử lại sau.");
                return;
            }
        }

        // Any other failure after final dispatch (cancellation, timeout, transport drop, IO error,
        // unrecognized error) cannot guarantee whether the server committed the password update.
        // Treat conservatively as OUTCOME_UNKNOWN with cleared secrets and blocked resubmission.
        transitionToOutcomeUnknown("Không thể xác định kết quả đổi mật khẩu do lỗi kết nối hoặc phiên làm việc gián đoạn. Vui lòng thử đăng nhập bằng mật khẩu mới để kiểm tra.");
    }

    private void transitionToSuccess() {
        state = ModalState.SUCCESS;
        clearSecrets();

        if (lblModalTitle != null) lblModalTitle.setText("Thành công");
        if (lblModalSubtitle != null) lblModalSubtitle.setText("Mật khẩu của bạn đã được thay đổi thành công.");

        if (txtConfirmPassword != null) {
            txtConfirmPassword.setDisable(true);
            txtConfirmPassword.setText("");
        }
        if (txtConfirmPasswordVisible != null) {
            txtConfirmPasswordVisible.setDisable(true);
            txtConfirmPasswordVisible.setText("");
        }

        if (lblStep2Status != null) {
            lblStep2Status.setText("Đổi mật khẩu thành công! Bạn có thể sử dụng mật khẩu mới cho các lần đăng nhập tiếp theo.");
            lblStep2Status.getStyleClass().setAll("dialog-success-label");
            lblStep2Status.setVisible(true);
            lblStep2Status.setManaged(true);
        }

        // Configure actions for durable confirmation
        if (btnBackStep2 != null) {
            btnBackStep2.setVisible(false);
            btnBackStep2.setManaged(false);
        }
        if (btnSubmitStep2 != null) {
            btnSubmitStep2.setVisible(false);
            btnSubmitStep2.setManaged(false);
        }
        if (btnCancelStep2 != null) {
            btnCancelStep2.setVisible(true);
            btnCancelStep2.setManaged(true);
            btnCancelStep2.setText("Đóng");
            btnCancelStep2.setDisable(false);
            btnCancelStep2.requestFocus();
        }
        if (btnCloseModal != null) {
            btnCloseModal.setDisable(false);
        }
    }

    private void transitionToOutcomeUnknown(String message) {
        state = ModalState.OUTCOME_UNKNOWN;
        clearSecrets();

        if (lblModalTitle != null) lblModalTitle.setText("Kết quả chưa xác định");
        if (lblModalSubtitle != null) lblModalSubtitle.setText("Không thể kết nối đến máy chủ.");

        if (txtConfirmPassword != null) {
            txtConfirmPassword.setDisable(true);
            txtConfirmPassword.setText("");
        }
        if (txtConfirmPasswordVisible != null) {
            txtConfirmPasswordVisible.setDisable(true);
            txtConfirmPasswordVisible.setText("");
        }

        if (lblStep2Status != null) {
            lblStep2Status.setText(message);
            lblStep2Status.getStyleClass().setAll("dialog-error-label");
            lblStep2Status.setVisible(true);
            lblStep2Status.setManaged(true);
        }

        // Terminal state: No auto-retry or direct Enter resubmission!
        if (btnBackStep2 != null) {
            btnBackStep2.setVisible(false);
            btnBackStep2.setManaged(false);
        }
        if (btnSubmitStep2 != null) {
            btnSubmitStep2.setVisible(false);
            btnSubmitStep2.setManaged(false);
            btnSubmitStep2.setDisable(true);
        }
        if (btnCancelStep2 != null) {
            btnCancelStep2.setVisible(true);
            btnCancelStep2.setManaged(true);
            btnCancelStep2.setText("Đóng");
            btnCancelStep2.setDisable(false);
            btnCancelStep2.requestFocus();
        }
        if (btnCloseModal != null) {
            btnCloseModal.setDisable(false);
        }
    }

    public void handleClose() {
        if (state == ModalState.COMMITTING) {
            // Dismiss locked while commit is in flight
            return;
        }
        dispose();
        if (onCloseCallback != null) {
            onCloseCallback.run();
        }
    }

    public void dispose() {
        modalLifecycleEpoch.incrementAndGet();
        verifyRequestSeq.incrementAndGet();
        cancelInFlightTask();
        clearSecrets();
        this.state = ModalState.DISPOSED;
    }

    public void onSessionInvalidated() {
        if (state == ModalState.COMMITTING) {
            modalLifecycleEpoch.incrementAndGet();
            verifyRequestSeq.incrementAndGet();
            if (inFlightFuture != null) {
                inFlightFuture.cancel(true);
                inFlightFuture = null;
            }
            transitionToOutcomeUnknown("Phiên làm việc đã kết thúc sau khi gửi yêu cầu đổi mật khẩu. Kết quả chưa được xác định; vui lòng đăng nhập lại bằng mật khẩu mới để kiểm tra.");
        } else if (state == ModalState.OUTCOME_UNKNOWN || state == ModalState.SUCCESS || state == ModalState.DISPOSED) {
            // Retain visible terminal confirmation
        } else {
            dispose();
            if (onCloseCallback != null) {
                onCloseCallback.run();
            }
        }
    }

    private void clearSecrets() {
        if (txtCurrentPassword != null) txtCurrentPassword.setText("");
        if (txtCurrentPasswordVisible != null) txtCurrentPasswordVisible.setText("");
        if (txtNewPassword != null) txtNewPassword.setText("");
        if (txtNewPasswordVisible != null) txtNewPasswordVisible.setText("");
        if (txtConfirmPassword != null) txtConfirmPassword.setText("");
        if (txtConfirmPasswordVisible != null) txtConfirmPasswordVisible.setText("");
        this.verifiedCurrentPassword = null;
        this.proposedNewPassword = null;
        this.step1Verified = false;
    }

    private void runOnFxThread(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }

    private Throwable unwrapException(Throwable ex) {
        Throwable current = ex;
        while (current != null && (current instanceof CompletionException || current instanceof ExecutionException)) {
            if (current.getCause() != null) {
                current = current.getCause();
            } else {
                break;
            }
        }
        return current != null ? current : ex;
    }

    private String getEffectivePassword(PasswordField masked, TextField visible) {
        if (masked != null && masked.isVisible()) {
            return masked.getText() != null ? masked.getText() : "";
        }
        if (visible != null && visible.isVisible()) {
            return visible.getText() != null ? visible.getText() : "";
        }
        return masked != null && masked.getText() != null ? masked.getText() : "";
    }

    private void showFieldError(PasswordField masked, TextField visible, Label errorLabel, String message) {
        if (masked != null && !masked.getStyleClass().contains("field-error")) {
            masked.getStyleClass().add("field-error");
        }
        if (visible != null && !visible.getStyleClass().contains("field-error")) {
            visible.getStyleClass().add("field-error");
        }
        if (errorLabel != null) {
            errorLabel.setText(message);
            errorLabel.setVisible(true);
            errorLabel.setManaged(true);
        }
    }

    public void showStep1StatusError(String message) {
        if (lblStep1Status != null) {
            lblStep1Status.setText(message);
            lblStep1Status.getStyleClass().setAll("dialog-error-label");
            lblStep1Status.setVisible(true);
            lblStep1Status.setManaged(true);
        }
    }

    public void showStep2StatusError(String message) {
        if (lblStep2Status != null) {
            lblStep2Status.setText(message);
            lblStep2Status.getStyleClass().setAll("dialog-error-label");
            lblStep2Status.setVisible(true);
            lblStep2Status.setManaged(true);
        }
    }

    private void clearStatusMessages() {
        if (lblStep1Status != null) {
            lblStep1Status.setText("");
            lblStep1Status.getStyleClass().clear();
            lblStep1Status.setVisible(false);
            lblStep1Status.setManaged(false);
        }
        if (lblStep2Status != null) {
            lblStep2Status.setText("");
            lblStep2Status.getStyleClass().clear();
            lblStep2Status.setVisible(false);
            lblStep2Status.setManaged(false);
        }
    }

    private void setStep1Loading(boolean loading) {
        if (btnContinueStep1 != null) {
            btnContinueStep1.setDisable(loading);
            btnContinueStep1.setText(loading ? "Đang kiểm tra…" : "Tiếp tục");
        }
        if (btnCancelStep1 != null) btnCancelStep1.setDisable(loading);
        if (btnCloseModal != null) btnCloseModal.setDisable(loading);

        if (txtCurrentPassword != null) txtCurrentPassword.setDisable(loading);
        if (txtCurrentPasswordVisible != null) txtCurrentPasswordVisible.setDisable(loading);
        if (btnToggleCurrentPassword != null) btnToggleCurrentPassword.setDisable(loading);

        if (txtNewPassword != null) txtNewPassword.setDisable(loading);
        if (txtNewPasswordVisible != null) txtNewPasswordVisible.setDisable(loading);
        if (btnToggleNewPassword != null) btnToggleNewPassword.setDisable(loading);
    }

    private void setStep2Loading(boolean loading) {
        if (btnSubmitStep2 != null) {
            btnSubmitStep2.setDisable(loading);
            btnSubmitStep2.setText(loading ? "Đang cập nhật…" : "Đổi mật khẩu");
            btnSubmitStep2.setGraphic(loading ? null : IconHelper.createIcon("check", 14, "icon-white"));
        }
        if (btnBackStep2 != null) btnBackStep2.setDisable(loading);
        if (btnCancelStep2 != null) btnCancelStep2.setDisable(loading);
        if (btnCloseModal != null) btnCloseModal.setDisable(loading);

        if (txtConfirmPassword != null) txtConfirmPassword.setDisable(loading);
        if (txtConfirmPasswordVisible != null) txtConfirmPasswordVisible.setDisable(loading);
        if (btnToggleConfirmPassword != null) btnToggleConfirmPassword.setDisable(loading);
    }

    // Accessors for UI Tests and MainController
    public ModalState getState() { return state; }
    public boolean isInProgress() { return state == ModalState.COMMITTING; }
    public boolean isStep1Verified() { return step1Verified; }

    public PasswordField getTxtCurrentPassword() { return txtCurrentPassword; }
    public TextField getTxtCurrentPasswordVisible() { return txtCurrentPasswordVisible; }
    public Button getBtnToggleCurrentPassword() { return btnToggleCurrentPassword; }
    public Label getLblCurrentPasswordError() { return lblCurrentPasswordError; }

    public PasswordField getTxtNewPassword() { return txtNewPassword; }
    public TextField getTxtNewPasswordVisible() { return txtNewPasswordVisible; }
    public Button getBtnToggleNewPassword() { return btnToggleNewPassword; }
    public Label getLblNewPasswordError() { return lblNewPasswordError; }

    public PasswordField getTxtConfirmPassword() { return txtConfirmPassword; }
    public TextField getTxtConfirmPasswordVisible() { return txtConfirmPasswordVisible; }
    public Button getBtnToggleConfirmPassword() { return btnToggleConfirmPassword; }
    public Label getLblConfirmPasswordError() { return lblConfirmPasswordError; }

    public Button getBtnContinueStep1() { return btnContinueStep1; }
    public Button getBtnCancelStep1() { return btnCancelStep1; }
    public Button getBtnBackStep2() { return btnBackStep2; }
    public Button getBtnCancelStep2() { return btnCancelStep2; }
    public Button getBtnSubmitStep2() { return btnSubmitStep2; }
    public Button getBtnCloseModal() { return btnCloseModal; }

    public Label getLblStep1Status() { return lblStep1Status; }
    public Label getLblStep2Status() { return lblStep2Status; }
    public Label getLblModalTitle() { return lblModalTitle; }
    public Label getLblModalSubtitle() { return lblModalSubtitle; }
}
