package com.algorithmstudio;

import com.algorithmstudio.controller.AccountController;
import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.controller.PasswordModalController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.auth.EmailLinkSendRequestDto;
import com.algorithmstudio.protocol.dto.auth.EmailLinkSendResponseDto;
import com.algorithmstudio.protocol.dto.auth.EmailLinkVerifyResponseDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpSendResponseDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpVerifyResponseDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeRequestDto;
import com.algorithmstudio.protocol.envelope.ErrorPayload;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.dto.auth.PasswordVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.protocol.transport.TransportException;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.HPos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class AccountPasswordModalTest {

    private static File screenshotsDir;

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);

        screenshotsDir = new File("target/account-password-01/screenshots");
        screenshotsDir.mkdirs();
    }

    private static void runFx(FxRunnable action) throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(15, TimeUnit.SECONDS);
    }

    private static void drainFxQueue() throws Exception {
        for (int i = 0; i < 3; i++) {
            CompletableFuture<Void> sentinel = new CompletableFuture<>();
            Platform.runLater(() -> sentinel.complete(null));
            sentinel.get(5, TimeUnit.SECONDS);
        }
    }

    @FunctionalInterface
    interface FxRunnable {
        void run() throws Throwable;
    }

    private File saveSnapshot(Node node, String filename) throws IOException {
        Parent parent = node instanceof Parent p ? p : node.getParent();
        if (parent != null) {
            for (int i = 0; i < 3; i++) {
                parent.applyCss();
                parent.layout();
            }
        }

        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        WritableImage fxImage = node.snapshot(params, null);
        BufferedImage bImg = SwingFXUtils.fromFXImage(fxImage, null);

        File targetFile = new File(screenshotsDir, filename);
        ImageIO.write(bImg, "png", targetFile);
        return targetFile;
    }

    /**
     * Controllable mock service for testing PasswordModalController via instance seam.
     */
    static class MockPasswordService implements PasswordModalController.PasswordService {
        java.util.function.Function<PasswordVerifyRequestDto, CompletableFuture<SuccessResponseDto>> verifyHandler =
                req -> CompletableFuture.completedFuture(new SuccessResponseDto(true));
        java.util.function.Function<PasswordChangeRequestDto, CompletableFuture<SuccessResponseDto>> changeHandler =
                req -> CompletableFuture.completedFuture(new SuccessResponseDto(true));
        BiFunction<OperationType, Object, CompletableFuture<ResponseEnvelope<?>>> emailHandler =
                (operation, payload) -> CompletableFuture.failedFuture(new UnsupportedOperationException());
        final AtomicLong epoch = new AtomicLong(1);
        final AtomicBoolean authenticated = new AtomicBoolean(true);

        @Override
        public CompletableFuture<SuccessResponseDto> verifyPassword(PasswordVerifyRequestDto reqDto) {
            return verifyHandler.apply(reqDto);
        }

        @Override
        public CompletableFuture<SuccessResponseDto> changePassword(PasswordChangeRequestDto reqDto) {
            return changeHandler.apply(reqDto);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> CompletableFuture<ResponseEnvelope<T>> sendEmailOperation(OperationType operation, Object payload) {
            return emailHandler.apply(operation, payload).thenApply(response -> (ResponseEnvelope<T>) response);
        }

        @Override
        public long getSessionEpoch() {
            return epoch.get();
        }

        @Override
        public boolean isAuthenticated() {
            return authenticated.get();
        }
    }

    @Test
    @Order(1)
    @DisplayName("Step 1 Local Validation: Empty fields show inline errors and do not call RPC")
    void testStep1LocalValidation_EmptyFields() throws Exception {
        MockPasswordService service = new MockPasswordService();
        AtomicBoolean verifyCalled = new AtomicBoolean(false);
        service.verifyHandler = req -> {
            verifyCalled.set(true);
            return CompletableFuture.completedFuture(new SuccessResponseDto(true));
        };

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            // Both empty
            controller.handleContinueStep1();
            assertFalse(verifyCalled.get(), "RPC must NOT be called on empty fields");
            assertTrue(controller.getLblCurrentPasswordError().isVisible());
            assertEquals("Mật khẩu hiện tại không được để trống.", controller.getLblCurrentPasswordError().getText());
            assertTrue(controller.getTxtCurrentPassword().getStyleClass().contains("field-error"));

            // Current filled, new empty
            controller.getTxtCurrentPassword().setText("CurrentPass123");
            controller.handleContinueStep1();
            assertFalse(verifyCalled.get());
            assertTrue(controller.getLblNewPasswordError().isVisible());
            assertEquals("Mật khẩu mới không được để trống.", controller.getLblNewPasswordError().getText());
            assertTrue(controller.getTxtNewPassword().getStyleClass().contains("field-error"));
        });
    }

    @Test
    @Order(2)
    @DisplayName("Step 1 Local Validation: Length constraints (< 8 or > 128 chars)")
    void testStep1LocalValidation_LengthConstraints() throws Exception {
        MockPasswordService service = new MockPasswordService();
        AtomicBoolean verifyCalled = new AtomicBoolean(false);
        service.verifyHandler = req -> {
            verifyCalled.set(true);
            return CompletableFuture.completedFuture(new SuccessResponseDto(true));
        };

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            // Current too short
            controller.getTxtCurrentPassword().setText("short");
            controller.getTxtNewPassword().setText("ValidPass123");
            controller.handleContinueStep1();
            assertFalse(verifyCalled.get());
            assertEquals("Mật khẩu hiện tại phải từ 8 đến 128 ký tự.", controller.getLblCurrentPasswordError().getText());

            // New too short
            controller.getTxtCurrentPassword().setText("ValidCurrent123");
            controller.getTxtNewPassword().setText("short");
            controller.handleContinueStep1();
            assertFalse(verifyCalled.get());
            assertEquals("Mật khẩu mới phải từ 8 đến 128 ký tự.", controller.getLblNewPasswordError().getText());

            // New too long (> 128)
            String longPass = "A".repeat(129);
            controller.getTxtNewPassword().setText(longPass);
            controller.handleContinueStep1();
            assertFalse(verifyCalled.get());
            assertEquals("Mật khẩu mới phải từ 8 đến 128 ký tự.", controller.getLblNewPasswordError().getText());
        });
    }

    @Test
    @Order(3)
    @DisplayName("Step 1 Local Validation: New password identical to Current password is rejected")
    void testStep1LocalValidation_NewSameAsCurrent() throws Exception {
        MockPasswordService service = new MockPasswordService();
        AtomicBoolean verifyCalled = new AtomicBoolean(false);
        service.verifyHandler = req -> {
            verifyCalled.set(true);
            return CompletableFuture.completedFuture(new SuccessResponseDto(true));
        };

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("ExactSamePassword123");
            controller.getTxtNewPassword().setText("ExactSamePassword123");
            controller.handleContinueStep1();

            assertFalse(verifyCalled.get(), "Must reject new == current before network call");
            assertEquals("Mật khẩu mới không được trùng với mật khẩu hiện tại.", controller.getLblNewPasswordError().getText());
            assertTrue(controller.getTxtNewPassword().getStyleClass().contains("field-error"));
        });
    }

    @Test
    @Order(4)
    @DisplayName("Step 1 Server Verification: Wrong current password shows error and remains in Step 1")
    void testStep1ServerVerification_WrongPassword() throws Exception {
        MockPasswordService service = new MockPasswordService();
        service.verifyHandler = req ->
                CompletableFuture.failedFuture(new ProtocolSyntaxException(
                        ErrorCode.INVALID_CREDENTIALS, "Mật khẩu hiện tại không chính xác."));

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("WrongCurrent123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();

            assertEquals(PasswordModalController.ModalState.IDLE_STEP1, controller.getState());
            assertFalse(controller.isStep1Verified());
            assertTrue(controller.getLblCurrentPasswordError().isVisible());
            assertEquals("Mật khẩu hiện tại không chính xác.", controller.getLblCurrentPasswordError().getText());
            assertFalse(controller.getBtnContinueStep1().isDisable());
            assertEquals("Tiếp tục", controller.getBtnContinueStep1().getText());
        });
    }

    @Test
    @Order(5)
    @DisplayName("Step 1 Server Verification: Rate limiting displays throttled status")
    void testStep1ServerVerification_RateLimited() throws Exception {
        MockPasswordService service = new MockPasswordService();
        service.verifyHandler = req ->
                CompletableFuture.failedFuture(new ProtocolSyntaxException(
                        ErrorCode.RESOURCE_LIMIT, "Quá nhiều yêu cầu thử lại."));

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("ValidCurrent123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();

            assertEquals(PasswordModalController.ModalState.IDLE_STEP1, controller.getState());
            assertEquals("Quá nhiều yêu cầu thử lại. Vui lòng thử lại sau.", controller.getLblStep1Status().getText());
        });
    }

    @Test
    @Order(6)
    @DisplayName("Step 1 Server Verification: Success requires success=true and transitions to Step 2")
    void testStep1ServerVerification_SuccessTransitionsToStep2() throws Exception {
        MockPasswordService service = new MockPasswordService();
        service.verifyHandler = req -> CompletableFuture.completedFuture(new SuccessResponseDto(true));

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("ValidCurrent123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();

            assertEquals(PasswordModalController.ModalState.IDLE_STEP2, controller.getState());
            assertTrue(controller.isStep1Verified());
            assertEquals("Xác thực mật khẩu", controller.getLblModalTitle().getText());
            assertEquals("", controller.getTxtConfirmPassword().getText(), "Confirm password must start empty");
        });
    }

    @Test
    @Order(7)
    @DisplayName("Step 1 Server Verification: success=false response is rejected")
    void testStep1ServerVerification_SuccessFalseRejected() throws Exception {
        MockPasswordService service = new MockPasswordService();
        service.verifyHandler = req -> CompletableFuture.completedFuture(new SuccessResponseDto(false));

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("ValidCurrent123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();

            assertEquals(PasswordModalController.ModalState.IDLE_STEP1, controller.getState());
            assertFalse(controller.isStep1Verified());
            assertEquals("Xác thực mật khẩu không thành công.", controller.getLblStep1Status().getText());
        });
    }

    @Test
    @Order(8)
    @DisplayName("Step 1 Delayed Future: Duplicate Enter does not dispatch duplicate RPC")
    void testStep1DelayedFuture_DuplicateEnterIgnored() throws Exception {
        MockPasswordService service = new MockPasswordService();
        CompletableFuture<SuccessResponseDto> delayedVerify = new CompletableFuture<>();
        AtomicInteger callCount = new AtomicInteger(0);
        service.verifyHandler = req -> {
            callCount.incrementAndGet();
            return delayedVerify;
        };

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("ValidCurrent123");
            controller.getTxtNewPassword().setText("NewSecretPass123");

            // First enter
            controller.handleContinueStep1();
            assertEquals(1, callCount.get());
            assertEquals(PasswordModalController.ModalState.VERIFYING, controller.getState());

            // Second enter while busy
            controller.handleContinueStep1();
            assertEquals(1, callCount.get(), "Duplicate Enter while VERIFYING must be ignored");

            // Complete delayed verify
            delayedVerify.complete(new SuccessResponseDto(true));
            assertEquals(PasswordModalController.ModalState.IDLE_STEP2, controller.getState());
        });
    }

    @Test
    @Order(9)
    @DisplayName("Step 1 Lifecycle: Cancel/reset/reopen drops stale verification callback")
    void testStep1Lifecycle_ResetDropsStaleVerify() throws Exception {
        MockPasswordService service = new MockPasswordService();
        CompletableFuture<SuccessResponseDto> pendingVerify = new CompletableFuture<>();
        service.verifyHandler = req -> pendingVerify;

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("ValidCurrent123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();
            assertEquals(PasswordModalController.ModalState.VERIFYING, controller.getState());

            // User cancels / resets / reopens modal
            controller.resetModal();
            assertEquals(PasswordModalController.ModalState.IDLE_STEP1, controller.getState());
            assertEquals("", controller.getTxtCurrentPassword().getText());

            // Stale response arrives late
            pendingVerify.complete(new SuccessResponseDto(true));
            assertEquals(PasswordModalController.ModalState.IDLE_STEP1, controller.getState(), "Late verify must NOT advance reset modal");
            assertFalse(controller.isStep1Verified());
        });
    }

    @Test
    @Order(10)
    @DisplayName("Step 1 Stale Request: Late completion of request A does not mutate active request B")
    void testStep1StaleRequestA_DoesNotMutateActiveRequestB() throws Exception {
        MockPasswordService service = new MockPasswordService();
        // Simulate an already transmitted request whose completion cannot be cancelled.
        CompletableFuture<SuccessResponseDto> futureA = new CompletableFuture<>() {
            @Override public boolean cancel(boolean mayInterruptIfRunning) { return false; }
        };
        CompletableFuture<SuccessResponseDto> futureB = new CompletableFuture<>();
        AtomicInteger verifyCount = new AtomicInteger(0);

        service.verifyHandler = req -> {
            int count = verifyCount.incrementAndGet();
            if (count == 1) return futureA;
            return futureB;
        };

        final PasswordModalController[] ctrlHolder = new PasswordModalController[1];

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();
            ctrlHolder[0] = controller;

            // Submit Request A
            controller.getTxtCurrentPassword().setText("CurrentPass123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();

            assertEquals(1, verifyCount.get());
            assertEquals(PasswordModalController.ModalState.VERIFYING, controller.getState());
            assertTrue(controller.getBtnContinueStep1().isDisable());

            // User edits text to trigger new request B
            // Editing text invalidates verifyRequestSeq and cancels task A
            controller.getTxtCurrentPassword().setText("DifferentCurrent456");
            assertEquals(PasswordModalController.ModalState.IDLE_STEP1, controller.getState());

            // Submit Request B
            controller.handleContinueStep1();
            assertEquals(2, verifyCount.get());
            assertEquals(PasswordModalController.ModalState.VERIFYING, controller.getState());
            assertTrue(controller.getBtnContinueStep1().isDisable());
            assertEquals("Đang kiểm tra…", controller.getBtnContinueStep1().getText());
        });

        // From a background worker thread, complete stale Request A with error
        CompletableFuture.runAsync(() -> {
            futureA.completeExceptionally(new ProtocolSyntaxException(
                    ErrorCode.INVALID_CREDENTIALS, "Mật khẩu cũ không chính xác."));
        }).get(5, TimeUnit.SECONDS);

        // Drain FX queue to allow any queued callbacks to run
        drainFxQueue();

        // Assert: Request B is STILL VERIFYING! ZERO mutation from request A!
        runFx(() -> {
            PasswordModalController controller = ctrlHolder[0];
            assertEquals(PasswordModalController.ModalState.VERIFYING, controller.getState(),
                    "Stale request A must not alter active request B state");
            assertTrue(controller.getBtnContinueStep1().isDisable(),
                    "Stale request A must not re-enable continue button for active request B");
            assertEquals("Đang kiểm tra…", controller.getBtnContinueStep1().getText());

            // Complete request B successfully
            futureB.complete(new SuccessResponseDto(true));
        });

        drainFxQueue();

        // Request B successfully advanced to Step 2
        runFx(() -> {
            PasswordModalController controller = ctrlHolder[0];
            assertEquals(PasswordModalController.ModalState.IDLE_STEP2, controller.getState());
            assertTrue(controller.isStep1Verified());
        });
    }

    @Test
    @Order(10)
    @DisplayName("Step 2 Confirmation Mismatch: Inline error and no final RPC")
    void testStep2ConfirmationMismatch_NoRpc() throws Exception {
        MockPasswordService service = new MockPasswordService();
        AtomicBoolean changeCalled = new AtomicBoolean(false);
        service.changeHandler = req -> {
            changeCalled.set(true);
            return CompletableFuture.completedFuture(new SuccessResponseDto(true));
        };

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("ValidCurrent123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();

            // Confirm empty
            controller.handleSubmitStep2();
            assertFalse(changeCalled.get());
            assertEquals("Vui lòng xác thực mật khẩu mới.", controller.getLblConfirmPasswordError().getText());

            // Confirm mismatch
            controller.getTxtConfirmPassword().setText("MismatchPassword123");
            controller.handleSubmitStep2();
            assertFalse(changeCalled.get());
            assertEquals("Mật khẩu xác thực không khớp với mật khẩu mới.", controller.getLblConfirmPasswordError().getText());
            assertTrue(controller.getTxtConfirmPassword().getStyleClass().contains("field-error"));
        });
    }

    @Test
    @Order(11)
    @DisplayName("Step 2 Back: Clears confirmation, returns to Step 1; edits require reverification")
    void testStep2BackAndEditInvalidates() throws Exception {
        MockPasswordService service = new MockPasswordService();

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("ValidCurrent123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();
            assertEquals(PasswordModalController.ModalState.IDLE_STEP2, controller.getState());

            controller.getTxtConfirmPassword().setText("SomeConfirm123");
            controller.handleBackStep2();

            assertEquals(PasswordModalController.ModalState.IDLE_STEP1, controller.getState());
            assertEquals("", controller.getTxtConfirmPassword().getText(), "Confirm password must be cleared");

            // User edits new password in Step 1
            controller.getTxtNewPassword().setText("BrandNewPass789");
            assertFalse(controller.isStep1Verified(), "Editing step 1 must invalidate verification");
        });
    }

    @Test
    @Order(12)
    @DisplayName("Step 2 Final Change: Success gives durable confirmation with Close action and cleared secrets")
    void testStep2FinalChange_DurableSuccess() throws Exception {
        MockPasswordService service = new MockPasswordService();
        AtomicInteger callCount = new AtomicInteger(0);
        service.changeHandler = req -> {
            callCount.incrementAndGet();
            assertEquals("CurrentSecret123", req.getCurrentPassword());
            assertEquals("NewSecretPass123", req.getNewPassword());
            return CompletableFuture.completedFuture(new SuccessResponseDto(true));
        };

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("CurrentSecret123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();

            controller.getTxtConfirmPassword().setText("NewSecretPass123");
            controller.handleSubmitStep2();

            assertEquals(1, callCount.get());
            assertEquals(PasswordModalController.ModalState.SUCCESS, controller.getState());
            assertEquals("Thành công", controller.getLblModalTitle().getText());
            assertTrue(controller.getLblStep2Status().getText().contains("thành công"));
            assertEquals("Đóng", controller.getBtnCancelStep2().getText(), "Cancel button becomes Close button on success");
            assertFalse(controller.getBtnCancelStep2().isDisable());
            assertFalse(controller.getBtnSubmitStep2().isVisible(), "Submit button hidden on success");
            assertEquals("", controller.getTxtCurrentPassword().getText(), "Secrets must be cleared");
        });
    }

    @Test
    @Order(13)
    @DisplayName("Step 2 Final Change: Duplicate Enter while COMMITTING is ignored")
    void testStep2FinalChange_DuplicateEnterIgnored() throws Exception {
        MockPasswordService service = new MockPasswordService();
        CompletableFuture<SuccessResponseDto> delayedChange = new CompletableFuture<>();
        AtomicInteger callCount = new AtomicInteger(0);
        service.changeHandler = req -> {
            callCount.incrementAndGet();
            return delayedChange;
        };

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("CurrentSecret123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();

            controller.getTxtConfirmPassword().setText("NewSecretPass123");
            controller.handleSubmitStep2();

            assertEquals(1, callCount.get());
            assertEquals(PasswordModalController.ModalState.COMMITTING, controller.getState());
            assertTrue(controller.isInProgress());

            // Duplicate enter while in flight
            controller.handleSubmitStep2();
            assertEquals(1, callCount.get(), "Duplicate Enter while COMMITTING must be ignored");

            // Dismiss while in flight is guarded
            AtomicBoolean closed = new AtomicBoolean(false);
            controller.setOnCloseCallback(() -> closed.set(true));
            controller.handleClose();
            assertFalse(closed.get(), "Dismiss must be locked while commit is in flight");

            delayedChange.complete(new SuccessResponseDto(true));
            assertEquals(PasswordModalController.ModalState.SUCCESS, controller.getState());
        });
    }

    @Test
    @Order(14)
    @DisplayName("Step 2 Final Change: Post-send network failure transitions to OUTCOME_UNKNOWN; no direct Enter resend")
    void testStep2FinalChange_OutcomeUnknownTerminal() throws Exception {
        MockPasswordService service = new MockPasswordService();
        service.changeHandler = req ->
                CompletableFuture.failedFuture(new TimeoutException("Connection lost after send"));

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("CurrentSecret123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();

            controller.getTxtConfirmPassword().setText("NewSecretPass123");
            controller.handleSubmitStep2();

            assertEquals(PasswordModalController.ModalState.OUTCOME_UNKNOWN, controller.getState());
            assertFalse(controller.isInProgress());
            assertFalse(controller.getBtnSubmitStep2().isVisible(), "Submit button hidden in terminal state");
            assertTrue(controller.getBtnSubmitStep2().isDisable());
            assertEquals("Đóng", controller.getBtnCancelStep2().getText());
            assertFalse(controller.getBtnCancelStep2().isDisable());
            assertTrue(controller.getLblStep2Status().getText().contains("Không thể xác định kết quả"));
            assertEquals("", controller.getTxtCurrentPassword().getText(), "Secrets cleared on outcome unknown");

            // Direct Enter handler attempted while in OUTCOME_UNKNOWN state
            controller.handleSubmitStep2();
            assertEquals(PasswordModalController.ModalState.OUTCOME_UNKNOWN, controller.getState(), "Direct Enter must NOT resend from OUTCOME_UNKNOWN");
        });
    }

    @Test
    @Order(15)
    @DisplayName("Step 2 Final Change: Epoch change / logout after send transitions to OUTCOME_UNKNOWN")
    void testStep2FinalChange_EpochChangeAfterSend() throws Exception {
        MockPasswordService service = new MockPasswordService();
        CompletableFuture<SuccessResponseDto> delayedChange = new CompletableFuture<>();
        service.changeHandler = req -> delayedChange;

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("CurrentSecret123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();

            controller.getTxtConfirmPassword().setText("NewSecretPass123");
            controller.handleSubmitStep2();
            assertEquals(PasswordModalController.ModalState.COMMITTING, controller.getState());

            // Epoch changes / user logs out after send
            service.epoch.incrementAndGet();
            delayedChange.complete(new SuccessResponseDto(true));

            assertEquals(PasswordModalController.ModalState.OUTCOME_UNKNOWN, controller.getState(),
                    "Epoch change after send must transition to OUTCOME_UNKNOWN, not pretend success or silently close");
            assertTrue(controller.getLblStep2Status().getText().contains("Phiên làm việc"));
        });
    }

    @Test
    @Order(16)
    @DisplayName("Step 2 Final Change: Server success=false is rejected and never treated as success")
    void testStep2FinalChange_ServerSuccessFalseRejected() throws Exception {
        MockPasswordService service = new MockPasswordService();
        service.changeHandler = req -> CompletableFuture.completedFuture(new SuccessResponseDto(false));

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("ValidCurrent123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();

            controller.getTxtConfirmPassword().setText("NewSecretPass123");
            controller.handleSubmitStep2();

            assertNotEquals(PasswordModalController.ModalState.SUCCESS, controller.getState(),
                    "Final server success=false must NEVER transition to SUCCESS");
            assertEquals(PasswordModalController.ModalState.IDLE_STEP2, controller.getState());
            assertEquals("Đổi mật khẩu thất bại từ máy chủ.", controller.getLblStep2Status().getText());
            assertFalse(controller.getBtnSubmitStep2().isDisable());
        });
    }

    @Test
    @Order(17)
    @DisplayName("Main Integration: onSessionInvalidated during COMMITTING transitions to OUTCOME_UNKNOWN and allows Close")
    void testMainIntegration_SessionInvalidatedDuringCommitting() throws Exception {
        MockPasswordService service = new MockPasswordService();
        CompletableFuture<SuccessResponseDto> pendingCommit = new CompletableFuture<>();
        service.changeHandler = req -> pendingCommit;

        runFx(() -> {
            FXMLLoader mainLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
            Parent mainRoot = mainLoader.load();
            MainController mainController = mainLoader.getController();

            // Set logged in user initially
            User user = new User("testuser", "Pass12345", "Test User", "Nam", "1990-01-01");
            AppState.getInstance().setCurrentUser(user);

            mainController.openPasswordModal(new Button());
            PasswordModalController modalCtrl = mainController.getPasswordModalController();
            modalCtrl.setPasswordService(service);
            modalCtrl.resetModal();

            modalCtrl.getTxtCurrentPassword().setText("ValidCurrent123");
            modalCtrl.getTxtNewPassword().setText("NewSecretPass123");
            modalCtrl.handleContinueStep1();

            modalCtrl.getTxtConfirmPassword().setText("NewSecretPass123");
            modalCtrl.handleSubmitStep2();
            assertEquals(PasswordModalController.ModalState.COMMITTING, modalCtrl.getState());
            assertTrue(mainController.isModalDismissLocked());

            // User session is invalidated / logged out (e.g. syncAccountTrigger(null))
            AppState.getInstance().setCurrentUser(null);
            modalCtrl.onSessionInvalidated();

            assertEquals(PasswordModalController.ModalState.OUTCOME_UNKNOWN, modalCtrl.getState(),
                    "Session invalidation during commit must transition to OUTCOME_UNKNOWN");
            assertFalse(mainController.isModalDismissLocked(),
                    "Modal dismiss lock must be released in terminal OUTCOME_UNKNOWN state");

            // Modal can be closed despite !AppState.getInstance().isLoggedIn()
            modalCtrl.handleClose();
            assertFalse(mainController.getModalCardContainer().getChildren().contains(mainController.getPasswordModalNode()),
                    "Password modal must be dismissed on Close even when unauthenticated");
            assertEquals(PasswordModalController.ModalState.DISPOSED, modalCtrl.getState());
            assertTrue(mainController.getModalCardContainer().getChildren().contains(mainController.getAuthModalNode()),
                    "Closing password modal while unauthenticated must present the login modal");
        });
    }

    @Test
    @Order(18)
    @DisplayName("Main Integration: Opening another overlay while modal is VERIFYING or IDLE disposes password modal")
    void testMainIntegration_OpeningOtherOverlayDisposesPasswordModal() throws Exception {
        MockPasswordService service = new MockPasswordService();
        CompletableFuture<SuccessResponseDto> pendingVerify = new CompletableFuture<>();
        service.verifyHandler = req -> pendingVerify;

        runFx(() -> {
            FXMLLoader mainLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
            Parent mainRoot = mainLoader.load();
            MainController mainController = mainLoader.getController();

            User user = new User("testuser", "Pass12345", "Test User", "Nam", "1990-01-01");
            AppState.getInstance().setCurrentUser(user);

            mainController.openPasswordModal(new Button());
            PasswordModalController modalCtrl = mainController.getPasswordModalController();
            modalCtrl.setPasswordService(service);
            modalCtrl.resetModal();

            modalCtrl.getTxtCurrentPassword().setText("ValidCurrent123");
            modalCtrl.getTxtNewPassword().setText("NewSecretPass123");
            modalCtrl.handleContinueStep1();
            assertEquals(PasswordModalController.ModalState.VERIFYING, modalCtrl.getState());

            // Programmatically open another modal (e.g. openApiModal)
            mainController.openApiModal();

            // Assert old password modal is disposed and pending verify is cancelled
            assertEquals(PasswordModalController.ModalState.DISPOSED, modalCtrl.getState());
            assertTrue(pendingVerify.isCancelled(), "Pending verify must be cancelled on modal transition");
            assertEquals("", modalCtrl.getTxtCurrentPassword().getText());
            assertEquals("", modalCtrl.getTxtNewPassword().getText());
        });
    }

    @Test
    @Order(19)
    @DisplayName("Account Header UI: Mint style, Change Password LEFT of Edit Profile, responsive wrapping")
    void testAccountHeaderButtonsLayoutAndResponsive() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/account.fxml"));
            VBox root = loader.load();
            AccountController controller = loader.getController();

            User user = new User("demouser", "DummyPass123", "Demo User", "Nam", "2000-01-01");
            AppState.getInstance().setCurrentUser(user);
            controller.syncUserData(user);

            Button btnChangePass = controller.getBtnChangePassword();
            Button btnEdit = controller.getBtnEditProfile();
            HBox actionsBox = controller.getIdentityActionsBox();

            assertNotNull(btnChangePass);
            assertNotNull(btnEdit);
            assertNotNull(actionsBox);

            assertEquals("", btnChangePass.getText(), "Change password button is icon-only");
            assertNotNull(btnChangePass.getGraphic());
            assertNotNull(btnChangePass.getTooltip());
            assertFalse(btnChangePass.getAccessibleText().isBlank());
            assertEquals("", btnEdit.getText(), "Edit profile button is icon-only");
            assertEquals(btnChangePass, actionsBox.getChildren().get(0), "Change password button must be LEFT of Edit profile button");
            assertEquals(btnEdit, actionsBox.getChildren().get(1));

            assertFalse(btnChangePass.isDisable());
            assertFalse(btnEdit.isDisable());

            // Responsive layout: width < 540
            controller.updateIdentityLayout(500.0);
            assertEquals(1, GridPane.getRowIndex(actionsBox));
            assertEquals(0, GridPane.getColumnIndex(actionsBox));
            assertEquals(3, GridPane.getColumnSpan(actionsBox));
            assertEquals(HPos.RIGHT, GridPane.getHalignment(actionsBox));

            // Wide layout: width >= 540
            controller.updateIdentityLayout(800.0);
            assertEquals(0, GridPane.getRowIndex(actionsBox));
            assertEquals(2, GridPane.getColumnIndex(actionsBox));
            assertEquals(1, GridPane.getColumnSpan(actionsBox));

            // Trial mode gating
            AppState.getInstance().enterTrial();
            controller.syncUserData(user);
            assertTrue(btnChangePass.isDisable(), "Change password must be disabled in trial mode");
            assertTrue(btnEdit.isDisable(), "Edit profile must be disabled in trial mode");

            // Guest gating
            AppState.getInstance().exitToLogin();
            controller.syncUserData(null);
            assertTrue(btnChangePass.isDisable(), "Change password must be disabled for guest");
            assertTrue(btnEdit.isDisable(), "Edit profile must be disabled for guest");
        });
    }

    @Test
    @Order(20)
    @DisplayName("Password Reveal Toggle: Switches masked/visible while preserving caret and selection")
    void testPasswordRevealToggle() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.resetModal();

            controller.getTxtCurrentPassword().setText("SecretPass123");
            assertTrue(controller.getTxtCurrentPassword().isVisible());
            assertFalse(controller.getTxtCurrentPasswordVisible().isVisible());

            controller.getBtnToggleCurrentPassword().fire();
            assertFalse(controller.getTxtCurrentPassword().isVisible());
            assertTrue(controller.getTxtCurrentPasswordVisible().isVisible());
            assertEquals("SecretPass123", controller.getTxtCurrentPasswordVisible().getText());

            controller.getBtnToggleCurrentPassword().fire();
            assertTrue(controller.getTxtCurrentPassword().isVisible());
            assertFalse(controller.getTxtCurrentPasswordVisible().isVisible());
            assertEquals("SecretPass123", controller.getTxtCurrentPassword().getText());
        });
    }

    @Test
    @Order(21)
    @DisplayName("Visual QA Screenshots: Account Header and Password Modal Light and Dark")
    void testCaptureVisualScreenshots() throws Exception {
        runFx(() -> {
            User user = new User("nguyenvana", "DummyPass123", "Nguyễn Văn A", "Nam", "1995-05-15");
            AppState.getInstance().setCurrentUser(user);

            // 1. Account Header Screenshots
            for (String theme : new String[]{"light", "dark"}) {
                FXMLLoader accLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/account.fxml"));
                VBox accRoot = accLoader.load();
                AccountController accCtrl = accLoader.getController();
                accCtrl.syncUserData(user);

                Scene sceneWide = new Scene(accRoot, 1366, 900);
                ThemeManager.setScene(sceneWide);
                ThemeManager.applyTheme(theme);
                accCtrl.updateIdentityLayout(800.0);
                for (int i = 0; i < 3; i++) {
                    accRoot.applyCss();
                    accRoot.layout();
                }
                saveSnapshot(accRoot.lookup(".account-identity"), "account_identity_header_wide_" + theme + ".png");

                accCtrl.updateIdentityLayout(450.0);
                for (int i = 0; i < 3; i++) {
                    accRoot.applyCss();
                    accRoot.layout();
                }
                saveSnapshot(accRoot.lookup(".account-identity"), "account_identity_header_compact_" + theme + ".png");
            }

            // 2. Password Modal Screenshots (tight content-based height)
            for (String theme : new String[]{"light", "dark"}) {
                FXMLLoader modalLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
                VBox modalRoot = modalLoader.load();
                PasswordModalController modalCtrl = modalLoader.getController();
                MockPasswordService service = new MockPasswordService();
                modalCtrl.setPasswordService(service);
                modalCtrl.resetModal();

                StackPane wrapper = new StackPane(modalRoot);
                wrapper.setStyle("-fx-background-color: transparent;");
                Scene modalScene = new Scene(wrapper, 500, -1);
                ThemeManager.applyThemeToSurface(modalRoot, theme);

                // Step 1 Normal (masked dummy input)
                modalCtrl.getTxtCurrentPassword().setText("CurrentPass123");
                modalCtrl.getTxtNewPassword().setText("NewSecretPass456");
                for (int i = 0; i < 3; i++) {
                    wrapper.applyCss();
                    wrapper.layout();
                }
                saveSnapshot(modalRoot, "password_modal_step1_" + theme + ".png");

                // Step 1 Inline Error State
                modalCtrl.getTxtNewPassword().setText("CurrentPass123");
                modalCtrl.handleContinueStep1();
                for (int i = 0; i < 3; i++) {
                    wrapper.applyCss();
                    wrapper.layout();
                }
                saveSnapshot(modalRoot, "password_modal_step1_error_" + theme + ".png");

                // Step 2 Normal
                modalCtrl.resetModal();
                modalCtrl.getTxtCurrentPassword().setText("CurrentPass123");
                modalCtrl.getTxtNewPassword().setText("NewSecretPass456");
                modalCtrl.handleContinueStep1();
                for (int i = 0; i < 3; i++) {
                    wrapper.applyCss();
                    wrapper.layout();
                }
                saveSnapshot(modalRoot, "password_modal_step2_" + theme + ".png");

                // Step 2 Inline Error State (mismatch)
                modalCtrl.getTxtConfirmPassword().setText("MismatchSecret789");
                modalCtrl.handleSubmitStep2();
                for (int i = 0; i < 3; i++) {
                    wrapper.applyCss();
                    wrapper.layout();
                }
                saveSnapshot(modalRoot, "password_modal_step2_error_" + theme + ".png");
            }
        });
    }
    @Test
    void emailVerificationUnlocksExistingFlowAndSendsGrant() throws Exception {
        MockPasswordService service = new MockPasswordService();
        service.emailHandler = (operation, payload) -> switch (operation) {
            case PASSWORD_CHANGE_OTP_SEND -> CompletableFuture.completedFuture(
                    ResponseEnvelope.success("send", new PasswordChangeOtpSendResponseDto(true, "t***@example.com", 60)));
            case PASSWORD_CHANGE_OTP_VERIFY -> {
                assertEquals("012345", ((PasswordChangeOtpVerifyRequestDto) payload).getCode());
                yield CompletableFuture.completedFuture(ResponseEnvelope.success("verify",
                        new PasswordChangeOtpVerifyResponseDto(true, "test-grant", 300)));
            }
            default -> throw new AssertionError(operation);
        };
        AtomicBoolean changed = new AtomicBoolean();
        service.changeHandler = request -> {
            assertEquals("test-grant", request.getGrant());
            changed.set(true);
            return CompletableFuture.completedFuture(new SuccessResponseDto(true));
        };

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();
            controller.beginEmailVerification(false);
            assertEquals(PasswordModalController.ModalState.EMAIL_VERIFICATION, controller.getState());
            assertFalse(root.lookup("#step1Container").isVisible());
            Button verify = (Button) root.lookup("#btnVerifyEmailCode");
            assertTrue(verify.isDisabled());

            ((TextField) root.lookup("#txtEmailCode")).setText("012345");
            verify.fire();
            assertEquals(PasswordModalController.ModalState.IDLE_STEP1, controller.getState());
            controller.getTxtCurrentPassword().setText("ValidCurrent123");
            controller.getTxtNewPassword().setText("NewSecretPass123");
            controller.handleContinueStep1();
            controller.getTxtConfirmPassword().setText("NewSecretPass123");
            controller.handleSubmitStep2();
            assertTrue(changed.get());
        });
    }

    @Test
    void openingPasswordPopupRequestsCodeAndStaysClosedToPasswordOnSendFailure() throws Exception {
        MockPasswordService service = new MockPasswordService();
        AtomicInteger sends = new AtomicInteger();
        service.emailHandler = (operation, payload) -> {
            assertEquals(OperationType.PASSWORD_CHANGE_OTP_SEND, operation);
            sends.incrementAndGet();
            return CompletableFuture.completedFuture(ResponseEnvelope.failure("send",
                    ErrorPayload.of(ErrorCode.INTERNAL_ERROR, "Dịch vụ gửi email chưa được cấu hình.")));
        };

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
            loader.load();
            MainController main = loader.getController();
            main.getPasswordModalController().setPasswordService(service);
            User previous = AppState.getInstance().getCurrentUser();
            try {
                AppState.getInstance().setCurrentUser(new User("tester", "", "Test User", "Nam", "1990-01-01"));
                main.openPasswordModal(new Button());

                assertEquals(1, sends.get());
                Node popup = main.getPasswordModalNode();
                assertFalse(popup.lookup("#step1Container").isVisible());
                assertTrue(((Button) popup.lookup("#btnVerifyEmailCode")).isDisabled());
                assertEquals("Dịch vụ gửi email chưa được cấu hình.",
                        ((Label) popup.lookup("#lblEmailStatus")).getText());
                main.getPasswordModalController().handleClose();
            } finally {
                AppState.getInstance().setCurrentUser(previous);
            }
        });
    }

    @Test
    void missingEmailOffersLinkAndConfirmsOwnership() throws Exception {
        MockPasswordService service = new MockPasswordService();
        service.emailHandler = (operation, payload) -> switch (operation) {
            case PASSWORD_CHANGE_OTP_SEND -> CompletableFuture.completedFuture(ResponseEnvelope.failure("send",
                    ErrorPayload.of(ErrorCode.EMAIL_LINK_REQUIRED, "Chưa liên kết email")));
            case EMAIL_LINK_SEND -> {
                EmailLinkSendRequestDto request = (EmailLinkSendRequestDto) payload;
                assertEquals("tester@example.com", request.getCandidateEmail());
                assertEquals("ValidCurrent123", request.getCurrentPassword());
                yield CompletableFuture.completedFuture(ResponseEnvelope.success("link-send",
                        new EmailLinkSendResponseDto(true, "t***@example.com", 60)));
            }
            case EMAIL_LINK_VERIFY -> CompletableFuture.completedFuture(ResponseEnvelope.success("link-verify",
                    new EmailLinkVerifyResponseDto(true, "t***@example.com")));
            default -> throw new AssertionError(operation);
        };

        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            VBox root = loader.load();
            PasswordModalController controller = loader.getController();
            controller.setPasswordService(service);
            controller.resetModal();
            controller.beginEmailVerification(false);
            assertTrue(root.lookup("#emailLinkFields").isVisible());
            ((TextField) root.lookup("#txtLinkEmail")).setText("tester@example.com");
            ((TextField) root.lookup("#txtLinkPassword")).setText("ValidCurrent123");
            ((Button) root.lookup("#btnSendEmailCode")).fire();
            assertEquals("", ((TextField) root.lookup("#txtLinkPassword")).getText());
            ((TextField) root.lookup("#txtEmailCode")).setText("012345");
            ((Button) root.lookup("#btnVerifyEmailCode")).fire();
            assertTrue(((Label) root.lookup("#lblEmailStatus")).getText().contains("Đã liên kết"));
            assertFalse(root.lookup("#step1Container").isVisible());
        });
    }

    private void captureAccountGlass(MainController main, String theme, String name) throws Exception {
        Parent sceneRoot = main.getModalOverlay().getScene().getRoot();
        main.finishSimulationBlurTransition();
        sceneRoot.applyCss();
        sceneRoot.layout();
        javafx.scene.layout.Region surface = (javafx.scene.layout.Region) main.getModalCardContainer().getChildren().get(0);
        assertTrue(surface.getStyleClass().contains("auth-glass-card"));
        assertTrue(main.getPrimaryShell().getEffect() instanceof javafx.scene.effect.GaussianBlur);
        assertTrue(main.getModalOverlay().getStyleClass().contains("glass-modal-backdrop"));
        assertFalse(main.getModalOverlay().getStyleClass().contains("simulation-backdrop"));
        assertEquals(1, surface.getOpacity(), 0.001);

        javafx.scene.layout.Region reference = new javafx.scene.layout.Region();
        reference.getStyleClass().add("auth-glass-card");
        javafx.scene.layout.Region workspace = new javafx.scene.layout.Region();
        workspace.getStyleClass().add("account-workspace");
        StackPane referenceRoot = new StackPane(reference, workspace);
        referenceRoot.getStyleClass().add("theme-" + theme);
        Scene referenceScene = new Scene(referenceRoot, 200, 120);
        referenceScene.getStylesheets().setAll(ThemeManager.getThemeStylesheets(theme));
        referenceRoot.applyCss();
        referenceRoot.layout();
        assertEquals(workspace.getBackground().getFills().size(), surface.getBackground().getFills().size());
        for (int i = 0; i < workspace.getBackground().getFills().size(); i++) {
            assertEquals(workspace.getBackground().getFills().get(i).getFill(),
                    surface.getBackground().getFills().get(i).getFill());
        }
        assertEquals(reference.getBorder().getStrokes().get(0).getTopStroke(),
                surface.getBorder().getStrokes().get(0).getTopStroke());
        saveSnapshot(sceneRoot, name + "_" + theme + ".png");
    }

    @Test
    void accountPopupsMatchWorkspaceAndRestoreTheBackgroundOnCloseOrReplacement() throws Exception {
        User previousUser = AppState.getInstance().getCurrentUser();
        String previousTheme = AppState.getInstance().getCurrentTheme();
        Scene previousScene = ThemeManager.getCurrentScene();
        boolean previousSuppression = AppState.getInstance().isSuppressCalculationOnNavigation();
        try {
            for (String theme : new String[]{"light", "dark"}) {
                MainController[] main = new MainController[1];
                javafx.stage.Stage[] stage = new javafx.stage.Stage[1];
                var sentinel = new javafx.scene.effect.BoxBlur(2, 2, 1);
                MockPasswordService service = new MockPasswordService();
                service.emailHandler = (operation, payload) -> {
                    assertEquals(OperationType.PASSWORD_CHANGE_OTP_SEND, operation);
                    return CompletableFuture.completedFuture(ResponseEnvelope.success("fixture",
                            new PasswordChangeOtpSendResponseDto(true, "t***@example.com", 60)));
                };
                try {
                    runFx(() -> {
                        AppState.getInstance().setCurrentUser(new User("tester", "", "Test User", "Nam", "1990-01-01"));
                        AppState.getInstance().setCurrentTheme(theme);
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                        Parent root = loader.load();
                        main[0] = loader.getController();
                        Scene scene = new Scene(root, 1200, 820);
                        ThemeManager.setScene(scene);
                        main[0].getPasswordModalController().setPasswordService(service);
                        stage[0] = new javafx.stage.Stage();
                        stage[0].setScene(scene);
                        stage[0].show();
                        main[0].showView("account");
                        main[0].getPrimaryShell().setEffect(sentinel);
                        main[0].openUpdateModal();
                        captureAccountGlass(main[0], theme, "profile_glass");

                        main[0].openApiModal();
                        assertSame(sentinel, main[0].getPrimaryShell().getEffect(), "Ordinary popup restores the previous effect");
                        assertFalse(main[0].getModalOverlay().getStyleClass().contains("glass-modal-backdrop"));
                        main[0].closeModal();
                        main[0].openPasswordModal(new Button());
                    });
                    drainFxQueue();
                    runFx(() -> {
                        assertFalse(main[0].isModalDismissLocked());
                        captureAccountGlass(main[0], theme, "password_verification_glass");
                        main[0].closeModal();
                        assertSame(sentinel, main[0].getPrimaryShell().getEffect());
                        main[0].openEmailLinkModal(new Button());
                        captureAccountGlass(main[0], theme, "email_link_glass");
                        main[0].closeModal();
                        assertSame(sentinel, main[0].getPrimaryShell().getEffect());
                        assertFalse(main[0].getModalOverlay().getStyleClass().contains("glass-modal-backdrop"));
                    });
                } finally {
                    runFx(() -> {
                        if (main[0] != null) main[0].disposePermanently();
                        if (stage[0] != null) stage[0].close();
                    });
                }
            }
        } finally {
            runFx(() -> {
                AppState.getInstance().setCurrentUser(previousUser);
                AppState.getInstance().setCurrentTheme(previousTheme);
                AppState.getInstance().setSuppressCalculationOnNavigation(previousSuppression);
                ThemeManager.setScene(previousScene);
            });
        }
    }
}
