package com.algorithmstudio.component;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;

/**
 * Custom container providing an outlined floating label with a real gap notch cutout
 * (shape subtraction clip) around input controls (UI-FLOAT-COLLAPSE-20261028).
 *
 * Requirements:
 * - Empty unfocused: label in field as placeholder.
 * - Focused even empty OR populated even unfocused: small readable label centered on top border
 *   with a real gap, no border through letters.
 * - Empty after blur returns inside.
 * - Value vertically centered (Pos.CENTER_LEFT) instead of pushed down by 24px padding.
 * - Support TextField, PasswordField, ComboBox, DatePicker, TextArea, and composite editors.
 * - Handles translucent/gradient backgrounds without mismatched opaque patches.
 * - Propagates field-error/error validation state to outline and label.
 */
public class FloatingFieldWrapper extends StackPane {

    private static final PseudoClass FOCUSED_PSEUDO = PseudoClass.getPseudoClass("field-focused");
    private static final PseudoClass FLOATING_PSEUDO = PseudoClass.getPseudoClass("has-floating-label");
    private static final PseudoClass ERROR_PSEUDO = PseudoClass.getPseudoClass("error");
    private static final PseudoClass FIELD_ERROR_PSEUDO = PseudoClass.getPseudoClass("field-error");

    private final Region outlineRegion = new Region();
    private Node contentNode;
    private Control control;
    private Label floatingLabel;
    private Node trailingNode;
    private String labelText;
    private String explanatoryPrompt;

    private final BooleanProperty floatingProperty = new SimpleBooleanProperty(false);
    private boolean isLavenderAuth = false;

    // Top inset providing headroom so floating label centered on top border does not clip
    private double topInset = 7.0;
    private double leftInset = 16.0;

    public FloatingFieldWrapper() {
        initWrapper();
    }

    public FloatingFieldWrapper(Control control, String labelText) {
        this(control, labelText, null);
    }

    public FloatingFieldWrapper(Control control, String labelText, String explanatoryPrompt) {
        initWrapper();
        this.contentNode = control;
        this.control = control;
        attach(control, labelText, explanatoryPrompt, null);
    }

    public FloatingFieldWrapper(Region surface, Control innerControl, String labelText) {
        initWrapper();
        this.contentNode = surface;
        this.control = innerControl != null ? innerControl : (surface instanceof Control c ? c : null);
        attach(this.control, labelText, null, null);
    }

    private void initWrapper() {
        setAlignment(Pos.CENTER_LEFT);
        getStyleClass().add("floating-field-wrapper");

        outlineRegion.getStyleClass().add("floating-field-outline");
        outlineRegion.setMouseTransparent(true);
        outlineRegion.setManaged(false);

        // Recompute notch clip on outline resize
        outlineRegion.widthProperty().addListener((obs, o, n) -> updateNotchClip());
        outlineRegion.heightProperty().addListener((obs, o, n) -> updateNotchClip());
    }

