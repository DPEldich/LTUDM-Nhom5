package com.algorithmstudio.component;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Path;
import javafx.scene.shape.Shape;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.algorithmstudio.util.ThemeManager;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Color;

import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class FloatingLabelHelperRegressionTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException ignored) {
            try {
                Platform.runLater(() -> Platform.setImplicitExit(false));
            } catch (Exception ignored2) {}
        }
    }

    @FunctionalInterface
    interface FxRunnable {
        void run() throws Exception;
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
        future.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("FloatingFieldWrapper: Empty unfocused is placeholder, focused or populated floats on top border")
    void testFloatingStateTransitionsAndBounds() throws Exception {
        runFx(() -> {
            TextField tf = new TextField();
            tf.setPromptText("Nhập giá trị");
            FloatingFieldWrapper wrapper = new FloatingFieldWrapper(tf, "Tên người dùng", "Nhập giá trị");

            VBox root = new VBox(wrapper);
            Scene scene = new Scene(root, 400, 300);
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            root.applyCss();
            root.layout();

            // 1. Initial Empty & Unfocused
            assertFalse(wrapper.isFloating(), "Empty unfocused field must not float label");
            assertEquals("Tên người dùng", tf.getPromptText(), "Unfocused empty field displays label as placeholder");
            assertNull(wrapper.getOutlineRegion().getClip(), "Outline has no notch cutout when unfocused empty");

            // 2. Focused Even Empty -> Floats on top border
            tf.requestFocus();
            wrapper.updateFloatingState(false);
            root.applyCss();
            root.layout();

            assertTrue(wrapper.isFloating(), "Focused empty field must float label");
            assertEquals("Nhập giá trị", tf.getPromptText(), "Focused field displays explanatory prompt");

            Label lbl = wrapper.getFloatingLabel();
            assertTrue(lbl.isVisible(), "Floating label must be visible");
            assertTrue(lbl.getWidth() > 0, "Floating label must have non-zero width");
            assertTrue(lbl.getHeight() >= 14.0, "Floating label must have readable height >= 14px");

            // Label center equals border Y
            double labelCenterY = lbl.getLayoutY() + (lbl.getHeight() / 2.0);
            double outlineTopY = wrapper.getOutlineRegion().getLayoutY();
            assertEquals(outlineTopY, labelCenterY, 1.5,
                    "Floating label center Y must exactly match top border Y of outline");

            // Real notch gap exists on outline
            assertNotNull(wrapper.getOutlineRegion().getClip(), "Outline must have notch cutout clip when floating");
            assertTrue(wrapper.getOutlineRegion().getClip() instanceof Shape, "Clip must be geometric Shape");

            // 3. Populated & Blurred -> Remains floating on top border
            tf.setText("nguyenvana");
            root.requestFocus(); // blur textfield
            wrapper.updateFloatingState(false);
            root.applyCss();
            root.layout();

            assertTrue(wrapper.isFloating(), "Populated unfocused field must keep label floating");
            assertTrue(lbl.isVisible(), "Label remains visible when populated");
            assertEquals(outlineTopY, lbl.getLayoutY() + (lbl.getHeight() / 2.0), 1.5,
                    "Populated unfocused label center Y must remain on border Y");

            // 4. Cleared & Blurred -> Returns inside as placeholder
            tf.setText("");
            wrapper.updateFloatingState(false);
            root.applyCss();
            root.layout();

            assertFalse(wrapper.isFloating(), "Empty blurred field must return label inside");
            assertEquals("Tên người dùng", tf.getPromptText(), "Placeholder is restored to field name");

            stage.close();
        });
    }

    @Test
    @DisplayName("FloatingLabelHelper.install: Explicit layout positioning on existing StackPane")
    void testExistingStackPaneInstallExplicitLayout() throws Exception {
        runFx(() -> {
            StackPane wrapper = new StackPane();
            TextField tf = new TextField();
            Label lbl = new Label("Mật khẩu hiện tại *");
            wrapper.getChildren().addAll(tf, lbl);

            VBox root = new VBox(wrapper);
            Scene scene = new Scene(root, 400, 300);
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            FloatingLabelHelper.install(wrapper, tf, lbl, "Nhập mật khẩu");
            root.applyCss();
            root.layout();

            // When field gains value, unmanaged label must have valid nonzero width and height
            tf.setText("secret123");
            root.applyCss();
            root.layout();

            assertTrue(lbl.getWidth() > 0, "Unmanaged floating label must be explicitly resized to nonzero width");
            assertTrue(lbl.getHeight() >= 14.0, "Unmanaged floating label must have height >= 14px");

            // Verify label center aligns with outline top border
            Node outline = wrapper.getChildren().get(0);
            double labelCenterY = lbl.getLayoutY() + (lbl.getHeight() / 2.0);
            assertEquals(outline.getLayoutY(), labelCenterY, 2.0,
                    "Floating label center Y must match outline top border Y even on unmanaged StackPane child");

            stage.close();
        });
    }

    @Test
    @DisplayName("Compound Controls: ComboBox, DatePicker, PasswordField, and TextArea")
    void testCompoundControls() throws Exception {
        runFx(() -> {
            // 1. ComboBox
            ComboBox<String> cmb = new ComboBox<>();
            cmb.getItems().addAll("FCFS", "SJF", "Round Robin");
            FloatingFieldWrapper cmbWrap = new FloatingFieldWrapper(cmb, "Thuật toán", "Chọn thuật toán");
            assertFalse(cmbWrap.isFloating());
            cmb.setValue("Round Robin");
            cmbWrap.updateFloatingState(false);
            assertTrue(cmbWrap.isFloating(), "Populated ComboBox must float label");

            // 2. DatePicker
            DatePicker dp = new DatePicker();
            FloatingFieldWrapper dpWrap = new FloatingFieldWrapper(dp, "Ngày sinh", "DD/MM/YYYY");
            assertFalse(dpWrap.isFloating());
            dp.setValue(LocalDate.of(2000, 1, 15));
            dpWrap.updateFloatingState(false);
            assertTrue(dpWrap.isFloating(), "Populated DatePicker must float label");

            // 3. PasswordField with Eye Toggle
            StackPane pwdStack = new StackPane();
            PasswordField masked = new PasswordField();
            TextField visible = new TextField();
            Button eye = new Button();
            Label pwdLbl = new Label("Mật khẩu mới *");
            pwdStack.getChildren().addAll(masked, visible, eye, pwdLbl);
            FloatingLabelHelper.installPassword(pwdStack, masked, visible, eye, pwdLbl, "8-128 ký tự");

            assertFalse(pwdLbl.isVisible(), "Empty password field starts with label hidden/inside");
            masked.setText("myStrongPassword");
            assertTrue(pwdLbl.isVisible(), "Password with value displays floating label");
            assertTrue(pwdStack.getStyleClass().contains("has-floating-label"));

            // 4. TextArea
            TextArea ta = new TextArea();
            FloatingFieldWrapper taWrap = new FloatingFieldWrapper(ta, "Mô tả", "Nhập mô tả...");
            ta.setPrefHeight(120);
            VBox box = new VBox(taWrap);
            Scene s = new Scene(box, 300, 200);
            box.applyCss();
            box.layout();

            // Unfocused empty TextArea: label positioned near top-left (effTop + 8px), not in center of 120px box!
            Label taLbl = taWrap.getFloatingLabel();
            double effTop = 7.0;
            assertEquals(effTop + 8.0, taLbl.getLayoutY(), 2.0,
                    "Unfocused empty TextArea label must sit at top-left rather than vertical center of tall editor");
        });
    }

    @Test
    @DisplayName("Vietnamese diacritics and Compact mode readability")
    void testVietnameseDiacriticsAndCompactMode() throws Exception {
        runFx(() -> {
            String titleWithDiacritics = "Cấu hình phân tích & Dữ liệu đầu vào";
            TextField tf = new TextField("Dữ liệu thử nghiệm");
            FloatingFieldWrapper wrapper = new FloatingFieldWrapper(tf, titleWithDiacritics);

            VBox root = new VBox(wrapper);
            Scene scene = new Scene(root, 400, 200);
            root.applyCss();
            root.layout();

            Label lbl = wrapper.getFloatingLabel();
            assertTrue(lbl.getWidth() > 80.0, "Vietnamese label width must accommodate long text without truncation");
            assertTrue(lbl.getHeight() >= 14.0, "Vietnamese label height must accommodate tone marks without clipping");

            // Compact mode
            root.getStyleClass().add("compact-height");
            root.applyCss();
            root.layout();

            assertTrue(lbl.getHeight() >= 14.0, "Compact height label must remain readable >= 14px");
            assertTrue(lbl.getWidth() > 0, "Compact label bounds must be nonzero");
        });
    }

    @Test
    @DisplayName("Focused controls must not draw second border")
    void testNoSecondBorderOnFocusedControls() throws Exception {
        runFx(() -> {
            TextField tf = new TextField();
            FloatingFieldWrapper wrapper = new FloatingFieldWrapper(tf, "Tên đăng nhập");

            VBox root = new VBox(wrapper);
            Scene scene = new Scene(root, 400, 200);
            scene.getStylesheets().addAll(
                    getClass().getResource("/com/algorithmstudio/css/theme.css").toExternalForm(),
                    getClass().getResource("/com/algorithmstudio/css/components.css").toExternalForm()
            );
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            root.applyCss();
            root.layout();

            tf.requestFocus();
            wrapper.updateFloatingState(false);
            root.applyCss();
            root.layout();

            // TextField has floating-field-control class and wrapper has field-focused
            assertTrue(tf.getStyleClass().contains("floating-field-control"));
            assertTrue(wrapper.getStyleClass().contains("field-focused"));
            assertTrue(wrapper.getOutlineRegion().getStyleClass().contains("field-focused"));

            stage.close();
        });
    }

    @Test
    @DisplayName("Themed validation transitions: normal -> error -> focused error -> clear -> disabled")
    void testThemedValidationTransitions() throws Exception {
        runFx(() -> {
            TextField input = new TextField("Example");
            input.getStyleClass().add("field");
            FloatingFieldWrapper wrap = FloatingLabelHelper.wrap(input, "Họ và tên");

            Label dangerRef = new Label("danger");
            dangerRef.setStyle("-fx-text-fill: -color-danger;");
            VBox root = new VBox(wrap, dangerRef);
            Scene scene = new Scene(root, 400, 200);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");

            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            root.applyCss();
            root.layout();

            double baseLabelH = wrap.getFloatingLabel().prefHeight(-1);
            double baseWrapH = wrap.prefHeight(-1);
            Region outline = wrap.getOutlineRegion();
            Paint normalStroke = outline.getBorder().getStrokes().get(0).getTopStroke();
            Paint dangerColor = dangerRef.getTextFill();

            // 1. Normal state: outline != danger
            assertFalse(normalStroke.equals(dangerColor), "Normal outline must not have danger color");
            assertEquals(Color.TRANSPARENT, input.getBorder().getStrokes().get(0).getTopStroke(), "Inner control border must be transparent");

            // 2. Error state: input gets field-error
            input.getStyleClass().add("field-error");
            root.applyCss();
            root.layout();

            Paint errorStroke = outline.getBorder().getStrokes().get(0).getTopStroke();
            assertEquals(dangerColor, errorStroke, "Outline stroke must resolve to -color-danger");
            assertEquals(Color.TRANSPARENT, input.getBorder().getStrokes().get(0).getTopStroke(), "Control border remains transparent on error");
            assertEquals(baseLabelH, wrap.getFloatingLabel().prefHeight(-1), 1.0, "Error state must not alter floating label height");
            assertEquals(baseWrapH, wrap.prefHeight(-1), 1.0, "Error state must not alter wrapper height");

            // 3. Focused Error state: error takes precedence over focus
            input.requestFocus();
            wrap.updateFloatingState(false);
            root.applyCss();
            root.layout();

            Paint focusedErrorStroke = outline.getBorder().getStrokes().get(0).getTopStroke();
            assertEquals(dangerColor, focusedErrorStroke, "Error color must take precedence over focus color");
            assertEquals(Color.TRANSPARENT, input.getBorder().getStrokes().get(0).getTopStroke(), "No double border when focused in error");

            // 4. Clear error state
            input.getStyleClass().remove("field-error");
            root.applyCss();
            root.layout();

            Paint clearedStroke = outline.getBorder().getStrokes().get(0).getTopStroke();
            assertFalse(clearedStroke.equals(dangerColor), "Outline must clear danger color immediately");

            // 5. Disabled state: preserves disabled treatment without double border
            input.setDisable(true);
            root.applyCss();
            root.layout();

            assertTrue(wrap.isDisable(), "Wrapper must follow control disabled state");
            assertEquals(Color.TRANSPARENT, input.getBorder().getStrokes().get(0).getTopStroke(), "No double border when disabled");

            stage.close();
        });
    }

    @Test
    @DisplayName("Password pair reveal and error propagation with themed colors")
    void testPasswordPairRevealAndErrorState() throws Exception {
        runFx(() -> {
            PasswordField masked = new PasswordField();
            TextField visible = new TextField();
            Button eyeBtn = new Button();
            Label label = new Label("Mật khẩu");
            StackPane wrapper = new StackPane(masked, visible, eyeBtn, label);

            FloatingLabelHelper.installPassword(wrapper, masked, visible, eyeBtn, label, "Nhập mật khẩu");

            Label dangerRef = new Label("danger");
            dangerRef.setStyle("-fx-text-fill: -color-danger;");
            VBox root = new VBox(wrapper, dangerRef);
            Scene scene = new Scene(root, 400, 200);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");

            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            root.applyCss();
            root.layout();

            Region outline = FloatingLabelHelper.getOutlineRegion(wrapper);
            assertNotNull(outline, "Outline region must exist on password wrapper");
            Paint dangerColor = dangerRef.getTextFill();

            // Set field-error on masked
            masked.getStyleClass().add("field-error");
            root.applyCss();
            root.layout();

            assertEquals(dangerColor, outline.getBorder().getStrokes().get(0).getTopStroke(),
                    "Password outline must reflect danger color on error");

            // Reveal password (switch to visible)
            masked.setVisible(false);
            visible.setVisible(true);
            root.applyCss();
            root.layout();

            assertEquals(dangerColor, outline.getBorder().getStrokes().get(0).getTopStroke(),
                    "Revealed password outline must maintain error color");

            // Clear error on masked and visible
            masked.getStyleClass().remove("field-error");
            visible.getStyleClass().remove("field-error");
            root.applyCss();
            root.layout();

            assertFalse(dangerColor.equals(outline.getBorder().getStrokes().get(0).getTopStroke()),
                    "Cleared password error must restore normal outline border");

            stage.close();
        });
    }

    @Test
    @DisplayName("ConsoleEditorPane shared surface composition and disposal retains identity and features")
    void testConsoleEditorPaneSharedSurfaceComposition() throws Exception {
        runFx(() -> {
            javafx.fxml.FXMLLoader loader = new javafx.fxml.FXMLLoader(
                    getClass().getResource("/com/algorithmstudio/view/shared_input_modal_shell.fxml"));
            javafx.scene.Parent root = loader.load();
            com.algorithmstudio.controller.SharedInputModalController shell = loader.getController();

            assertNotNull(shell.getEditorControl(), "Shell editor control must be non-null");
            ConsoleEditorPane console = new ConsoleEditorPane(shell.getEditorControl());

            // 1. Set editor surface with ConsoleEditorPane
            shell.setEditorSurface(console, "Dữ liệu nguồn");
            root.applyCss();
            ((javafx.scene.layout.Pane) root).layout();

            VBox editorWrap = shell.getEditorWrapper();
            assertEquals(1, editorWrap.getChildren().size(), "editorWrapper must have 1 wrapped child");
            assertTrue(editorWrap.getChildren().get(0) instanceof FloatingFieldWrapper,
                    "editorWrapper child must be FloatingFieldWrapper");

            FloatingFieldWrapper ffw = (FloatingFieldWrapper) editorWrap.getChildren().get(0);
            assertEquals(console, ffw.getContentNode(), "FloatingFieldWrapper content must be the ConsoleEditorPane");
            assertEquals(shell.getEditorControl(), console.getEditor(), "Inner editor must retain original TextArea");
            assertTrue(shell.getEditorControl().isEditable(), "Original TextArea must remain editable");

            // 2. Simulate disposal and restoration of original editor
            shell.setEditorSurface(shell.getEditorControl(), "Dữ liệu nguồn");
            root.applyCss();
            ((javafx.scene.layout.Pane) root).layout();

            assertEquals(1, editorWrap.getChildren().size(), "editorWrapper must have 1 wrapped child after disposal");
            FloatingFieldWrapper restoredFfw = (FloatingFieldWrapper) editorWrap.getChildren().get(0);
            assertEquals(shell.getEditorControl(), restoredFfw.getContentNode(),
                    "Restored FloatingFieldWrapper content must be original TextArea");
            assertTrue(shell.getEditorControl().isEditable(), "Restored TextArea must remain editable");
        });
    }
}
