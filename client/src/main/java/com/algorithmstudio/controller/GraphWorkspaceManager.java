package com.algorithmstudio.controller;

import com.algorithmstudio.util.IconHelper;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Manages the multi-workspace lifecycle for the Shortest Path (Graph) module:
 * - Shell topbar tab bar integration at ~x34%
 * - Max 3 workspaces limit; disabled + button with explanatory tooltip at 3
 * - Stable sequential naming ("Graph 1", "Graph 2", etc.) avoiding duplicates
 * - At least one workspace always; hides close button when only one
 * - Selects adjacent workspace on closing active
 * - Blocks switching and creation during active modal overlays
 * - Preserves independent controllers, views, canvas layouts and worker threads
 * - Retains state across application navigation without disk persistence
 * - Cleans and disposes all workspaces on application shell teardown
 */
public class GraphWorkspaceManager {

    public static final int MAX_WORKSPACES = 3;

    private final MainController mainController;
    private final StackPane contentArea;
    private final StackPane graphContainer;
    private final HBox tabsBar;
    private final HBox tabsContainer;
    private final Button btnAddWorkspace;
    private final Node btnAddWorkspaceWrapper;

    private final ObservableList<GraphWorkspace> workspaces = FXCollections.observableArrayList();
    private final ObjectProperty<GraphWorkspace> activeWorkspace = new SimpleObjectProperty<>();

    private int nextSequence = 1;
    private boolean disposed = false;
    private javafx.util.Callback<Class<?>, Object> controllerFactory;

    public GraphWorkspaceManager(MainController mainController,
                                 StackPane contentArea,
                                 HBox tabsBar,
                                 HBox tabsContainer,
                                 Button btnAddWorkspace) {
        this(mainController, contentArea, tabsBar, tabsContainer, btnAddWorkspace, null);
    }

    public GraphWorkspaceManager(MainController mainController,
                                 StackPane contentArea,
                                 HBox tabsBar,
                                 HBox tabsContainer,
                                 Button btnAddWorkspace,
                                 Node btnAddWorkspaceWrapper) {
        this.mainController = mainController;
        this.contentArea = contentArea;
        this.tabsBar = tabsBar;
        this.tabsContainer = tabsContainer;
        this.btnAddWorkspace = btnAddWorkspace;
        this.btnAddWorkspaceWrapper = btnAddWorkspaceWrapper;

        // Container holding all workspace views in contentArea
        this.graphContainer = new StackPane();
        this.graphContainer.getStyleClass().add("graph-workspaces-container");
        this.graphContainer.setVisible(false);
        this.graphContainer.setManaged(false);

        // Setup trailing + button
        if (this.btnAddWorkspace != null) {
            this.btnAddWorkspace.setGraphic(IconHelper.createIcon("plus", 12, "icon-tab-add"));
            this.btnAddWorkspace.setOnAction(e -> {
                if (!isSwitchBlocked()) {
                    createWorkspace(null);
                }
            });
        }

        updateAddButtonState();
    }

    public void setControllerFactory(javafx.util.Callback<Class<?>, Object> controllerFactory) {
        this.controllerFactory = controllerFactory;
    }

    public javafx.util.Callback<Class<?>, Object> getControllerFactory() {
        return controllerFactory;
    }

    public boolean isDisposed() {
        return disposed;
    }

    public synchronized void ensureInitialWorkspace() {
        if (disposed) return;
        if (workspaces.isEmpty()) {
            createWorkspaceInternal("Graph 1", true);
        }
    }

    public String generateNextTitle() {
        while (true) {
            String candidate = "Graph " + (nextSequence++);
            boolean exists = workspaces.stream().anyMatch(w -> w.getTitle().equalsIgnoreCase(candidate));
            if (!exists) {
                return candidate;
            }
        }
    }

    public synchronized GraphWorkspace createWorkspace(String requestedTitle) {
        if (disposed || isSwitchBlocked()) {
            return null;
        }
        return createWorkspaceInternal(requestedTitle, false);
    }

