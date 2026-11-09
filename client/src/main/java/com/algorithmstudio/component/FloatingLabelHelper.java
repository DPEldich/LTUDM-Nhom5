package com.algorithmstudio.component;

import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;

/**
 * Safe, minimal helper for installing outlined floating labels across application forms,
 * dialogs, and Java-generated controls (UI-FLOAT-COLLAPSE-20261028).
 *
 * Requirements:
 * - Lavender authentication fields keep a fixed title on the border in every state.
 * - Empty unfocused: label in field as placeholder.
 * - Focused even empty OR populated even unfocused: small readable label centered on top border
 *   with a real gap, no border through letters.
 * - Empty after blur returns inside.
 * - Value vertically centered instead of pushed down.
 * - Support TextField, PasswordField, ComboBox, DatePicker, TextArea, composite editors.
 * - Preserves IDs, bindings, values, focus traversal, accessibility.
 * - Captures parent/index/constraints BEFORE wrapper creation and detaches cleanly.
 * - Adopts only matching labels, preserving unrelated preceding captions.
 * - Propagates field-error and error validation states to outline and label.
 */
public final class FloatingLabelHelper {

    private static final PseudoClass FOCUSED_PSEUDO = PseudoClass.getPseudoClass("field-focused");
    private static final PseudoClass FLOATING_PSEUDO = PseudoClass.getPseudoClass("has-floating-label");
    private static final PseudoClass EMPTY_VALUE_PSEUDO = PseudoClass.getPseudoClass("empty-value");
    private static final PseudoClass ERROR_PSEUDO = PseudoClass.getPseudoClass("error");
    private static final PseudoClass FIELD_ERROR_PSEUDO = PseudoClass.getPseudoClass("field-error");

    private FloatingLabelHelper() {}

    /**
     * Safely wraps an existing Control in a FloatingFieldWrapper, preserving its parent, index,
     * layout constraints (GridPane, VBox, HBox), margins, and visibility/disable bindings.
     */
    public static FloatingFieldWrapper wrap(Control control, String labelText) {
        return wrap(control, labelText, null);
    }

    public static FloatingFieldWrapper wrap(Control control, String labelText, Label explicitLabel) {
        if (control == null) return null;

        // If already wrapped, just update text
        if (control.getParent() instanceof FloatingFieldWrapper ffw) {
            return ffw;
        }

        // 1. Capture original parent, index, and layout constraints BEFORE modifying hierarchy
        javafx.scene.Parent parent = control.getParent();
        int index = -1;
        Integer col = null, row = null, colSpan = null, rowSpan = null;
        Insets margin = null;
        Priority hgrow = null, vgrow = null;
        boolean wasVisible = control.isVisible();
        boolean wasManaged = control.isManaged();
        boolean wasDisable = control.isDisable();

        if (parent instanceof GridPane gp) {
            col = GridPane.getColumnIndex(control);
            row = GridPane.getRowIndex(control);
            colSpan = GridPane.getColumnSpan(control);
            rowSpan = GridPane.getRowSpan(control);
            margin = GridPane.getMargin(control);
        } else if (parent instanceof VBox vb) {
            margin = VBox.getMargin(control);
            vgrow = VBox.getVgrow(control);
        } else if (parent instanceof HBox hb) {
            margin = HBox.getMargin(control);
            hgrow = HBox.getHgrow(control);
        }

        // Remove control and any matching preceding label from parent
        if (parent instanceof Pane pane) {
            index = pane.getChildren().indexOf(control);

            // Look for immediately preceding or associated label to adopt/remove
            if (explicitLabel != null) {
                pane.getChildren().remove(explicitLabel);
                index = pane.getChildren().indexOf(control);
            } else {
                if (index > 0 && pane.getChildren().get(index - 1) instanceof Label prevLbl) {
                    if (isMatchingLabel(prevLbl, control, labelText)) {
                        pane.getChildren().remove(prevLbl);
                        index = pane.getChildren().indexOf(control);
                    }
                }
            }

            // Detach control from parent first to avoid any self-child or reparenting cycles
            pane.getChildren().remove(control);
        }

        // 2. Resolve prompt text
        String prompt = null;
        if (control instanceof TextInputControl tic) {
            String p = tic.getPromptText();
            if (p != null && !p.trim().isEmpty() && !p.equalsIgnoreCase(labelText)) {
                prompt = p;
            }
        } else if (control instanceof ComboBox<?> cb) {
            String p = cb.getPromptText();
            if (p != null && !p.trim().isEmpty() && !p.equalsIgnoreCase(labelText)) {
                prompt = p;
            }
        }

        // 3. Create wrapper and attach control
        FloatingFieldWrapper wrapper = new FloatingFieldWrapper(control, labelText, prompt);
        wrapper.setVisible(wasVisible);
        wrapper.setManaged(wasManaged);
        wrapper.setDisable(wasDisable);
        control.disableProperty().addListener((obs, o, n) -> wrapper.setDisable(n));

        // 4. Transfer layout constraints to wrapper
        if (col != null) GridPane.setColumnIndex(wrapper, col);
        if (row != null) GridPane.setRowIndex(wrapper, row);
        if (colSpan != null) GridPane.setColumnSpan(wrapper, colSpan);
        if (rowSpan != null) GridPane.setRowSpan(wrapper, rowSpan);
        if (margin != null) {
            if (parent instanceof GridPane) GridPane.setMargin(wrapper, margin);
            else if (parent instanceof VBox) VBox.setMargin(wrapper, margin);
            else if (parent instanceof HBox) HBox.setMargin(wrapper, margin);
        }
        if (hgrow != null) HBox.setHgrow(wrapper, hgrow);
        if (vgrow != null) VBox.setVgrow(wrapper, vgrow);

        wrapper.setMinWidth(control.getMinWidth());
        wrapper.setPrefWidth(control.getPrefWidth());
        wrapper.setMaxWidth(control.getMaxWidth());

        // 5. Insert wrapper into original parent at the captured index
        if (parent instanceof Pane pane && index >= 0) {
            pane.getChildren().add(Math.min(index, pane.getChildren().size()), wrapper);
        }

        return wrapper;
    }