    public void attach(Control ctrl, String text, String prompt, Label existingLabel) {
        this.control = ctrl;
        if (this.contentNode == null) {
            this.contentNode = ctrl;
        }
        this.labelText = text != null ? text.trim() : "";
        this.explanatoryPrompt = prompt;

        if (existingLabel != null) {
            this.floatingLabel = existingLabel;
        } else {
            this.floatingLabel = new Label(this.labelText);
        }

        this.floatingLabel.getStyleClass().add("floating-field-label");
        this.floatingLabel.setMouseTransparent(true);
        if (control != null) {
            this.floatingLabel.setLabelFor(control);
        }
        this.floatingLabel.setManaged(false);

        // Control accessibility
        if (control != null && (control.getAccessibleText() == null || control.getAccessibleText().isEmpty())) {
            control.setAccessibleText(this.labelText);
        }

        // Determine if this is a lavender auth field or standard form field
        detectLavenderMode();

        // Save original prompt if not explicitly given
        if (this.explanatoryPrompt == null && control instanceof TextInputControl tic) {
            String existingPrompt = tic.getPromptText();
            if (existingPrompt != null && !existingPrompt.trim().isEmpty() && !existingPrompt.equalsIgnoreCase(labelText)) {
                this.explanatoryPrompt = existingPrompt;
            }
        }

        // Setup children
        if (!getChildren().contains(outlineRegion)) {
            getChildren().add(outlineRegion);
        }
        if (contentNode != null && !getChildren().contains(contentNode)) {
            getChildren().add(contentNode);
        } else if (control != null && !getChildren().contains(control)) {
            getChildren().add(control);
        }
        if (!getChildren().contains(floatingLabel)) {
            getChildren().add(floatingLabel);
        }

        // Configure control styles: outline takes border, control centers value
        if (contentNode != null && !contentNode.getStyleClass().contains("floating-field-control")) {
            contentNode.getStyleClass().add("floating-field-control");
        }
        if (control != null) {
            if (!control.getStyleClass().contains("floating-field-control")) {
                control.getStyleClass().add("floating-field-control");
            }
            if (control instanceof TextField tf) {
                tf.setAlignment(Pos.CENTER_LEFT);
            }
        }

        setupListeners();
        updateFloatingState(false);
        updateErrorState();
    }

    public void setTrailingNode(Node node) {
        if (this.trailingNode != null) {
            getChildren().remove(this.trailingNode);
        }
        this.trailingNode = node;
        if (node != null && !getChildren().contains(node)) {
            getChildren().add(node);
            node.toFront();
        }
        requestLayout();
    }

    private void detectLavenderMode() {
        boolean lavender = getStyleClass().contains("lavender-input-wrapper")
                || (control != null && control.getStyleClass().stream().anyMatch(c -> c.contains("lavender")))
                || (contentNode != null && contentNode.getStyleClass().stream().anyMatch(c -> c.contains("lavender")));
        if (lavender) {
            this.isLavenderAuth = true;
            this.topInset = 6.0;
            this.leftInset = 18.0;
            outlineRegion.getStyleClass().add("lavender-outline");
            floatingLabel.getStyleClass().add("lavender-floating-label");
        } else {
            this.topInset = 7.0;
            this.leftInset = 12.0;
        }
    }

    private void setupListeners() {
        Node target = control != null ? control : contentNode;
        if (target == null) return;

        // Focus listener
        target.focusedProperty().addListener((obs, o, isFocused) -> {
            updateFloatingState(true);
        });
        if (contentNode != null && contentNode != target) {
            contentNode.focusedProperty().addListener((obs, o, isFocused) -> {
                updateFloatingState(true);
            });
        }

        // Value / text listeners
        if (control instanceof TextInputControl tic) {
            tic.textProperty().addListener((obs, o, n) -> {
                updateFloatingState(true);
            });
        } else if (control instanceof ComboBox<?> cb) {
            cb.valueProperty().addListener((obs, o, n) -> {
                updateFloatingState(true);
            });
        } else if (control instanceof DatePicker dp) {
            dp.valueProperty().addListener((obs, o, n) -> {
                updateFloatingState(true);
            });
            if (dp.getEditor() != null) {
                dp.getEditor().textProperty().addListener((obs, o, n) -> {
                    updateFloatingState(true);
                });
                dp.getEditor().focusedProperty().addListener((obs, o, n) -> {
                    updateFloatingState(true);
                });
            }
        }

        // Disabled listener
        if (control != null) {
            if (control.isDisable()) setDisable(true);
            control.disableProperty().addListener((obs, o, n) -> setDisable(n));
        }
        if (contentNode != null && contentNode != control) {
            if (contentNode.isDisable()) setDisable(true);
            contentNode.disableProperty().addListener((obs, o, n) -> setDisable(n));
        }

        // Style class listener for error propagation
        if (control != null) {
            control.getStyleClass().addListener((ListChangeListener<String>) c -> updateErrorState());
        }
        if (contentNode != null && contentNode != control) {
            contentNode.getStyleClass().addListener((ListChangeListener<String>) c -> updateErrorState());
        }
    }