    private synchronized GraphWorkspace createWorkspaceInternal(String requestedTitle, boolean isInitialBootstrap) {
        if (disposed || workspaces.size() >= MAX_WORKSPACES) {
            return null;
        }

        String title = (requestedTitle != null && !requestedTitle.isBlank())
                ? requestedTitle.trim()
                : generateNextTitle();

        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
            if (controllerFactory != null) {
                loader.setControllerFactory(controllerFactory);
            }
            Node viewNode = loader.load();
            GraphController controller = loader.getController();
            if (controller != null && mainController != null) {
                controller.setMainController(mainController);
            }

            String wsId = "ws-" + System.nanoTime();
            GraphWorkspace workspace = new GraphWorkspace(wsId, title, viewNode, controller, this);

            workspaces.add(workspace);
            graphContainer.getChildren().add(viewNode);
            tabsContainer.getChildren().add(workspace.getTabNode());

            updateCloseButtonsVisibility();
            updateAddButtonState();

            if (isInitialBootstrap) {
                selectWorkspaceInternal(workspace, true);
            } else {
                selectWorkspace(workspace);
            }
            return workspace;
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    public synchronized void closeWorkspace(GraphWorkspace workspace) {
        closeWorkspace(workspace, false);
    }

    public synchronized boolean closeWorkspace(GraphWorkspace workspace, boolean isUserClose) {
        if (disposed || workspace == null || workspaces.size() <= 1) {
            return false;
        }
        if (isSwitchBlocked()) {
            return false;
        }

        GraphController ctrl = workspace.getController();
        if (isUserClose && ctrl != null && ctrl.getDatasetCoordinator() != null && ctrl.getDatasetCoordinator().hasUnsavedChanges()) {
            if (!ctrl.isSuppressAlertsForTesting()) {
                javafx.stage.Window owner = workspace.getTabNode() != null && workspace.getTabNode().getScene() != null
                        ? workspace.getTabNode().getScene().getWindow() : null;
                if (owner != null && owner.isShowing()) {
                    javafx.scene.control.Alert confirm = com.algorithmstudio.util.DialogHelper.createConfirmation(
                            "Xác nhận đóng tab",
                            "Thay đổi chưa lưu",
                            "Không gian làm việc '" + workspace.getTitle() + "' có thay đổi chưa được lưu lên máy chủ. Bạn có chắc muốn đóng và hủy bỏ thay đổi?",
                            "Đóng tab",
                            true,
                            owner
                    );
                    java.util.Optional<javafx.scene.control.ButtonType> result = confirm.showAndWait();
                    if (result.isEmpty() || result.get().getButtonData() != javafx.scene.control.ButtonBar.ButtonData.OK_DONE) {
                        return false;
                    }
                }
            }
        }

        int index = workspaces.indexOf(workspace);
        if (index < 0) {
            return false;
        }

        boolean wasActive = (workspace == activeWorkspace.get());

        // Dispose closed controller (stops executor, cancels tasks, disposes canvas, unbinds listeners)
        workspace.dispose();

        graphContainer.getChildren().remove(workspace.getViewNode());
        tabsContainer.getChildren().remove(workspace.getTabNode());
        workspaces.remove(workspace);

        if (wasActive && !workspaces.isEmpty()) {
            // Select adjacent workspace: right adjacent if available, left adjacent if closing the last tab
            int nextIndex = Math.min(index, workspaces.size() - 1);
            selectWorkspace(workspaces.get(nextIndex));
        }

        updateCloseButtonsVisibility();
        updateAddButtonState();
        return true;
    }

    public synchronized void selectWorkspace(GraphWorkspace workspace) {
        selectWorkspaceInternal(workspace, false);
    }

    private synchronized void selectWorkspaceInternal(GraphWorkspace workspace, boolean force) {
        if (disposed || workspace == null || !workspaces.contains(workspace)) {
            return;
        }
        if (!force && isSwitchBlocked()) {
            return;
        }

        GraphWorkspace prev = activeWorkspace.get();
        if (prev == workspace) {
            workspace.setActive(true);
            return;
        }

        if (prev != null) {
            prev.setActive(false);
        }

        activeWorkspace.set(workspace);
        workspace.setActive(true);

        if (mainController != null) {
            mainController.onActiveGraphWorkspaceChanged(workspace.getController());
        }
    }

    public void selectPreviousWorkspace(GraphWorkspace current) {
        int index = workspaces.indexOf(current);
        if (index > 0) {
            GraphWorkspace target = workspaces.get(index - 1);
            selectWorkspace(target);
            target.getTabNode().requestFocus();
        }
    }

    public void selectNextWorkspace(GraphWorkspace current) {
        int index = workspaces.indexOf(current);
        if (index >= 0 && index < workspaces.size() - 1) {
            GraphWorkspace target = workspaces.get(index + 1);
            selectWorkspace(target);
            target.getTabNode().requestFocus();
        }
    }

    public void updateCloseButtonsVisibility() {
        boolean showClose = workspaces.size() > 1;
        for (GraphWorkspace ws : workspaces) {
            ws.setCloseVisible(showClose);
        }
    }

    public void updateAddButtonState() {
        if (btnAddWorkspace == null) return;
        boolean atMax = workspaces.size() >= MAX_WORKSPACES;
        btnAddWorkspace.setDisable(atMax);
        String tipText = atMax
                ? "Tối đa 3 không gian làm việc đồng thời"
                : "Thêm không gian làm việc đồ thị mới";
        Tooltip tip = new Tooltip(tipText);
        btnAddWorkspace.setTooltip(tip);
        if (btnAddWorkspaceWrapper != null) {
            Tooltip.install(btnAddWorkspaceWrapper, tip);
        }
    }

    public boolean isSwitchBlocked() {
        return mainController != null && mainController.isWorkspaceSwitchBlocked();
    }

    public void setTabsBarVisible(boolean visible) {
        if (tabsBar != null) {
            tabsBar.setVisible(visible);
            tabsBar.setManaged(visible);
        }
    }

    public void setSwitchingBlocked(boolean blocked) {
        if (tabsBar != null) {
            tabsBar.setDisable(blocked);
        }
    }

    public GraphController getActiveController() {
        GraphWorkspace active = activeWorkspace.get();
        return active != null ? active.getController() : null;
    }

    public GraphWorkspace getActiveWorkspace() {
        return activeWorkspace.get();
    }

    public ObjectProperty<GraphWorkspace> activeWorkspaceProperty() {
        return activeWorkspace;
    }

    public ObservableList<GraphWorkspace> getWorkspaces() {
        return workspaces;
    }

    public StackPane getGraphContainer() {
        return graphContainer;
    }

    public HBox getTabsBar() {
        return tabsBar;
    }

    public HBox getTabsContainer() {
        return tabsContainer;
    }

    public Button getBtnAddWorkspace() {
        return btnAddWorkspace;
    }

    public synchronized void disposeAll() {
        if (disposed) return;
        disposed = true;
        List<GraphWorkspace> toDispose = new ArrayList<>(workspaces);
        for (GraphWorkspace ws : toDispose) {
            ws.dispose();
        }
        workspaces.clear();
        graphContainer.getChildren().clear();
        tabsContainer.getChildren().clear();
        activeWorkspace.set(null);
    }
}