    private static boolean isMatchingLabel(Label lbl, Control control, String labelText) {
        if (lbl == null) return false;
        if (lbl.getLabelFor() == control) return true;
        if (labelText == null || labelText.trim().isEmpty()) return false;
        String lt = normalizeLabel(labelText);
        String pt = normalizeLabel(lbl.getText());
        return !lt.isEmpty() && lt.equalsIgnoreCase(pt);
    }

    private static String normalizeLabel(String s) {
        if (s == null) return "";
        return s.replaceAll("[*:\\s]+", "").trim();
    }

    /**
     * Wraps a Control and adopts an existing Label.
     */
    public static FloatingFieldWrapper wrap(Control control, Label existingLabel) {
        String text = existingLabel != null ? existingLabel.getText() : "";
        return wrap(control, text, existingLabel);
    }

    /**
     * Wraps a complex editor Region (such as ConsoleEditorPane) with a floating outlined border.
     */
    public static Node wrapRegion(Region region, String labelText) {
        if (region == null) return null;
        if (region instanceof FloatingFieldWrapper) return region;
        Control innerCtrl = null;
        if (region instanceof com.algorithmstudio.component.ConsoleEditorPane cep) {
            innerCtrl = cep.getEditor();
        } else {
            Node n = region.lookup(".text-area");
            if (n instanceof Control c) innerCtrl = c;
        }
        return new FloatingFieldWrapper(region, innerCtrl, labelText);
    }

    /**
     * Enhances an existing StackPane wrapper (such as in login.fxml or auth_modal.fxml)
     * with outlined floating label notch geometry, without altering the FXML hierarchy.
     */
    public static void install(StackPane wrapper, Control control, Label label) {
        install(wrapper, control, label, null);
    }