    public void updateErrorState() {
        boolean hasError = (control != null && (
                control.getStyleClass().contains("field-error")
                || control.getStyleClass().contains("error")
                || control.getPseudoClassStates().stream().anyMatch(p -> "error".equalsIgnoreCase(p.getPseudoClassName()) || "field-error".equalsIgnoreCase(p.getPseudoClassName()))
        )) || (contentNode != null && (
                contentNode.getStyleClass().contains("field-error")
                || contentNode.getStyleClass().contains("error")
                || contentNode.getPseudoClassStates().stream().anyMatch(p -> "error".equalsIgnoreCase(p.getPseudoClassName()) || "field-error".equalsIgnoreCase(p.getPseudoClassName()))
        ));

        pseudoClassStateChanged(ERROR_PSEUDO, hasError);
        pseudoClassStateChanged(FIELD_ERROR_PSEUDO, hasError);
        outlineRegion.pseudoClassStateChanged(ERROR_PSEUDO, hasError);
        outlineRegion.pseudoClassStateChanged(FIELD_ERROR_PSEUDO, hasError);
        if (floatingLabel != null) {
            floatingLabel.pseudoClassStateChanged(ERROR_PSEUDO, hasError);
            floatingLabel.pseudoClassStateChanged(FIELD_ERROR_PSEUDO, hasError);
        }
    }

