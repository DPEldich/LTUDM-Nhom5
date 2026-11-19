package com.algorithmstudio.controller;

import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.ResourceBundle;

public class DatasetsController implements Initializable {

    // --- Original 8 FXML bindings (Protected Contracts) ---
    @FXML private StackPane iconGraphDatasets;
    @FXML private StackPane iconCpuDatasets;

    @FXML private Button btnAddGraphDataset;
    @FXML private Button btnAddCpuDataset;

    @FXML private Button btnRunGraph1;
    @FXML private Button btnShareGraph2;

    @FXML private Button btnRunCpu1;
    @FXML private Button btnShareCpu2;

    // --- Modern Desktop Library FXML bindings ---
    @FXML private Label lblSummaryCount;
    @FXML private ToggleGroup filterToggleGroup;
    @FXML private ToggleButton filterAll;
    @FXML private ToggleButton filterGraph;
    @FXML private ToggleButton filterCpu;
    @FXML private TextField searchField;

    @FXML private VBox sectionGraph;
    @FXML private VBox sectionCpu;
    @FXML private HBox rowGraph1;
    @FXML private HBox rowGraph2;
    @FXML private HBox rowCpu1;
    @FXML private HBox rowCpu2;

    @FXML private StackPane iconRowGraph1;
    @FXML private StackPane iconRowGraph2;
    @FXML private StackPane iconRowCpu1;
    @FXML private StackPane iconRowCpu2;

    @FXML private VBox emptyStateBox;
    @FXML private StackPane emptyStateIcon;
    @FXML private Button btnResetFilter;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // 1. Group & Section Header Icons (Preserving original contract)
        if (iconGraphDatasets != null) {
            iconGraphDatasets.getChildren().setAll(IconHelper.createIcon("database", 16, "icon-info"));
        }
        if (iconCpuDatasets != null) {
            iconCpuDatasets.getChildren().setAll(IconHelper.createIcon("database", 16, "icon-success"));
        }

        // 2. Add Buttons (Preserving contract, secondary styling to avoid misleading persistence)
        if (btnAddGraphDataset != null) {
            btnAddGraphDataset.setGraphic(IconHelper.createIcon("plus", 13, "icon"));
            btnAddGraphDataset.setTooltip(new Tooltip("Thêm bộ dữ liệu đồ thị"));
            btnAddGraphDataset.setOnAction(e -> showNotice());
        }
        if (btnAddCpuDataset != null) {
            btnAddCpuDataset.setGraphic(IconHelper.createIcon("plus", 13, "icon"));
            btnAddCpuDataset.setTooltip(new Tooltip("Thêm bộ dữ liệu CPU"));
            btnAddCpuDataset.setOnAction(e -> showNotice());
        }

        // 3. Action Buttons on Rows (Preserving navigation & notices)
        if (btnRunGraph1 != null) {
            btnRunGraph1.setGraphic(IconHelper.createIcon("play", 13, "icon-white"));
            btnRunGraph1.setTooltip(new Tooltip("Mở không gian làm việc Đồ thị"));
            btnRunGraph1.setOnAction(e -> AppState.getInstance().navigateTo("graph"));
        }
        if (btnShareGraph2 != null) {
            btnShareGraph2.setGraphic(IconHelper.createIcon("share-2", 13, "icon"));
            btnShareGraph2.setTooltip(new Tooltip("Chia sẻ bộ dữ liệu"));
            btnShareGraph2.setOnAction(e -> showNotice());
        }

        if (btnRunCpu1 != null) {
            btnRunCpu1.setGraphic(IconHelper.createIcon("play", 13, "icon-white"));
            btnRunCpu1.setTooltip(new Tooltip("Mở không gian làm việc Lập lịch CPU"));
            btnRunCpu1.setOnAction(e -> AppState.getInstance().navigateTo("cpu"));
        }
        if (btnShareCpu2 != null) {
            btnShareCpu2.setGraphic(IconHelper.createIcon("share-2", 13, "icon"));
            btnShareCpu2.setTooltip(new Tooltip("Chia sẻ bộ dữ liệu"));
            btnShareCpu2.setOnAction(e -> showNotice());
        }

        // 4. Row Leading Icons
        if (iconRowGraph1 != null) {
            iconRowGraph1.getChildren().setAll(IconHelper.createIcon("route", 16, "icon-info"));
        }
        if (iconRowGraph2 != null) {
            iconRowGraph2.getChildren().setAll(IconHelper.createIcon("network", 16, "icon-info"));
        }
        if (iconRowCpu1 != null) {
            iconRowCpu1.getChildren().setAll(IconHelper.createIcon("cpu", 16, "icon-success"));
        }
        if (iconRowCpu2 != null) {
            iconRowCpu2.getChildren().setAll(IconHelper.createIcon("sliders-horizontal", 16, "icon-warning"));
        }