    public static void install(StackPane wrapper, Control control, Label label, String originalPrompt) {
        if (wrapper == null || control == null || label == null) return;

        if (!wrapper.getStyleClass().contains("floating-field-wrapper")) {
            wrapper.getStyleClass().add("floating-field-wrapper");
        }
        if (!control.getStyleClass().contains("floating-field-control")) {
            control.getStyleClass().add("floating-field-control");
        }

        final boolean lavender = wrapper.getStyleClass().contains("lavender-input-wrapper");
        final double topInset = lavender ? 8.0 : 7.0;
        final double leftInset = lavender ? 18.0 : 12.0;

        // Ensure outline region exists
        Region outline = findOrCreateOutline(wrapper);
        Region titleBackdrop = lavender ? createTitleBackdrop(wrapper) : null;

        // Explanatory prompt resolution
        final String resolvedPrompt;
        if (originalPrompt != null && !originalPrompt.trim().isEmpty()) {
            resolvedPrompt = originalPrompt;
        } else if (control instanceof TextInputControl tic && tic.getPromptText() != null
                && !tic.getPromptText().equalsIgnoreCase(label.getText())) {
            resolvedPrompt = tic.getPromptText();
        } else {
            resolvedPrompt = "";
        }

        // Accessibility
        label.setLabelFor(control);
        label.setMouseTransparent(true);
        label.setManaged(false); // Unmanaged so StackPane doesn't center it in the middle
        if (control.getAccessibleText() == null || control.getAccessibleText().isEmpty()) {
            control.setAccessibleText(label.getText());
        }

        // Explicit layout and positioning for unmanaged label and outline
        Runnable doLayout = () -> {
            double w = wrapper.getWidth();
            double h = wrapper.getHeight();
            if (w <= 0 || h <= 0) return;

            double effTop = topInset;
            double effH = Math.max(0.0, h - effTop);
            double effW = w;

            outline.resizeRelocate(0, effTop, effW, effH);

            boolean focused = control.isFocused();
            if (control instanceof DatePicker dp && dp.getEditor() != null && dp.getEditor().isFocused()) {
                focused = true;
            }
            boolean shouldFloat = lavender || focused || hasValue(control);

            double lblW = Math.max(label.prefWidth(-1), 32.0);
            double lblH = Math.max(label.prefHeight(-1), 16.0);
            double lblX = leftInset;
            double lblY;

            if (shouldFloat) {
                // Centered vertically on the top border line (effTop)
                lblY = effTop - (lblH / 2.0);
            } else {
                if (control instanceof TextArea) {
                    lblY = effTop + 8.0;
                } else {
                    lblY = effTop + (effH - lblH) / 2.0;
                }
            }

            label.resizeRelocate(lblX, lblY, lblW, lblH);
            if (titleBackdrop != null) {
                titleBackdrop.resizeRelocate(lblX - 4.0, lblY - 1.0, lblW + 8.0, lblH + 2.0);
            }
            updateNotchClip(outline, label, shouldFloat);
        };

        // Floating state updater
        Runnable updateState = () -> {
            boolean focused = control.isFocused();
            if (control instanceof DatePicker dp && dp.getEditor() != null && dp.getEditor().isFocused()) {
                focused = true;
            }

            boolean hasVal = hasValue(control);
            boolean shouldFloat = lavender || focused || hasVal;
            if (lavender) wrapper.pseudoClassStateChanged(EMPTY_VALUE_PSEUDO, !hasVal);

            label.setVisible(shouldFloat);

            wrapper.pseudoClassStateChanged(FOCUSED_PSEUDO, focused);
            wrapper.pseudoClassStateChanged(FLOATING_PSEUDO, shouldFloat);
            outline.pseudoClassStateChanged(FOCUSED_PSEUDO, focused);
            outline.pseudoClassStateChanged(FLOATING_PSEUDO, shouldFloat);

            if (focused) {
                if (!wrapper.getStyleClass().contains("field-focused")) wrapper.getStyleClass().add("field-focused");
                if (!outline.getStyleClass().contains("field-focused")) outline.getStyleClass().add("field-focused");
            } else {
                wrapper.getStyleClass().remove("field-focused");
                outline.getStyleClass().remove("field-focused");
            }

            if (shouldFloat) {
                if (!wrapper.getStyleClass().contains("has-floating-label")) wrapper.getStyleClass().add("has-floating-label");
                if (!control.getStyleClass().contains("has-floating-label")) control.getStyleClass().add("has-floating-label");
            } else {
                wrapper.getStyleClass().remove("has-floating-label");
                control.getStyleClass().remove("has-floating-label");
            }

            // Safe explanatory prompt handling (never set bound promptText property on DatePicker editor)
            String targetPrompt = shouldFloat ? resolvedPrompt : label.getText();
            if (control instanceof TextInputControl tic) {
                if (!tic.promptTextProperty().isBound()) {
                    tic.setPromptText(targetPrompt);
                }
            } else if (control instanceof ComboBox<?> cb) {
                if (!cb.promptTextProperty().isBound()) {
                    cb.setPromptText(targetPrompt);
                }
            } else if (control instanceof DatePicker dp) {
                if (!dp.promptTextProperty().isBound()) {
                    dp.setPromptText(targetPrompt);
                }
            }

            doLayout.run();
        };

        // Error state updater
        Runnable updateErrorState = () -> {
            boolean hasError = control.getStyleClass().contains("field-error")
                    || control.getStyleClass().contains("error")
                    || control.getPseudoClassStates().stream().anyMatch(p -> "error".equalsIgnoreCase(p.getPseudoClassName()) || "field-error".equalsIgnoreCase(p.getPseudoClassName()));

            wrapper.pseudoClassStateChanged(ERROR_PSEUDO, hasError);
            wrapper.pseudoClassStateChanged(FIELD_ERROR_PSEUDO, hasError);
            outline.pseudoClassStateChanged(ERROR_PSEUDO, hasError);
            outline.pseudoClassStateChanged(FIELD_ERROR_PSEUDO, hasError);
            label.pseudoClassStateChanged(ERROR_PSEUDO, hasError);
            label.pseudoClassStateChanged(FIELD_ERROR_PSEUDO, hasError);
        };

        // Wire listeners
        control.disableProperty().addListener((obs, o, n) -> wrapper.setDisable(n));
        control.focusedProperty().addListener((obs, o, n) -> updateState.run());
        if (control instanceof TextInputControl tic) {
            tic.textProperty().addListener((obs, o, n) -> updateState.run());
            if (control instanceof TextField tf) {
                tf.setAlignment(Pos.CENTER_LEFT);
            }
        } else if (control instanceof ComboBox<?> cb) {
            cb.valueProperty().addListener((obs, o, n) -> updateState.run());
        } else if (control instanceof DatePicker dp) {
            dp.valueProperty().addListener((obs, o, n) -> updateState.run());
            if (dp.getEditor() != null) {
                dp.getEditor().textProperty().addListener((obs, o, n) -> updateState.run());
                dp.getEditor().focusedProperty().addListener((obs, o, n) -> updateState.run());
                dp.getEditor().setAlignment(Pos.CENTER_LEFT);
            }
        }

        control.getStyleClass().addListener((ListChangeListener<String>) c -> updateErrorState.run());

        // Explicit layout recalculation on geometry changes
        label.widthProperty().addListener((obs, o, n) -> doLayout.run());
        label.heightProperty().addListener((obs, o, n) -> doLayout.run());
        wrapper.widthProperty().addListener((obs, o, n) -> doLayout.run());
        wrapper.heightProperty().addListener((obs, o, n) -> doLayout.run());
        wrapper.layoutBoundsProperty().addListener((obs, o, n) -> doLayout.run());

        label.toFront();

        updateState.run();
        updateErrorState.run();
    }