    public boolean hasValue() {
        if (control instanceof TextInputControl tic) {
            String t = tic.getText();
            return t != null && !t.isEmpty();
        } else if (control instanceof ComboBox<?> cb) {
            Object val = cb.getValue();
            if (val == null) return false;
            String s = val.toString().trim();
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

    private boolean isFieldFocused() {
        if (control != null && control.isFocused()) return true;
        if (contentNode != null && contentNode.isFocused()) return true;
        if (control instanceof DatePicker dp && dp.getEditor() != null && dp.getEditor().isFocused()) {
            return true;
        }
        return false;
    }

    public void updateFloatingState(boolean animate) {
        boolean focused = isFieldFocused();
        boolean populated = hasValue();
        boolean shouldFloat = focused || populated;

        floatingProperty.set(shouldFloat);

        // Update pseudo-classes and style classes
        pseudoClassStateChanged(FOCUSED_PSEUDO, focused);
        pseudoClassStateChanged(FLOATING_PSEUDO, shouldFloat);
        outlineRegion.pseudoClassStateChanged(FOCUSED_PSEUDO, focused);
        outlineRegion.pseudoClassStateChanged(FLOATING_PSEUDO, shouldFloat);

        if (focused) {
            if (!getStyleClass().contains("field-focused")) getStyleClass().add("field-focused");
            if (!outlineRegion.getStyleClass().contains("field-focused")) outlineRegion.getStyleClass().add("field-focused");
        } else {
            getStyleClass().remove("field-focused");
            outlineRegion.getStyleClass().remove("field-focused");
        }

        if (shouldFloat) {
            if (!getStyleClass().contains("has-floating-label")) getStyleClass().add("has-floating-label");
            if (control != null && !control.getStyleClass().contains("has-floating-label")) control.getStyleClass().add("has-floating-label");
        } else {
            getStyleClass().remove("has-floating-label");
            if (control != null) control.getStyleClass().remove("has-floating-label");
        }

        // Manage floating label visibility
        if (floatingLabel != null) {
            floatingLabel.setVisible(shouldFloat);
        }

        // Safe prompt text setting without touching bound properties
        safeSetPromptText(shouldFloat);

        updateNotchClip();
        requestLayout();
    }

    private void safeSetPromptText(boolean shouldFloat) {
        String prompt = shouldFloat ? (explanatoryPrompt != null ? explanatoryPrompt : "") : labelText;
        if (control instanceof TextInputControl tic) {
            if (!tic.promptTextProperty().isBound()) {
                tic.setPromptText(prompt);
            }
        } else if (control instanceof ComboBox<?> cb) {
            if (!cb.promptTextProperty().isBound()) {
                cb.setPromptText(prompt);
            }
        } else if (control instanceof DatePicker dp) {
            if (!dp.promptTextProperty().isBound()) {
                dp.setPromptText(prompt);
            }
        }
    }

    private void updateNotchClip() {
        if (!floatingProperty.get() || floatingLabel == null) {
            outlineRegion.setClip(null);
            return;
        }

        double outlineW = outlineRegion.getWidth();
        double outlineH = outlineRegion.getHeight();
        if (outlineW <= 0 || outlineH <= 0) return;

        double labelX = floatingLabel.getLayoutX();
        double labelW = Math.max(floatingLabel.getWidth(), floatingLabel.prefWidth(-1));
        if (labelW <= 0) labelW = 40.0;

        double notchMargin = 4.0;
        double notchX = Math.max(0.0, labelX - notchMargin);
        double notchW = labelW + (notchMargin * 2.0);

        Rectangle outer = new Rectangle(-10.0, -10.0, outlineW + 20.0, outlineH + 20.0);
        Rectangle cutout = new Rectangle(notchX, -10.0, notchW, 10.0 + 5.0);
        Shape notchClip = Shape.subtract(outer, cutout);
        outlineRegion.setClip(notchClip);
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) {
            super.layoutChildren();
            return;
        }

        Insets insets = getInsets();
        double padLeft = insets != null ? insets.getLeft() : 0.0;
        double padRight = insets != null ? insets.getRight() : 0.0;

        // Effective outline dimensions
        double effTop = topInset;
        double effH = Math.max(0.0, h - effTop);
        double effW = w;

        outlineRegion.resizeRelocate(0, effTop, effW, effH);

        // Trailing node layout (e.g. eye button)
        double trailingW = 0.0;
        if (trailingNode != null && trailingNode.isVisible()) {
            trailingW = trailingNode.prefWidth(-1);
            if (trailingW <= 0) trailingW = 36.0;
            double trH = trailingNode.prefHeight(-1);
            if (trH <= 0) trH = 32.0;
            double trX = w - trailingW - 8.0;
            double trY = effTop + (effH - trH) / 2.0;
            trailingNode.resizeRelocate(trX, trY, trailingW, trH);
        }

        // Content layout (Control or Region)
        Node content = contentNode != null ? contentNode : control;
        if (content != null) {
            content.resizeRelocate(0, effTop, effW, effH);
        }

        // Floating label layout: centered on top border line (effTop)
        if (floatingLabel != null) {
            double lblW = Math.max(floatingLabel.prefWidth(-1), 32.0);
            double lblH = Math.max(floatingLabel.prefHeight(-1), 16.0);

            double lblX = Math.max(leftInset, padLeft);
            double lblY;

            if (floatingProperty.get()) {
                // Centered vertically on the top border line
                lblY = effTop - (lblH / 2.0);
            } else {
                if (control instanceof TextArea) {
                    lblY = effTop + 8.0;
                } else {
                    // Inside the control, vertically centered like a placeholder
                    lblY = effTop + (effH - lblH) / 2.0;
                }
            }

            floatingLabel.resizeRelocate(lblX, lblY, lblW, lblH);
            updateNotchClip();
        }
    }

    @Override
    protected double computePrefHeight(double width) {
        Node node = contentNode != null ? contentNode : control;
        double baseH = node != null ? node.prefHeight(width) : 38.0;
        if (baseH <= 0) baseH = 38.0;
        return baseH + topInset;
    }

    @Override
    protected double computeMinHeight(double width) {
        Node node = contentNode != null ? contentNode : control;
        double baseH = node != null ? node.minHeight(width) : 32.0;
        return Math.max(baseH + topInset, 36.0);
    }

    public Control getControl() {
        return control;
    }

    public Node getContentNode() {
        return contentNode;
    }

    public Label getFloatingLabel() {
        return floatingLabel;
    }

    public Region getOutlineRegion() {
        return outlineRegion;
    }

    public BooleanProperty floatingProperty() {
        return floatingProperty;
    }

    public boolean isFloating() {
        return floatingProperty.get();
    }
}
