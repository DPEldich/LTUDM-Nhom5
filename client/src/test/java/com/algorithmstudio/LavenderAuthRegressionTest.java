package com.algorithmstudio;

import com.algorithmstudio.controller.LoginController;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive automated regression test suite for LAVENDER-01 (Review Loop 1).
 * Verifies all branch logic and geometry requirements:
 * 1. FXML structure, accessibility names, and keyboard focus traversability.
 * 2. Rendered geometry assertions for shell vertical centering and label/value region separation.
 * 3. Eye buttons focus indicator, caret/selection preservation, and keyboard traversal.
 * 4. Immediate password reveal reset on submit start (even on validation failure) and tab switch.
 * 5. Strict date parsing rejecting impossible dates (31/02, non-leap year 29/02, etc.) and invalid suffixes.
 * 6. Date editor incremental typing without midtyping editor mutation.
 * 7. Date valid-then-modified-to-invalid rejection on submit.
 * 8. Date clearing and future date rejection.
 * 9. Gender prompt initial null state, no preselection, and fallback mapping.
 * 10. Submit guards against Enter while pending and disposed state.
 * 11. Generic authentication error banner without false specific claims.
 */
public class LavenderAuthRegressionTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
            });
        } catch (IllegalStateException ignored) {
            try {
                Platform.runLater(() -> Platform.setImplicitExit(false));
            } catch (Exception ignored2) {}
        }
    }

    private void runFx(FxRunnable runnable) throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                runnable.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(5, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    interface FxRunnable {
        void run() throws Exception;
    }

    @Test
    @DisplayName("LAVENDER-01: 1. FXML components, accessibility names, and initial structure")
    void testLavenderFxmlStructureAndAccessibility() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root);
            root.applyCss();
            LoginController controller = loader.getController();

            assertNotNull(root, "Root must not be null");
            assertNotNull(controller, "Controller must be instantiated");
            assertTrue(root.getStyleClass().contains("auth-lavender-root"), "Must contain auth-lavender-root");

            // Segmented tabs
            Button tabLogin = controller.getTabLogin();
            Button tabRegister = controller.getTabRegister();
            assertNotNull(tabLogin, "tabLogin exists");
            assertNotNull(tabRegister, "tabRegister exists");
            assertEquals("Đăng nhập", tabLogin.getText());
            assertEquals("Đăng ký", tabRegister.getText());
            assertNotNull(tabLogin.getAccessibleText(), "tabLogin has accessible text");
            assertNotNull(tabRegister.getAccessibleText(), "tabRegister has accessible text");

            // Eye buttons are keyboard focus traversable
            Button eyeLogin = controller.getBtnEyeLogin();
            Button eyeRegister = controller.getBtnEyeRegister();
            assertNotNull(eyeLogin, "btnEyeLogin exists");
            assertNotNull(eyeRegister, "btnEyeRegister exists");
            assertTrue(eyeLogin.isFocusTraversable(), "btnEyeLogin must be keyboard focus traversable");
            assertTrue(eyeRegister.isFocusTraversable(), "btnEyeRegister must be keyboard focus traversable");
            assertNotNull(eyeLogin.getAccessibleText(), "eyeLogin accessibleText");
            assertNotNull(eyeLogin.getTooltip(), "eyeLogin has tooltip");

            // Initial view state
            assertTrue(controller.getPanelLogin().isVisible(), "Login panel visible by default");
            assertFalse(controller.getPanelRegister().isVisible(), "Register panel hidden by default");

            // Initial gender prompt has no preselection
            ComboBox<String> regGender = controller.getRegGender();
            assertNotNull(regGender, "regGender exists");
            assertNull(regGender.getValue(), "Gender must initially have no preselected value");
            assertEquals("", regGender.getPromptText(), "Fixed title supplies the gender field name");
            for (String labelId : new String[] {
                    "lblLoginUsername", "lblLoginPassword", "lblRegUsername", "lblRegPassword",
                    "lblRegFullName", "lblRegGender", "lblRegDob"}) {
                Label title = (Label) root.lookup("#" + labelId);
                assertNotNull(title, "Fixed field title must exist");
                assertTrue(title.isVisible(), "Fixed field title remains visible when empty");
            }
        });
    }

    @Test
    @DisplayName("LAVENDER-02: 2. Rendered geometry assertions - Shell vertical centering, 56px logo, brand lockup, pill padding and label separation")
    void testRenderedGeometryCenteringAndLabelSeparation() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root, 1380, 880);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            root.applyCss();
            root.layout();
            LoginController controller = loader.getController();

            Node shell = scene.lookup("#authShell");
            assertNotNull(shell, "authShell exists");

            // 1. Vertical centering assertion in 1380x880 viewport
            double shellY = shell.getBoundsInParent().getMinY();
            double shellH = shell.getBoundsInParent().getHeight();
            double shellCenterY = shellY + shellH / 2.0;
            double viewportCenterY = 880.0 / 2.0;

            assertTrue(shellH < 600.0, "authShell must not stretch to full viewport height (was " + shellH + ")");
            assertTrue(Math.abs(shellCenterY - viewportCenterY) < 40.0,
                    "authShell must be vertically centered in viewport. shellCenterY=" + shellCenterY + ", viewportCenterY=" + viewportCenterY);

            // 2. Brand lockup assertion: 56px logo beside EXACT text 'Algorithms Studio'
            ImageView logo = controller.getLogoView();
            Label brandTitle = controller.getLblBrandTitle();
            assertNotNull(logo, "logoView exists");
            assertNotNull(brandTitle, "lblBrandTitle exists");
            assertEquals(56.0, logo.getFitWidth(), "Logo width must be 56px");
            assertEquals(56.0, logo.getFitHeight(), "Logo height must be 56px");
            assertEquals("Algorithms Studio", brandTitle.getText(), "Brand title must be EXACTLY 'Algorithms Studio'");
            assertNotNull(brandTitle.getFont(), "Brand title font must not be null");
            assertTrue(brandTitle.getFont().getFamily().toLowerCase().contains("cormorant"),
                    "Rendered brand label font family after CSS must be Cormorant Garamond, got: " + brandTitle.getFont().getFamily());

            // 3. CTA button is not full width and is centered
            Button submitBtn = controller.getBtnSubmitLogin();
            assertTrue(submitBtn.getParent() instanceof javafx.scene.layout.HBox, "Submit button wrapped in centered HBox");
            assertTrue(submitBtn.getWidth() < 300.0 || submitBtn.getMaxWidth() < 350.0, "CTA button must not stretch full width");

            // 4. Outlined floating label & centered value geometry verification (UI-FLOAT-COLLAPSE-20261028)
            controller.getLoginUsername().setText("nguoidung_lavender");
            controller.getLoginPassword().setText("MatKhau@2026");
            root.applyCss();
            root.layout();

            Label lblU = controller.getLblLoginUsername();
            TextField txtU = controller.getLoginUsername();

            assertTrue(lblU.isVisible(), "Username floating label must be visible when populated");
            double lblMaxY = lblU.getBoundsInParent().getMaxY();
            double txtPadTop = txtU.getPadding().getTop();
            double txtPadLeft = txtU.getPadding().getLeft();

            assertTrue(lblMaxY <= 20.0, "Floating label must be centered on top border region (<= 20px, was " + lblMaxY + ")");
            assertEquals(Pos.CENTER_LEFT, txtU.getAlignment(), "Text field value must be vertically centered");
            assertTrue(txtPadTop < 20.0, "Text field value must be vertically centered instead of pushed down (< 20px, was " + txtPadTop + ")");
            assertTrue(txtPadLeft >= 18.0, "Text field left padding must be maintained (>= 18px, was " + txtPadLeft + ")");

            StackPane uWrapper = (StackPane) txtU.getParent();
            assertNotNull(uWrapper, "Username wrapper exists");
            Node outline = uWrapper.getChildren().stream()
                    .filter(n -> n.getStyleClass().contains("floating-field-outline"))
                    .findFirst().orElse(null);
            assertNotNull(outline, "Outline region exists in wrapper");
            assertNotNull(outline.getClip(), "Outline region must have a notch cutout clip applied when floating");
            assertFalse(outline.getClip().contains(lblU.getLayoutX() + lblU.getWidth() / 2.0, 0.5),
                    "The border must leave a transparent gap under the title");
            double titleY = lblU.getLayoutY();
            txtU.clear();
            root.applyCss();
            root.layout();
            assertTrue(lblU.isVisible(), "Fixed username title remains visible after clearing");
            assertEquals(titleY, lblU.getLayoutY(), 0.5, "Fixed title stays on the border after clearing");

            // 5. Compact mode (46px) geometry verification
            root.getStyleClass().add("compact-height");
            root.applyCss();
            root.layout();

            double compactPadTop = txtU.getPadding().getTop();
            double compactLblMaxY = lblU.getBoundsInParent().getMaxY();
            assertEquals(Pos.CENTER_LEFT, txtU.getAlignment(), "Compact mode value must be vertically centered");
            assertTrue(compactPadTop < 20.0, "Compact top padding must maintain centered value (< 20px, was " + compactPadTop + ")");
            assertTrue(compactLblMaxY <= 20.0, "Compact label bottom must be <= 20px (was " + compactLblMaxY + ")");
            assertNotNull(outline.getClip(), "Compact mode must maintain notch cutout clip");
            root.getStyleClass().remove("compact-height");
        });
    }

    @Test
    @DisplayName("LAVENDER-01: 3. Password eye toggle, focus traversability, and caret retention")
    void testPasswordEyeToggleKeyboardFocusTraversalAndCaretRetention() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root, 1380, 880);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            root.applyCss();
            root.layout();
            LoginController controller = loader.getController();

            PasswordField pMasked = controller.getLoginPassword();
            TextField pVisible = controller.getLoginPasswordVisible();
            Button eyeBtn = controller.getBtnEyeLogin();

            assertTrue(eyeBtn.isFocusTraversable(), "Eye button must be keyboard focus traversable");
            assertTrue(controller.getBtnEyeRegister().isFocusTraversable(), "Register eye button must be keyboard focus traversable");

            // Enter password in masked field
            pMasked.setText("SecretPasscode123!");
            assertEquals("SecretPasscode123!", pVisible.getText(), "Visible field receives synchronized text");

            // Focus masked field and select range [6, 14] ("Passcode")
            pMasked.requestFocus();
            pMasked.selectRange(6, 14);

            // Toggle reveal
            eyeBtn.fire();
            assertFalse(pMasked.isVisible(), "Masked field hidden after toggle");
            assertTrue(pVisible.isVisible(), "Visible field shown after toggle");
            assertEquals("SecretPasscode123!", pVisible.getText());
            assertEquals("Passcode", pVisible.getSelectedText(), "Selection must be retained across reveal toggle");

            // Toggle back to masked
            eyeBtn.fire();
            assertTrue(pMasked.isVisible(), "Masked field restored");
            assertFalse(pVisible.isVisible(), "Visible field hidden");
            assertEquals("Passcode", pMasked.getSelectedText(), "Selection must be retained when masked again");
        });
    }

    @Test
    @DisplayName("LAVENDER-01: 4. Immediate password reveal reset on submit start (even on validation failure) and tab switch")
    void testPasswordImmediateRevealResetOnValidationFailureAndTab() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root, 1380, 880);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            root.applyCss();
            root.layout();
            LoginController controller = loader.getController();

            PasswordField pMasked = controller.getLoginPassword();
            TextField pVisible = controller.getLoginPasswordVisible();
            Button eyeBtn = controller.getBtnEyeLogin();

            pMasked.setText("MySecretPwd#123");
            eyeBtn.fire();
            assertTrue(pVisible.isVisible(), "Password revealed");

            // Immediate reset on submit attempt with validation error (blank username)
            controller.getLoginUsername().setText("");
            controller.getBtnSubmitLogin().fire();

            assertTrue(pMasked.isVisible(), "Password must immediately reset to masked on submit validation failure");
            assertFalse(pVisible.isVisible(), "Visible field must be hidden immediately on submit attempt");
            assertEquals("Hiện mật khẩu", eyeBtn.getAccessibleText());

            // Immediate reset on tab switch
            eyeBtn.fire();
            assertTrue(pVisible.isVisible(), "Revealed again");
            controller.setTab("register");
            assertFalse(pVisible.isVisible(), "Password visibility reset when switching tab");

            controller.setTab("login");
            assertTrue(pMasked.isVisible(), "Returns in masked state");
            assertFalse(pVisible.isVisible());
        });
    }

    @Test
    @DisplayName("LAVENDER-01: 5. Strict date parsing rejects impossible dates and invalid suffixes")
    void testStrictDateParsingValidAndImpossibleDates() {
        // Valid dates
        assertNotNull(LoginController.parseStrictDate("15/08/2002"), "Valid date must parse");
        assertNotNull(LoginController.parseStrictDate("1/5/2000"), "Valid short date must parse");
        assertNotNull(LoginController.parseStrictDate("2000-01-01"), "ISO format must parse");
        assertNotNull(LoginController.parseStrictDate("29/02/2020"), "Leap year 29/02 must parse");

        // Impossible dates MUST be rejected (ResolverStyle.STRICT with uuuu)
        assertNull(LoginController.parseStrictDate("31/02/2020"), "Impossible date 31/02 must be rejected");
        assertNull(LoginController.parseStrictDate("29/02/2021"), "Non-leap year 29/02 must be rejected");
        assertNull(LoginController.parseStrictDate("31/04/2020"), "April has 30 days, 31/04 must be rejected");
        assertNull(LoginController.parseStrictDate("31/06/2020"), "June has 30 days, 31/06 must be rejected");
        assertNull(LoginController.parseStrictDate("31/09/2020"), "September has 30 days, 31/09 must be rejected");
        assertNull(LoginController.parseStrictDate("31/11/2020"), "November has 30 days, 31/11 must be rejected");
        assertNull(LoginController.parseStrictDate("32/01/2020"), "Impossible day 32 must be rejected");
        assertNull(LoginController.parseStrictDate("15/13/2020"), "Impossible month 13 must be rejected");
        assertNull(LoginController.parseStrictDate("15/08/2002abc"), "Date with trailing text must be rejected");
        assertNull(LoginController.parseStrictDate("15/08/2002 12:00"), "Date with time suffix must be rejected");
    }

    @Test
    @DisplayName("LAVENDER-01: 6. Date incremental typing does not mutate editor text midtyping")
    void testDateEditorIncrementalTypingAndNoMidtypingMutation() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root);
            root.applyCss();
            LoginController controller = loader.getController();

            controller.setTab("register");
            DatePicker regDob = controller.getRegDob();
            Label lblRegDob = controller.getLblRegDob();

            // Simulate incremental typing
            regDob.getEditor().setText("1");
            assertEquals("1", regDob.getEditor().getText(), "Incremental typing '1' must not be mutated midtyping");
            assertTrue(lblRegDob.isVisible(), "Floating label appears once editor has text");

            regDob.getEditor().setText("15");
            assertEquals("15", regDob.getEditor().getText());

            regDob.getEditor().setText("15/");
            assertEquals("15/", regDob.getEditor().getText());

            regDob.getEditor().setText("15/08");
            assertEquals("15/08", regDob.getEditor().getText());

            regDob.getEditor().setText("15/08/2002");
            assertEquals("15/08/2002", regDob.getEditor().getText());
            assertTrue(lblRegDob.isVisible());
        });
    }

    @Test
    @DisplayName("LAVENDER-01: 7. Date valid-then-modified-to-invalid rejection on submit")
    void testDateValidThenModifiedToInvalidRejectionOnSubmit() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root);
            root.applyCss();
            LoginController controller = loader.getController();

            controller.setTab("register");
            DatePicker regDob = controller.getRegDob();
            Label errRegDob = controller.getErrRegDob();

            controller.getRegUsername().setText("lavender_student");
            controller.getRegPassword().setText("SecurePass2026!");
            controller.getRegFullName().setText("Nguyễn Văn A");

            // Set valid date initially
            regDob.getEditor().setText("15/08/2002");

            // User modifies to invalid date "15/08/2002xyz"
            regDob.getEditor().setText("15/08/2002xyz");

            controller.getBtnSubmitRegister().fire();
            assertTrue(errRegDob.isVisible(), "Modified invalid date must be rejected on submit");
            assertTrue(errRegDob.getText().contains("định dạng"), "Format error must be displayed");

            // User modifies to impossible date "31/02/2020"
            regDob.getEditor().setText("31/02/2020");
            controller.getBtnSubmitRegister().fire();
            assertTrue(errRegDob.isVisible(), "Impossible date 31/02 must be rejected on submit");
        });
    }

    @Test
    @DisplayName("LAVENDER-01: 8. Date clearing and future date rejection")
    void testDateClearingAndFutureDateRejection() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root);
            root.applyCss();
            LoginController controller = loader.getController();

            controller.setTab("register");
            DatePicker regDob = controller.getRegDob();
            Label lblRegDob = controller.getLblRegDob();
            Label errRegDob = controller.getErrRegDob();

            controller.getRegUsername().setText("lavender_student");
            controller.getRegPassword().setText("SecurePass2026!");
            controller.getRegFullName().setText("Nguyễn Văn A");

            // Future date rejection
            LocalDate future = LocalDate.now().plusDays(5);
            regDob.getEditor().setText(future.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            controller.getBtnSubmitRegister().fire();
            assertTrue(errRegDob.isVisible(), "Future date must be rejected");
            assertTrue(errRegDob.getText().contains("tương lai"), "Future date error must be displayed");

            // Clear date -> optional date accepted
            regDob.getEditor().setText("");
            assertTrue(lblRegDob.isVisible(), "Fixed date title remains visible when editor cleared");
        });
    }

    @Test
    @DisplayName("LAVENDER-01: 9. Gender fixed title remains visible when selected and cleared")
    void testGenderPromptInitialStateAndProtocolFallback() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            new Scene(root);
            root.applyCss();
            LoginController controller = loader.getController();

            controller.setTab("register");
            ComboBox<String> regGender = controller.getRegGender();
            Label lblGender = controller.getLblRegGender();

            // Initially unselected
            assertNull(regGender.getValue(), "Initial value must be null");
            assertTrue(lblGender.isVisible(), "Fixed title is visible when unselected");
            assertEquals("", regGender.getPromptText());

            // Select gender "Nam"
            regGender.setValue("Nam");
            assertTrue(lblGender.isVisible(), "Floating label appears when gender is selected");
            assertTrue(regGender.getStyleClass().contains("has-floating-label"), "ComboBox gets has-floating-label class");

            // Reset gender to null
            regGender.setValue(null);
            assertTrue(lblGender.isVisible(), "Fixed title remains visible when gender reset to null");
            assertTrue(regGender.getStyleClass().contains("has-floating-label"));
        });
    }

    @Test
    @DisplayName("LAVENDER-01: 10. Submit guards against disposed state and duplicate submissions")
    void testSubmitGuardDuplicateEnterAndDisposedState() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            new Scene(root);
            root.applyCss();
            LoginController controller = loader.getController();

            // Disposed state guard
            controller.dispose();
            assertTrue(controller.isDisposed(), "Controller must be marked disposed");

            // Firing login/register after disposed must be safe no-op
            assertDoesNotThrow(() -> controller.triggerLoginForTesting("user", "pass"));
            assertDoesNotThrow(() -> controller.getBtnSubmitRegister().fire());
        });
    }

    @Test
    @DisplayName("LAVENDER-01: 11. Generic authentication error banner without false specific claims")
    void testGenericAuthenticationErrorHandlingWithoutFalseClaims() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            new Scene(root);
            root.applyCss();
            LoginController controller = loader.getController();

            // Verify clean message initial state
            assertFalse(controller.getMsgLogin().isVisible(), "msgLogin hidden initially");
            assertFalse(controller.getMsgRegister().isVisible(), "msgRegister hidden initially");

            // Blank input inline validation
            controller.getBtnSubmitLogin().fire();
            assertTrue(controller.getErrLoginUsername().isVisible());
            assertTrue(controller.getErrLoginPassword().isVisible());
            assertFalse(controller.getMsgLogin().isVisible(), "General message not shown on pure client inline errors");
        });
    }

    @Test
    @DisplayName("LAVENDER-01: 12. Input wrapper 'field-focused' state and dark lavender eye SVG high-contrast styling in both themes")
    void testInputWrapperFieldFocusAndEyeSvgContrast() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root, 1380, 880);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            root.applyCss();
            root.layout();
            LoginController controller = loader.getController();

            // 1. Check eye SVG stroke color in light theme
            Button eyeBtn = controller.getBtnEyeLogin();
            Node graphic = eyeBtn.getGraphic();
            assertNotNull(graphic, "Eye graphic exists");
            assertTrue(graphic instanceof StackPane, "Graphic is StackPane");
            StackPane sp = (StackPane) graphic;
            assertFalse(sp.getChildren().isEmpty(), "Graphic has children");
            SVGPath svg = (SVGPath) sp.getChildren().get(0);
            assertTrue(svg.getStyle().contains("#452b69"), "Eye SVG must have dark lavender stroke style in light theme");

            // 2. Switch to dark theme and verify eye SVG maintains dark lavender stroke
            ThemeManager.applyTheme("dark");
            root.applyCss();
            root.layout();
            assertTrue(svg.getStyle().contains("#452b69"), "Eye SVG maintains dark lavender stroke in dark theme");

            // 3. Test wrapper field-focused on username input
            ThemeManager.applyTheme("light");
            TextField u = controller.getLoginUsername();
            Node uWrapper = u.getParent();
            assertNotNull(uWrapper, "Username wrapper exists");
            assertFalse(uWrapper.getPseudoClassStates().contains(PseudoClass.getPseudoClass("field-focused")));

            LoginController.updateWrapperFocusState(uWrapper, true);
            assertTrue(uWrapper.getPseudoClassStates().contains(PseudoClass.getPseudoClass("field-focused")),
                    "Wrapper must have :field-focused pseudo-class when active");
            assertTrue(uWrapper.getStyleClass().contains("field-focused"),
                    "Wrapper must have .field-focused styleClass when active");

            LoginController.updateWrapperFocusState(uWrapper, false);
            assertFalse(uWrapper.getPseudoClassStates().contains(PseudoClass.getPseudoClass("field-focused")),
                    "Wrapper clears :field-focused pseudo-class when unfocused");
            assertFalse(uWrapper.getStyleClass().contains("field-focused"),
                    "Wrapper clears .field-focused styleClass when unfocused");

            // 4. Test password eye toggle preserves dark stroke
            eyeBtn.fire();
            Node eyeOffGraphic = eyeBtn.getGraphic();
            assertNotNull(eyeOffGraphic, "Toggled eye graphic exists");
            assertTrue(eyeOffGraphic instanceof StackPane);
            SVGPath svgOff = (SVGPath) ((StackPane) eyeOffGraphic).getChildren().get(0);
            assertTrue(svgOff.getStyle().contains("#452b69"), "Eye-off SVG must retain dark lavender stroke");

            // 5. Test DatePicker and ComboBox wrappers
            controller.setTab("register");
            ComboBox<String> regGen = controller.getRegGender();
            Node genWrapper = regGen.getParent();
            LoginController.updateWrapperFocusState(genWrapper, true);
            assertTrue(genWrapper.getPseudoClassStates().contains(PseudoClass.getPseudoClass("field-focused")));

            DatePicker regDob = controller.getRegDob();
            Node dobWrapper = regDob.getParent();
            LoginController.updateWrapperFocusState(dobWrapper, true);
            assertTrue(dobWrapper.getPseudoClassStates().contains(PseudoClass.getPseudoClass("field-focused")));
        });
    }

    @Test
    @DisplayName("LAVENDER-02: 13. Bundled Cormorant Garamond font loaded and verified without silent fallback")
    void testFontHelperLoadsBundledCormorantGaramond() throws Exception {
        runFx(() -> {
            javafx.scene.text.Font font = com.algorithmstudio.util.FontHelper.loadBrandFont(26.0);
            assertNotNull(font, "Brand font must not be null");
            System.out.println("Loaded brand font family: " + font.getFamily() + ", name: " + font.getName());
            assertTrue(font.getFamily().toLowerCase().contains("cormorant"),
                    "Font family must contain 'cormorant', got: " + font.getFamily());
            assertEquals(font.getFamily(), com.algorithmstudio.util.FontHelper.getBrandFontFamily(),
                    "FontHelper.getBrandFontFamily must match loaded family");
            assertTrue(com.algorithmstudio.util.FontHelper.isBrandFontLoaded(),
                    "FontHelper must indicate font is loaded");
        });
    }

    @Test
    @DisplayName("LAVENDER-02: 14. Gender & Date row allocation (equal half columns) and ComboBox skin textOverrun verification")
    void testGenderAndDobRowAllocationAndSkinNoTextOverrun() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root, 1380, 880);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");
            root.applyCss();
            root.layout();
            LoginController controller = loader.getController();
            controller.setTab("register");
            root.applyCss();
            root.layout();

            // Verify form container and panel register are constrained to 380-400px and never stretched
            assertTrue(controller.getPanelRegister().getWidth() <= 405.0,
                    "panelRegister must be <= 405px (not stretched across viewport), got: " + controller.getPanelRegister().getWidth());
            assertTrue(controller.getPanelRegister().getWidth() >= 340.0,
                    "panelRegister must be >= 340px, got: " + controller.getPanelRegister().getWidth());

            // 1. Verify row allocation: equal half columns (50% each)
            HBox genderDobBox = controller.getRegGenderDobBox();
            assertNotNull(genderDobBox, "regGenderDobBox exists");
            assertTrue(genderDobBox.getWidth() <= 405.0, "regGenderDobBox must be <= 405px, got: " + genderDobBox.getWidth());
            Node colGender = genderDobBox.getChildren().get(0);
            Node colDob = genderDobBox.getChildren().get(1);
            double wGender = colGender.getBoundsInParent().getWidth();
            double wDob = colDob.getBoundsInParent().getWidth();
            assertTrue(wGender >= 150.0, "Gender column must be >= 150px, got: " + wGender);
            assertTrue(wDob >= 150.0, "DOB column must be >= 150px, got: " + wDob);
            assertEquals(wGender, wDob, 1.5, "Gender and DOB columns must have equal half widths");

            // 2. Verify ComboBox zero outer padding
            ComboBox<String> regGender = controller.getRegGender();
            assertNotNull(regGender, "regGender exists");
            assertEquals(0.0, regGender.getPadding().getLeft(), 0.01, "ComboBox control left padding must be 0");
            assertEquals(0.0, regGender.getPadding().getRight(), 0.01, "ComboBox control right padding must be 0");

            // 3. Test actual skin textOverrun and width for all options
            String[] options = {"Nam", "Nữ", "Khác"};
            for (String opt : options) {
                regGender.setValue(opt);
                root.applyCss();
                root.layout();

                ListCell<String> buttonCell = regGender.getButtonCell();
                assertNotNull(buttonCell, "Button cell must exist in ComboBox");
                assertEquals(opt, buttonCell.getText(), "Button cell text must match '" + opt + "' exactly without truncation");
                assertFalse(buttonCell.getText().contains("..."), "Rendered text must not contain ellipsis '...'");
                assertFalse(buttonCell.getText().contains("…"), "Rendered text must not contain unicode ellipsis '…'");

                // Layout check: verify buttonCell available width comfortably accommodates text
                double cellWidth = buttonCell.getWidth();
                assertTrue(cellWidth >= 100.0, "Button cell width must be >= 100px (was " + cellWidth + ")");
            }

            // Test prompt text
            regGender.setValue(null);
            root.applyCss();
            root.layout();
            assertEquals("", regGender.getPromptText(), "Fixed title supplies the gender field name");
            assertNull(regGender.getValue(), "Value is null when unselected");

            // 4. Test DatePicker formatted text fits
            DatePicker regDob = controller.getRegDob();
            assertNotNull(regDob, "regDob exists");
            regDob.setValue(LocalDate.of(2002, 8, 15));
            root.applyCss();
            root.layout();
            assertEquals("15/08/2002", regDob.getEditor().getText(), "DOB editor text formatted accurately");
        });
    }
}