    /**
     * Installs floating label behavior for a PasswordField / visible TextField pair with eye toggle button.
     */
    public static void installPassword(StackPane wrapper, PasswordField masked, TextField visible,
                                       Button eyeBtn, Label label, String originalPrompt) {
        if (wrapper == null || masked == null || label == null) return;

        if (!wrapper.getStyleClass().contains("floating-field-wrapper")) {
            wrapper.getStyleClass().add("floating-field-wrapper");
        }
        if (!masked.getStyleClass().contains("floating-field-control")) {
            masked.getStyleClass().add("floating-field-control");
        }
        if (visible != null && !visible.getStyleClass().contains("floating-field-control")) {
            visible.getStyleClass().add("floating-field-control");
        }

        final boolean lavender = wrapper.getStyleClass().contains("lavender-input-wrapper");
        final double topInset = lavender ? 8.0 : 7.0;
        final double leftInset = lavender ? 18.0 : 12.0;

        Region outline = findOrCreateOutline(wrapper);
        Region titleBackdrop = lavender ? createTitleBackdrop(wrapper) : null;

        final String prompt = originalPrompt != null ? originalPrompt : (masked.getPromptText() != null ? masked.getPromptText() : "");

        label.setLabelFor(masked);
        label.setMouseTransparent(true);
        label.setManaged(false); // Unmanaged so StackPane doesn't center it in the middle
        masked.setAlignment(Pos.CENTER_LEFT);
        if (visible != null) {
            visible.setAlignment(Pos.CENTER_LEFT);
        }

        // Explicit layout and positioning for unmanaged label and outline
        Runnable doLayout = () -> {
            double w = wrapper.getWidth();
            double h = wrapper.getHeight();
            if (w <= 0 || h <= 0) return;

            double effTop = topInset;
            double effH = Math.max(0.0, h - effTop);
            double effW = w;

            outline.resizeRelocate(0, effTop, effW, effH);

            boolean focused = masked.isFocused() || (visible != null && visible.isFocused());
            boolean hasVal = (masked.getText() != null && !masked.getText().isEmpty())
                    || (visible != null && visible.getText() != null && !visible.getText().isEmpty());
            boolean shouldFloat = lavender || focused || hasVal;

            double lblW = Math.max(label.prefWidth(-1), 32.0);
            double lblH = Math.max(label.prefHeight(-1), 16.0);
            double lblX = leftInset;
            double lblY;

            if (shouldFloat) {
                // Centered vertically on the top border line (effTop)
                lblY = effTop - (lblH / 2.0);
            } else {
                lblY = effTop + (effH - lblH) / 2.0;
            }

            label.resizeRelocate(lblX, lblY, lblW, lblH);
            if (titleBackdrop != null) {
                titleBackdrop.resizeRelocate(lblX - 4.0, lblY - 1.0, lblW + 8.0, lblH + 2.0);
            }
            updateNotchClip(outline, label, shouldFloat);
        };

        Runnable updateState = () -> {
            boolean focused = masked.isFocused() || (visible != null && visible.isFocused());
            boolean hasVal = (masked.getText() != null && !masked.getText().isEmpty())
                    || (visible != null && visible.getText() != null && !visible.getText().isEmpty());
            boolean shouldFloat = lavender || focused || hasVal;
            if (lavender) wrapper.pseudoClassStateChanged(EMPTY_VALUE_PSEUDO, !hasVal);

            label.setVisible(shouldFloat);

            wrapper.pseudoClassStateChanged(FOCUSED_PSEUDO, focused);
            wrapper.pseudoClassStateChanged(FLOATING_PSEUDO, shouldFloat);
            outline.pseudoClassStateChanged(FOCUSED_PSEUDO, focused);
            outline.pseudoClassStateChanged(FLOATING_PSEUDO, shouldFloat);

            if (focused) {
                if (!wrapper.getStyleClass().contains("field-focused")) wrapper.getStyleClass().add("field-focused");
                if (!outline.getStyleClass().contains("field-focused")) outline.getStyleClass().add("field-focused");
            } else {
                wrapper.getStyleClass().remove("field-focused");
                outline.getStyleClass().remove("field-focused");
            }

            if (shouldFloat) {
                if (!wrapper.getStyleClass().contains("has-floating-label")) wrapper.getStyleClass().add("has-floating-label");
                if (!masked.getStyleClass().contains("has-floating-label")) masked.getStyleClass().add("has-floating-label");
                if (visible != null && !visible.getStyleClass().contains("has-floating-label")) visible.getStyleClass().add("has-floating-label");
            } else {
                wrapper.getStyleClass().remove("has-floating-label");
                masked.getStyleClass().remove("has-floating-label");
                if (visible != null) visible.getStyleClass().remove("has-floating-label");
            }

            // Explanatory prompt handling
            String targetPrompt = shouldFloat ? prompt : label.getText();
            if (!masked.promptTextProperty().isBound()) {
                masked.setPromptText(targetPrompt);
            }
            if (visible != null && !visible.promptTextProperty().isBound()) {
                visible.setPromptText(targetPrompt);
            }

            doLayout.run();
        };

        // Error state updater for password pair (masked and visible)
        Runnable updateErrorState = () -> {
            boolean hasError = masked.getStyleClass().contains("field-error")
                    || masked.getStyleClass().contains("error")
                    || masked.getPseudoClassStates().stream().anyMatch(p -> "error".equalsIgnoreCase(p.getPseudoClassName()) || "field-error".equalsIgnoreCase(p.getPseudoClassName()))
                    || (visible != null && (visible.getStyleClass().contains("field-error")
                            || visible.getStyleClass().contains("error")
                            || visible.getPseudoClassStates().stream().anyMatch(p -> "error".equalsIgnoreCase(p.getPseudoClassName()) || "field-error".equalsIgnoreCase(p.getPseudoClassName()))));

            wrapper.pseudoClassStateChanged(ERROR_PSEUDO, hasError);
            wrapper.pseudoClassStateChanged(FIELD_ERROR_PSEUDO, hasError);
            outline.pseudoClassStateChanged(ERROR_PSEUDO, hasError);
            outline.pseudoClassStateChanged(FIELD_ERROR_PSEUDO, hasError);
            label.pseudoClassStateChanged(ERROR_PSEUDO, hasError);
            label.pseudoClassStateChanged(FIELD_ERROR_PSEUDO, hasError);
        };

        masked.disableProperty().addListener((obs, o, n) -> wrapper.setDisable(n));
        masked.focusedProperty().addListener((obs, o, n) -> updateState.run());
        masked.textProperty().addListener((obs, o, n) -> updateState.run());
        masked.getStyleClass().addListener((ListChangeListener<String>) c -> updateErrorState.run());

        if (visible != null) {
            visible.focusedProperty().addListener((obs, o, n) -> updateState.run());
            visible.textProperty().addListener((obs, o, n) -> updateState.run());
            visible.getStyleClass().addListener((ListChangeListener<String>) c -> updateErrorState.run());
        }

        label.widthProperty().addListener((obs, o, n) -> doLayout.run());
        label.heightProperty().addListener((obs, o, n) -> doLayout.run());
        wrapper.widthProperty().addListener((obs, o, n) -> doLayout.run());
        wrapper.heightProperty().addListener((obs, o, n) -> doLayout.run());
        wrapper.layoutBoundsProperty().addListener((obs, o, n) -> doLayout.run());

        label.toFront();
        if (eyeBtn != null) {
            eyeBtn.toFront();
        }

        updateState.run();
        updateErrorState.run();
    }