        // 5. Empty State & Reset
        if (emptyStateIcon != null) {
            emptyStateIcon.getChildren().setAll(IconHelper.createIcon("database", 24, "icon-muted"));
        }
        if (btnResetFilter != null) {
            btnResetFilter.setGraphic(IconHelper.createIcon("rotate-ccw", 13, "icon"));
            btnResetFilter.setOnAction(e -> resetFilters());
        }

        // 6. Interactive Presentation Filter & Search
        if (filterToggleGroup != null) {
            filterToggleGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal == null) {
                    if (oldVal != null) {
                        oldVal.setSelected(true);
                    } else if (filterAll != null) {
                        filterAll.setSelected(true);
                    }
                } else {
                    applyFilterAndSearch();
                }
            });
        }

        if (searchField != null) {
            searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFilterAndSearch());
        }

        // Initial presentation calculation
        applyFilterAndSearch();
    }

    private void applyFilterAndSearch() {
        boolean showGraph = filterAll == null || filterAll.isSelected() || (filterGraph != null && filterGraph.isSelected());
        boolean showCpu = filterAll == null || filterAll.isSelected() || (filterCpu != null && filterCpu.isSelected());

        String query = (searchField != null && searchField.getText() != null)
                ? searchField.getText().trim().toLowerCase()
                : "";

        // Row Graph 1: Demo Graph 12 Nodes
        boolean matchG1 = matchesSearch(query, "demo graph 12 nodes", "12 nodes", "18 edges", "dijkstra", "đồ thị", "graph");
        boolean visG1 = showGraph && matchG1;
        setRowState(rowGraph1, visG1);

        // Row Graph 2: Weighted Network
        boolean matchG2 = matchesSearch(query, "weighted network", "dữ liệu mẫu cho kiểm thử weight", "đồ thị", "graph", "weight");
        boolean visG2 = showGraph && matchG2;
        setRowState(rowGraph2, visG2);

        // Row CPU 1: Balanced RR Demo
        boolean matchC1 = matchesSearch(query, "balanced rr demo", "6 processes", "quantum 3", "cpu", "lập lịch", "round robin", "rr");
        boolean visC1 = showCpu && matchC1;
        setRowState(rowCpu1, visC1);

        // Row CPU 2: Priority Stress Test
        boolean matchC2 = matchesSearch(query, "priority stress test", "5 processes", "varied priority", "cpu", "lập lịch", "priority");
        boolean visC2 = showCpu && matchC2;
        setRowState(rowCpu2, visC2);

        // Section visibility
        boolean secGraphVis = visG1 || visG2;
        if (sectionGraph != null) {
            sectionGraph.setVisible(secGraphVis);
            sectionGraph.setManaged(secGraphVis);
        }

        boolean secCpuVis = visC1 || visC2;
        if (sectionCpu != null) {
            sectionCpu.setVisible(secCpuVis);
            sectionCpu.setManaged(secCpuVis);
        }

        int totalVisible = (visG1 ? 1 : 0) + (visG2 ? 1 : 0) + (visC1 ? 1 : 0) + (visC2 ? 1 : 0);
        boolean hasResults = totalVisible > 0;

        if (emptyStateBox != null) {
            emptyStateBox.setVisible(!hasResults);
            emptyStateBox.setManaged(!hasResults);
        }

        if (lblSummaryCount != null) {
            lblSummaryCount.setText(totalVisible + " bộ dữ liệu");
        }
    }

    private void setRowState(HBox row, boolean visible) {
        if (row != null) {
            row.setVisible(visible);
            row.setManaged(visible);
        }
    }

    private boolean matchesSearch(String query, String... terms) {
        if (query == null || query.isBlank()) {
            return true;
        }
        for (String term : terms) {
            if (term != null && term.toLowerCase().contains(query)) {
                return true;
            }
        }
        return false;
    }

    private void resetFilters() {
        if (filterAll != null) {
            filterAll.setSelected(true);
        }
        if (searchField != null) {
            searchField.clear();
        }
        applyFilterAndSearch();
    }

    private void showNotice() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Bộ dữ liệu mẫu");
        alert.setHeaderText(null);
        alert.setContentText("Tính năng lưu và chia sẻ bộ dữ liệu trực tuyến sẽ được đồng bộ khi kết nối với Java Socket Server / Database.");
        alert.showAndWait();
    }
}
