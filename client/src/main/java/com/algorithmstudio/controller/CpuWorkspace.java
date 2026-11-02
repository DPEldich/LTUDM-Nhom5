package com.algorithmstudio.controller;

import com.algorithmstudio.util.IconHelper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;

/**
 * Encapsulates an internal CPU Scheduling workspace (CPU-MULTIWINDOW-01):
 * - Own FXML view root and CpuController instance
 * - Tab UI in shell topbar with active/inactive states
 * - In-place double-click rename (Enter saves, Escape cancels, rejects empty names)
 * - Ellipsis with full tooltip for long titles
 * - Accessible keyboard navigation and focus
 * - Independent lifecycle, processes, algorithm params, and worker execution state
 */
public class CpuWorkspace {

    private final String id;
    private final StringProperty title = new SimpleStringProperty();
    private final Node viewNode;
    private final CpuController controller;
    private final CpuWorkspaceManager manager;

    // Tab UI Elements
    private final HBox tabNode;
    private final Label lblTitle;
    private final TextField txtRename;
    private final Button btnClose;
    private final Tooltip tooltip;

    private boolean editing = false;

    public CpuWorkspace(String id, String initialTitle, Node viewNode, CpuController controller, CpuWorkspaceManager manager) {
        this.id = id;
        this.title.set(initialTitle != null ? initialTitle.trim() : "CPU");
        this.viewNode = viewNode;
        this.controller = controller;
        this.manager = manager;

        this.tabNode = new HBox();
        this.tabNode.setAlignment(Pos.CENTER_LEFT);
        this.tabNode.setSpacing(6);
        this.tabNode.getStyleClass().addAll("cpu-tab", "graph-tab");
        this.tabNode.setFocusTraversable(true);
        this.tabNode.setAccessibleRole(AccessibleRole.TAB_ITEM);
        this.tabNode.setAccessibleText("Tab " + this.title.get());
        this.tabNode.setMinWidth(55);
        this.tabNode.setMaxWidth(150);

        this.lblTitle = new Label(this.title.get());
        this.lblTitle.getStyleClass().addAll("cpu-tab-title", "graph-tab-title");
        this.lblTitle.setMinWidth(30);
        this.lblTitle.setMaxWidth(110);
        this.lblTitle.setTextOverrun(OverrunStyle.ELLIPSIS);
        HBox.setHgrow(this.lblTitle, javafx.scene.layout.Priority.ALWAYS);

        this.tooltip = new Tooltip(this.title.get());
        Tooltip.install(tabNode, tooltip);

        this.txtRename = new TextField(this.title.get());
        this.txtRename.getStyleClass().addAll("cpu-tab-rename-input", "graph-tab-rename-input");
        this.txtRename.setVisible(false);
        this.txtRename.setManaged(false);
        this.txtRename.setMinWidth(40);
        this.txtRename.setPrefWidth(110);
        this.txtRename.setMaxWidth(130);
        this.txtRename.addEventFilter(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getClickCount() == 2) {
                // Word selection double-click inside rename field must not bubble to tabNode
                e.consume();
            }
        });
        HBox.setHgrow(this.txtRename, javafx.scene.layout.Priority.ALWAYS);

        this.btnClose = new Button();
        this.btnClose.getStyleClass().addAll("cpu-tab-close-btn", "graph-tab-close-btn");
        this.btnClose.setGraphic(IconHelper.createIcon("x", 10, "icon-tab-close"));
        this.btnClose.setAccessibleText("Đóng tab " + this.title.get());
        this.btnClose.setTooltip(new Tooltip("Đóng tab"));
        this.btnClose.setFocusTraversable(false);
        this.btnClose.setMinWidth(Button.USE_PREF_SIZE);
        this.btnClose.addEventFilter(MouseEvent.MOUSE_CLICKED, javafx.event.Event::consume);
        this.btnClose.setOnAction(e -> {
            e.consume();
            if (manager != null) {
                if (manager.isSwitchBlocked()) return;
                manager.closeWorkspace(this, true);
            }
        });

        // Tab click interactions (ignore clicks originating from rename input or close button)
        this.tabNode.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                javafx.event.EventTarget target = e.getTarget();
                if (target == btnClose || target == txtRename || isChildOf(target, txtRename) || isChildOf(target, btnClose)) {
                    return;
                }
                if (e.getClickCount() == 2) {
                    if (manager == null || !manager.isSwitchBlocked()) {
                        startRename();
                    }
                } else if (e.getClickCount() == 1) {
                    if (!editing && manager != null) {
                        manager.selectWorkspace(this);
                    }
                }
            }
        });

        // Accessible keyboard navigation
        this.tabNode.setOnKeyPressed(e -> {
            if (editing) return;
            if (e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.ENTER) {
                if (manager != null) {
                    manager.selectWorkspace(this);
                }
                e.consume();
            } else if (e.getCode() == KeyCode.F2) {
                if (manager == null || !manager.isSwitchBlocked()) {
                    startRename();
                }
                e.consume();
            } else if (e.getCode() == KeyCode.LEFT) {
                if (manager != null) {
                    manager.selectPreviousWorkspace(this);
                }
                e.consume();
            } else if (e.getCode() == KeyCode.RIGHT) {
                if (manager != null) {
                    manager.selectNextWorkspace(this);
                }
                e.consume();
            } else if (e.getCode() == KeyCode.DELETE || (e.isShortcutDown() && e.getCode() == KeyCode.W)) {
                if (manager != null && !manager.isSwitchBlocked() && manager.getWorkspaces().size() > 1) {
                    manager.closeWorkspace(this, true);
                }
                e.consume();
            }
        });

        // Rename input keyboard handling
        this.txtRename.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                commitRename(true);
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                cancelRename();
                e.consume();
            }
        });

        this.txtRename.focusedProperty().addListener((obs, oldV, isFocused) -> {
            if (!isFocused && editing) {
                // Focus loss: commit new name if valid, but do NOT steal focus back to tabNode
                commitRename(false);
            }
        });

        this.tabNode.getChildren().addAll(lblTitle, txtRename, btnClose);
    }

    private boolean isChildOf(javafx.event.EventTarget target, Node parent) {
        if (!(target instanceof Node)) return false;
        Node node = (Node) target;
        while (node != null) {
            if (node == parent) return true;
            node = node.getParent();
        }
        return false;
    }

    public void startRename() {
        if (editing) return;
        editing = true;
        txtRename.setText(getTitle());
        lblTitle.setVisible(false);
        lblTitle.setManaged(false);
        txtRename.setVisible(true);
        txtRename.setManaged(true);
        txtRename.selectAll();
        txtRename.requestFocus();
    }

    public void commitRename() {
        commitRename(true);
    }

    public void commitRename(boolean restoreFocus) {
        if (!editing) return;
        String newName = txtRename.getText() != null ? txtRename.getText().trim() : "";
        if (!newName.isEmpty()) {
            setTitle(newName);
        } else {
            // Reject empty name: restore current title
            txtRename.setText(getTitle());
        }
        stopEditing(restoreFocus);
    }

    public void cancelRename() {
        if (!editing) return;
        txtRename.setText(getTitle());
        stopEditing(true);
    }

    private void stopEditing(boolean restoreFocus) {
        editing = false;
        txtRename.setVisible(false);
        txtRename.setManaged(false);
        lblTitle.setVisible(true);
        lblTitle.setManaged(true);
        if (restoreFocus) {
            tabNode.requestFocus();
        }
    }

    public void setTitle(String newTitle) {
        String safeTitle = newTitle != null ? newTitle.trim() : "";
        if (safeTitle.isEmpty()) return;
        this.title.set(safeTitle);
        this.lblTitle.setText(safeTitle);
        this.tooltip.setText(safeTitle);
        this.btnClose.setAccessibleText("Đóng tab " + safeTitle);
        this.tabNode.setAccessibleText("Tab " + safeTitle);
    }

    public String getTitle() {
        return title.get();
    }

    public StringProperty titleProperty() {
        return title;
    }

    public String getId() {
        return id;
    }

    public Node getViewNode() {
        return viewNode;
    }

    public CpuController getController() {
        return controller;
    }

    public HBox getTabNode() {
        return tabNode;
    }

    public Label getLblTitle() {
        return lblTitle;
    }

    public TextField getTxtRename() {
        return txtRename;
    }

    public Button getCloseButton() {
        return btnClose;
    }

    public Tooltip getTooltip() {
        return tooltip;
    }

    public boolean isEditing() {
        return editing;
    }

    public void setActive(boolean active) {
        tabNode.getStyleClass().removeAll("cpu-tab-active", "graph-tab-active");
        if (active) {
            tabNode.getStyleClass().addAll("cpu-tab-active", "graph-tab-active");
        }
        viewNode.setVisible(active);
        viewNode.setManaged(active);
    }

    public void setCloseVisible(boolean visible) {
        btnClose.setVisible(visible);
        btnClose.setManaged(visible);
    }

    public void dispose() {
        if (controller != null) {
            controller.dispose();
        }
    }
}