    public static Region getOutlineRegion(StackPane wrapper) {
        if (wrapper == null) return null;
        if (wrapper instanceof FloatingFieldWrapper ffw) {
            return ffw.getOutlineRegion();
        }
        for (Node child : wrapper.getChildren()) {
            if (child.getStyleClass().contains("floating-field-outline")) {
                return (Region) child;
            }
        }
        return null;
    }

    private static Region createTitleBackdrop(StackPane wrapper) {
        Region backdrop = new Region();
        backdrop.getStyleClass().add("lavender-title-backdrop");
        backdrop.setManaged(false);
        backdrop.setMouseTransparent(true);
        backdrop.setEffect(new GaussianBlur(3.0));
        wrapper.getChildren().add(backdrop);
        return backdrop;
    }

    private static Region findOrCreateOutline(StackPane wrapper) {
        for (Node child : wrapper.getChildren()) {
            if (child.getStyleClass().contains("floating-field-outline")) {
                return (Region) child;
            }
        }
        Region outline = new Region();
        outline.getStyleClass().add("floating-field-outline");
        outline.setMouseTransparent(true);
        outline.setManaged(false); // Unmanaged so it doesn't inflate parent StackPane
        if (wrapper.getStyleClass().contains("lavender-input-wrapper")) {
            outline.getStyleClass().add("lavender-outline");
        }
        wrapper.getChildren().add(0, outline);
        return outline;
    }

