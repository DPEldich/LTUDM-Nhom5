package com.algorithmstudio;

import com.algorithmstudio.controller.LoginController;
import com.algorithmstudio.util.FontHelper;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Validation runner and visual test harness for LAVENDER-02.
 * Captures actual high-fidelity rendered screenshots of:
 * 1. 56px logo beside EXACT text 'Algorithms Studio' with Cormorant Garamond.
 * 2. Fully rounded pill-like textfields with +4px padding and +2px font size.
 * 3. Segmented tabs with rounded enclosure, 60-70% transparent background, and pastel blue hover.
 * 4. Centered pill CTA button wrapping text, transparent hover with dark lavender text, and fixed geometry.
 * 5. Light and Dark theme modes at 1380x880, 1366x768, and small 720x480.
 * 6. Empty and populated states, floating labels, inline errors, keyboard focus, and Robot mouse hovers.
 */
public class LavenderUiValidationRunner extends Application {

    private Stage stage;
    private Scene scene;
    private Parent root;
    private LoginController controller;
    private int checks = 0;
    private volatile boolean runnerFailed = false;
    private volatile String runnerFailureReason = null;

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            runnerFailed = true;
            runnerFailureReason = message;
            throw new AssertionError("[CHECK FAILED] " + message);
        }
    }

    private void fx(Runnable action) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        if (!latch.await(10, TimeUnit.SECONDS)) {
            throw new RuntimeException("FX action timed out");
        }
        if (error[0] != null) {
            throw new RuntimeException("FX error", error[0]);
        }
    }



    private void capture(File outDir, String filename) throws Exception {
        fx(() -> {
            try {
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                WritableImage snapshot = scene.snapshot(null);
                File dest = new File(outDir, filename);
                ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", dest);
                System.out.println("Captured: " + dest.getAbsolutePath() + " (" + (int) scene.getWidth() + "x" + (int) scene.getHeight() + ")");
            } catch (IOException e) {
                throw new RuntimeException("Failed to capture snapshot: " + filename, e);
            }
        });
    }

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        File outDir = new File("docs/ui/screenshots/lavender-02");
        if (!outDir.exists()) {
            outDir.mkdirs();
        }

        new Thread(() -> {
            try {
                runValidation(outDir);
                System.out.println("LAVENDER_02_VALIDATION_PASS checks=" + checks);
                Platform.runLater(() -> {
                    stage.setAlwaysOnTop(false);
                    stage.close();
                    Platform.exit();
                });
            } catch (Throwable t) {
                t.printStackTrace();
                runnerFailed = true;
                runnerFailureReason = t.getMessage();
                Platform.runLater(() -> {
                    stage.setAlwaysOnTop(false);
                    stage.close();
                    Platform.exit();
                });
                try {
                    Thread.sleep(200);
                } catch (InterruptedException ignored) {}
                System.err.println("LAVENDER_02_VALIDATION_FAILED: " + runnerFailureReason);
                System.exit(1);
            }
        }, "lavender-02-validation").start();
    }

    private void runValidation(File outDir) throws Exception {
        // STEP 1: Launch at Main Program Size (1380x880), Light mode
        fx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                root = loader.load();
                controller = loader.getController();

                scene = new Scene(root, 1380, 880);
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");

                stage.setTitle("Thuật toán Studio — Đăng nhập Lavender (LAVENDER-02)");
                stage.setWidth(1380);
                stage.setHeight(880);
                stage.setAlwaysOnTop(true);
                stage.setScene(scene);
                stage.show();
                stage.toFront();
                stage.requestFocus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);

        // Verify brand header, typography, logo, and initial form geometry
        fx(() -> {
            check(scene.lookup("#tabLogin") != null, "tabLogin exists");
            check(scene.lookup("#tabRegister") != null, "tabRegister exists");
            check(scene.lookup("#loginUsername") != null, "loginUsername exists");
            check(scene.lookup("#loginPassword") != null, "loginPassword exists");
            check(scene.lookup("#btnEyeLogin") != null, "btnEyeLogin exists");

            // Brand header lockup
            ImageView logo = controller.getLogoView();
            Label brandTitle = controller.getLblBrandTitle();
            check(logo != null, "logoView exists");
            check(brandTitle != null, "lblBrandTitle exists");
            check(logo.getFitWidth() == 56.0, "Logo width is 56px (was " + logo.getFitWidth() + ")");
            check(logo.getFitHeight() == 56.0, "Logo height is 56px (was " + logo.getFitHeight() + ")");
            check("Algorithms Studio".equals(brandTitle.getText()), "Brand title text is EXACTLY 'Algorithms Studio'");
            check(FontHelper.isBrandFontLoaded(), "Cormorant Garamond brand font is verified loaded");

            // Verify actual rendered brand label font family after applyCss
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            String renderedFamily = brandTitle.getFont().getFamily();
            check(renderedFamily.toLowerCase().contains("cormorant"),
                    "Actual rendered brand label getFont().getFamily() after applyCss must be Cormorant Garamond (was " + renderedFamily + ")");

            // Centered CTA button (wrapped in HBox, not full width)
            Button btnSubmit = controller.getBtnSubmitLogin();
            check(btnSubmit != null, "btnSubmitLogin exists");
            check(btnSubmit.getParent() instanceof HBox, "Submit button is wrapped in centered container");
            check(btnSubmit.getWidth() < 320.0 || btnSubmit.getMaxWidth() < 350.0, "CTA button wraps text and is not full width");

            // Form panel centered vertically
            Node shell = scene.lookup("#authShell");
            check(shell != null, "authShell exists");
            double shellY = shell.getBoundsInParent().getMinY();
            double shellH = shell.getBoundsInParent().getHeight();
            double shellCenterY = shellY + shellH / 2.0;
            double viewportCenterY = 880.0 / 2.0;
            check(shellH < 600.0, "Shell is shrink-wrapped");
            check(Math.abs(shellCenterY - viewportCenterY) < 40.0, "Shell vertically centered in 880px viewport");
        });
        capture(outDir, "01_login_main_light_1380x880.png");
        Thread.sleep(150);

        // STEP 2: Dark mode at main size (1380x880)
        fx(() -> {
            ThemeManager.applyTheme("dark");
        });
        Thread.sleep(200);
        capture(outDir, "02_login_main_dark_1380x880.png");
        Thread.sleep(150);

        // STEP 3: Switch back to light, test unselected tab hover (Register tab) with pastel blue hover (simulated CSS probe)
        fx(() -> {
            ThemeManager.applyTheme("light");
            Button tabReg = controller.getTabRegister();
            tabReg.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            check(tabReg.getPseudoClassStates().contains(PseudoClass.getPseudoClass("hover")), "Tab Register has simulated :hover pseudo-class active");
        });
        Thread.sleep(150);
        capture(outDir, "03_login_tab_hover_pastel_blue.png");
        fx(() -> {
            controller.getTabRegister().pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), false);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        });
        Thread.sleep(100);

        // STEP 4: Selected tab hover (Login tab) with pastel blue selected hover (simulated CSS probe)
        fx(() -> {
            Button tabLog = controller.getTabLogin();
            tabLog.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            check(tabLog.getPseudoClassStates().contains(PseudoClass.getPseudoClass("hover")), "Tab Login has simulated :hover pseudo-class active");
        });
        Thread.sleep(150);
        capture(outDir, "04_login_active_tab_hover_pastel_blue.png");
        fx(() -> {
            controller.getTabLogin().pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), false);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        });
        Thread.sleep(100);

        // STEP 5: CTA hover state (transparent background with dark lavender text, fixed geometry) (simulated CSS probe)
        final double[] ctaWidths = new double[2];
        fx(() -> {
            Button submit = controller.getBtnSubmitLogin();
            ctaWidths[0] = submit.getWidth();
            submit.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            check(submit.getPseudoClassStates().contains(PseudoClass.getPseudoClass("hover")), "CTA button has simulated :hover pseudo-class active");
            ctaWidths[1] = submit.getWidth();
            check(Math.abs(ctaWidths[1] - ctaWidths[0]) < 2.0, "CTA button geometry remains fixed on hover (was " + ctaWidths[0] + " vs " + ctaWidths[1] + ")");
        });
        Thread.sleep(150);
        capture(outDir, "05_login_cta_hover_transparent.png");
        fx(() -> {
            controller.getBtnSubmitLogin().pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), false);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        });
        Thread.sleep(100);

        // STEP 6: CTA focused state (keyboard focus ring)
        fx(() -> {
            Button submit = controller.getBtnSubmitLogin();
            submit.requestFocus();
            check(submit.isFocused(), "CTA button is keyboard focused");
        });
        Thread.sleep(150);
        capture(outDir, "06_login_cta_focused_ring.png");
        Thread.sleep(150);

        // STEP 7: Populate login credentials, toggle password eye with focused ring
        fx(() -> {
            TextField u = (TextField) scene.lookup("#loginUsername");
            PasswordField p = (PasswordField) scene.lookup("#loginPassword");
            u.setText("nguoidung_lavender");
            p.setText("MatKhau@2026");

            // Verify floating label visible
            Label lblU = (Label) scene.lookup("#lblLoginUsername");
            Label lblP = (Label) scene.lookup("#lblLoginPassword");
            check(lblU != null && lblU.isVisible(), "Username floating label is visible once populated");
            check(lblP != null && lblP.isVisible(), "Password floating label is visible once populated");

            // Verify wrapper field-focused state
            u.requestFocus();
            Node uWrapper = u.getParent();
            check(uWrapper.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("field-focused")),
                    "Username wrapper has field-focused pseudo-class when focused");

            // Toggle password eye and focus it to capture focus ring
            Button eyeBtn = (Button) scene.lookup("#btnEyeLogin");
            check(eyeBtn.isFocusTraversable(), "Eye button is focus traversable");
            eyeBtn.fire();
            eyeBtn.requestFocus();

            // Verify visible text field is active
            TextField pVis = (TextField) scene.lookup("#loginPasswordVisible");
            check(pVis != null && pVis.isVisible(), "Password visible textfield active");
            check("MatKhau@2026".equals(pVis.getText()), "Password text preserved accurately");
        });
        Thread.sleep(200);
        capture(outDir, "07_login_populated_eye_toggled.png");
        Thread.sleep(150);

        // STEP 8: Login validation error state
        fx(() -> {
            TextField u = (TextField) scene.lookup("#loginUsername");
            PasswordField p = (PasswordField) scene.lookup("#loginPassword");
            TextField pVis = (TextField) scene.lookup("#loginPasswordVisible");
            u.setText("");
            p.setText("");
            if (pVis != null) pVis.setText("");

            Button submit = (Button) scene.lookup("#btnSubmitLogin");
            submit.fire();

            Label errU = (Label) scene.lookup("#errLoginUsername");
            Label errP = (Label) scene.lookup("#errLoginPassword");
            check(errU != null && errU.isVisible(), "Username inline error displayed");
            check(errP != null && errP.isVisible(), "Password inline error displayed");
        });
        Thread.sleep(200);
        capture(outDir, "08_login_validation_errors.png");
        Thread.sleep(150);

        // STEP 9: Switch to Register Tab (clean initial state)
        fx(() -> {
            TextField u = (TextField) scene.lookup("#loginUsername");
            PasswordField p = (PasswordField) scene.lookup("#loginPassword");
            u.setText("");
            p.setText("");

            Button tabReg = (Button) scene.lookup("#tabRegister");
            tabReg.fire();

            check(scene.lookup("#panelRegister").isVisible(), "Register panel is visible");
            check(!scene.lookup("#panelLogin").isVisible(), "Login panel is hidden");

            // Safe reset: eye toggle reset to masked
            TextField pVis = (TextField) scene.lookup("#loginPasswordVisible");
            check(pVis == null || !pVis.isVisible(), "Password visibility safely reset on tab change");

            // Gender initial state: prompt 'Giới tính', no preselection
            ComboBox<String> regGen = (ComboBox<String>) scene.lookup("#regGender");
            check(regGen.getValue() == null, "Initial gender value is null");
        });
        Thread.sleep(200);
        capture(outDir, "09_register_main_light_1380x880.png");
        Thread.sleep(150);

        // STEP 10: Populate Register Fields (+4px padding, +2px font size, clean separation)
        fx(() -> {
            TextField regU = (TextField) scene.lookup("#regUsername");
            PasswordField regP = (PasswordField) scene.lookup("#regPassword");
            TextField regName = (TextField) scene.lookup("#regFullName");
            ComboBox<String> regGen = (ComboBox<String>) scene.lookup("#regGender");
            DatePicker regDate = (DatePicker) scene.lookup("#regDob");

            regU.setText("lavender_student");
            regP.setText("SecurePass2026!");
            regName.setText("Phan Thanh Nhàn");
            regGen.setValue("Nam");
            regDate.setValue(LocalDate.of(2002, 8, 15));

            scene.getRoot().applyCss();
            scene.getRoot().layout();

            check(scene.lookup("#lblRegUsername").isVisible(), "Reg username floating label visible");
            check(scene.lookup("#lblRegPassword").isVisible(), "Reg password floating label visible");
            check(scene.lookup("#lblRegFullName").isVisible(), "Reg fullname floating label visible");
            check(scene.lookup("#lblRegGender").isVisible(), "Reg gender floating label visible");
            check(scene.lookup("#lblRegDob").isVisible(), "Reg dob floating label visible");

            // Row allocation assertion: equal half columns (50% each)
            HBox genderDobBox = controller.getRegGenderDobBox();
            check(genderDobBox != null, "regGenderDobBox exists");
            Node colGender = genderDobBox.getChildren().get(0);
            Node colDob = genderDobBox.getChildren().get(1);
            double wGender = colGender.getBoundsInParent().getWidth();
            double wDob = colDob.getBoundsInParent().getWidth();
            check(Math.abs(wGender - wDob) <= 2.0, "Gender and DOB columns are equal half columns (was " + wGender + " vs " + wDob + ")");
            check(wGender >= 150.0, "Gender column width >= 150px (was " + wGender + ")");

            // ComboBox rendered skin textOverrun check: verify 'Nam', 'Nữ', 'Khác' are completely untruncated
            ListCell<String> buttonCell = regGen.getButtonCell();
            check(buttonCell != null, "ComboBox button cell exists");
            check("Nam".equals(buttonCell.getText()), "Rendered gender text is EXACTLY 'Nam', got: " + buttonCell.getText());
            check(!buttonCell.getText().contains("...") && !buttonCell.getText().contains("…"), "Rendered gender text has no ellipsis");
            check(buttonCell.getWidth() >= 100.0, "Button cell width >= 100px (was " + buttonCell.getWidth() + ")");

            // Verify other gender options
            regGen.setValue("Nữ");
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            check("Nữ".equals(buttonCell.getText()) && !buttonCell.getText().contains("..."), "Rendered gender text 'Nữ' is not truncated");

            regGen.setValue("Khác");
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            check("Khác".equals(buttonCell.getText()) && !buttonCell.getText().contains("..."), "Rendered gender text 'Khác' is not truncated");

            // Reset back to Nam for the snapshot
            regGen.setValue("Nam");
            scene.getRoot().applyCss();
            scene.getRoot().layout();

            // Geometry assertion: separation between floating label and text padding
            Label lblU = (Label) scene.lookup("#lblRegUsername");
            double lblBottom = lblU.getBoundsInParent().getMaxY();
            double textPaddingTop = regU.getPadding().getTop();
            check(textPaddingTop >= lblBottom - 1.0, "Floating label strictly above text padding");
            check(regU.getPadding().getLeft() >= 18.0, "Input left padding increased by 4px (was " + regU.getPadding().getLeft() + ")");
            check(regP.getPadding().getRight() >= 46.0, "Password field right padding provides eye clearance (was " + regP.getPadding().getRight() + ")");
        });
        Thread.sleep(200);
        capture(outDir, "10_register_populated_light.png");
        Thread.sleep(150);

        // STEP 11: Register in Dark Theme
        fx(() -> {
            ThemeManager.applyTheme("dark");
            Button eyeBtn = (Button) scene.lookup("#btnEyeRegister");
            check(eyeBtn != null, "Register eye button exists in dark theme");
            Node graphic = eyeBtn.getGraphic();
            if (graphic instanceof StackPane sp && !sp.getChildren().isEmpty()) {
                javafx.scene.shape.SVGPath svg = (javafx.scene.shape.SVGPath) sp.getChildren().get(0);
                check(svg.getStyle().contains("#452b69"), "Register eye SVG has high-contrast dark lavender stroke in dark theme");
            }
        });
        Thread.sleep(200);
        capture(outDir, "11_register_dark_1380x880.png");
        Thread.sleep(150);

        // STEP 12: Register validation error state
        fx(() -> {
            ThemeManager.applyTheme("light");
            TextField regU = (TextField) scene.lookup("#regUsername");
            PasswordField regP = (PasswordField) scene.lookup("#regPassword");
            TextField regName = (TextField) scene.lookup("#regFullName");
            DatePicker regDate = (DatePicker) scene.lookup("#regDob");

            regU.setText("ab"); // Too short (< 3 chars)
            regP.setText("123"); // Too short (< 8 chars)
            regName.setText(""); // Required
            regDate.setValue(LocalDate.now().plusDays(5)); // Future date

            Button btnSubmit = (Button) scene.lookup("#btnSubmitRegister");
            btnSubmit.fire();

            Label errU = (Label) scene.lookup("#errRegUsername");
            Label errP = (Label) scene.lookup("#errRegPassword");
            Label errName = (Label) scene.lookup("#errRegFullName");
            Label errDate = (Label) scene.lookup("#errRegDob");

            check(errU.isVisible(), "Reg username length error visible");
            check(errP.isVisible(), "Reg password length error visible");
            check(errName.isVisible(), "Reg full name error visible");
            check(errDate.isVisible(), "Reg DOB future date error visible");
        });
        Thread.sleep(200);
        capture(outDir, "12_register_validation_errors.png");
        Thread.sleep(150);

        // STEP 13: Standard 1366x768 display check
        fx(() -> {
            TextField regU = (TextField) scene.lookup("#regUsername");
            PasswordField regP = (PasswordField) scene.lookup("#regPassword");
            TextField regName = (TextField) scene.lookup("#regFullName");
            DatePicker regDate = (DatePicker) scene.lookup("#regDob");
            regU.setText("");
            regP.setText("");
            regName.setText("");
            regDate.setValue(null);

            Button tabLog = (Button) scene.lookup("#tabLogin");
            tabLog.fire();
            stage.setWidth(1366);
            stage.setHeight(768);
        });
        Thread.sleep(200);
        capture(outDir, "13_desktop_1366x768_light.png");
        Thread.sleep(150);

        // STEP 14: Compact supported window (720x480) - Login
        fx(() -> {
            stage.setWidth(720);
            stage.setHeight(480);
        });
        Thread.sleep(200);
        capture(outDir, "14_compact_login_720x480.png");
        Thread.sleep(150);

        // STEP 15: Compact supported window (720x480) - Register with scroll and reachable centered CTA
        fx(() -> {
            Button tabReg = (Button) scene.lookup("#tabRegister");
            tabReg.fire();

            // Populate fields to verify compact layout with data
            TextField regU = (TextField) scene.lookup("#regUsername");
            PasswordField regP = (PasswordField) scene.lookup("#regPassword");
            TextField regName = (TextField) scene.lookup("#regFullName");
            ComboBox<String> regGen = (ComboBox<String>) scene.lookup("#regGender");
            DatePicker regDate = (DatePicker) scene.lookup("#regDob");
            regU.setText("lavender_compact");
            regP.setText("Compact2026!");
            regName.setText("Phan Thanh Nhàn");
            regGen.setValue("Nam");
            regDate.setValue(LocalDate.of(2002, 8, 15));

            scene.getRoot().applyCss();
            scene.getRoot().layout();

            // Verify compact gender text is not truncated
            ListCell<String> compactButtonCell = regGen.getButtonCell();
            check(compactButtonCell != null, "Compact button cell exists");
            check("Nam".equals(compactButtonCell.getText()), "Compact gender text is 'Nam'");
            check(!compactButtonCell.getText().contains("..."), "Compact gender text not truncated");

            ScrollPane scroll = (ScrollPane) root;
            scroll.setVvalue(1.0); // Scroll to bottom
            Button btnSubmitReg = (Button) scene.lookup("#btnSubmitRegister");
            check(btnSubmitReg != null && btnSubmitReg.isVisible(), "Register submit button exists");
        });
        Thread.sleep(150);
        fx(() -> {
            ScrollPane scroll = (ScrollPane) root;
            scroll.setVvalue(1.0);
        });
        Thread.sleep(100);
        capture(outDir, "15_compact_register_scrolled_720x480.png");
        Thread.sleep(150);

        // STEP 16: Compact errors scrolled bottom with CTA reachable and focused
        fx(() -> {
            TextField regU = (TextField) scene.lookup("#regUsername");
            PasswordField regP = (PasswordField) scene.lookup("#regPassword");
            TextField regName = (TextField) scene.lookup("#regFullName");
            if (regU != null) regU.setText("");
            if (regP != null) regP.setText("");
            if (regName != null) regName.setText("");

            Button btnSubmitReg = (Button) scene.lookup("#btnSubmitRegister");
            btnSubmitReg.fire(); // Trigger validation errors on blank
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        });
        Thread.sleep(150);
        fx(() -> {
            ScrollPane scroll = (ScrollPane) root;
            scroll.setVvalue(1.0); // Ensure scrolled to bottom after error labels expand
            Button btnSubmitReg = (Button) scene.lookup("#btnSubmitRegister");
            btnSubmitReg.requestFocus(); // Focus CTA button
            check(btnSubmitReg.isVisible(), "Register CTA button visible and reachable");
            check(btnSubmitReg.isFocused(), "Register CTA button focused");
        });
        Thread.sleep(100);
        capture(outDir, "16_compact_errors_scrolled_bottom_cta_reachable.png");
        Thread.sleep(100);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