    private static boolean hasValue(Control control) {
        if (control instanceof TextInputControl tic) {
            return tic.getText() != null && !tic.getText().isEmpty();
        } else if (control instanceof ComboBox<?> cb) {
            Object v = cb.getValue();
            if (v == null) return false;
            String s = v.toString().trim();
            return !s.isEmpty() && !"Giới tính".equalsIgnoreCase(s);
        } else if (control instanceof DatePicker dp) {
            if (dp.getValue() != null) return true;
            if (dp.getEditor() != null && dp.getEditor().getText() != null) {
                return !dp.getEditor().getText().trim().isEmpty();
            }
            return false;
        }
        return false;
    }

    private static void updateNotchClip(Region outline, Label label, boolean floating) {
        if (!floating || outline == null || label == null) {
            if (outline != null) outline.setClip(null);
            return;
        }

        double w = outline.getWidth();
        double h = outline.getHeight();
        if (w <= 0 || h <= 0) return;

        double labelX = label.getLayoutX();
        if (labelX <= 0) {
            labelX = label.getBoundsInParent().getMinX();
        }
        if (labelX <= 0) {
            labelX = 18.0; // fallback to standard left inset
        }

        double labelW = Math.max(label.getWidth(), label.prefWidth(-1));
        if (labelW <= 0) labelW = 40.0;

        double notchMargin = 5.0;
        double notchX = Math.max(0.0, labelX - notchMargin);
        double notchW = labelW + (notchMargin * 2.0);

        Rectangle outer = new Rectangle(-10.0, -10.0, w + 20.0, h + 20.0);
        Rectangle cutout = new Rectangle(notchX, -10.0, notchW, 10.0 + 6.0);
        Shape notchClip = Shape.subtract(outer, cutout);
        outline.setClip(notchClip);
    }
}
