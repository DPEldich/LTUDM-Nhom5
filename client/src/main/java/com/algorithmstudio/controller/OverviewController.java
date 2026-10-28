package com.algorithmstudio.controller;

import com.algorithmstudio.component.FloatingLabelHelper;

import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;

/**
 * Controller for the redesigned Overview workspace.
 * Features:
 * - Section 1: System overview with live algorithm selectors for Graph & CPU modules.
 * - Section 2: "Run IT, NOW!" quick exploration cards with clearly labeled sample data.
 * - Responsive stacking: automatically stacks cards in a single column when available width < 820px.
 */
public class OverviewController implements Initializable {

    @FXML private VBox overviewRoot;

    // Section 1: System Overview — Selectors
    @FXML private GridPane gridSection1;
    @FXML private VBox cardGraphSelector;
    @FXML private StackPane iconGraphSelector;
    @FXML private ComboBox<String> comboGraphAlgorithm;
    @FXML private Button btnOpenGraph;

    @FXML private VBox cardCpuSelector;
    @FXML private StackPane iconCpuSelector;
    @FXML private GridPane gridCpuAlgorithms;
    @FXML private ToggleGroup algToggleGroup;
    @FXML private ToggleButton btnAlgFcfs;
    @FXML private ToggleButton btnAlgSjf;
    @FXML private ToggleButton btnAlgPriority;
    @FXML private ToggleButton btnAlgRr;
    @FXML private ToggleButton btnAlgSrtf;
    @FXML private ToggleButton btnAlgMlfq;
    @FXML private Button btnOpenCpu;

    // Section 2: Run IT, NOW! — Sample Exploration Cards
    @FXML private GridPane gridSection2;
    @FXML private VBox cardGraphSample;
    @FXML private StackPane iconGraphSampleCard;
    @FXML private Label pathChipGraph;
    @FXML private Button btnRunItGraph;

    @FXML private VBox cardCpuSample;
    @FXML private StackPane iconCpuSampleCard;
    @FXML private Label pathChipCpu;
    @FXML private Button btnRunItCpu;

    private boolean isStacked = false;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Initialize Graph algorithm options (Dijkstra, A*)
        if (comboGraphAlgorithm != null) {
            comboGraphAlgorithm.getItems().setAll("Dijkstra", "A*");
            comboGraphAlgorithm.setValue("Dijkstra");
            FloatingLabelHelper.wrap(comboGraphAlgorithm, "Thuật toán đồ thị");
        }

        // Initialize CPU algorithm single toggle-group invariant
        List<ToggleButton> cpuToggles = List.of(btnAlgFcfs, btnAlgSjf, btnAlgPriority, btnAlgRr, btnAlgSrtf, btnAlgMlfq);
        for (ToggleButton btn : cpuToggles) {
            if (btn != null) {
                btn.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                    if (btn.isSelected()) e.consume(); // prevent untoggle on click
                });
                btn.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                    if (e.getCode() == KeyCode.SPACE && btn.isSelected()) e.consume(); // prevent untoggle on space
                });
            }
        }

        if (algToggleGroup != null) {
            algToggleGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal == null && oldVal != null) {
                    oldVal.setSelected(true);
                }
            });
            if (algToggleGroup.getSelectedToggle() == null && btnAlgRr != null) {
                btnAlgRr.setSelected(true);
            }
        }

        // Setup Lucide icons
        if (iconGraphSelector != null && iconGraphSelector.getChildren().isEmpty()) {
            iconGraphSelector.getChildren().add(IconHelper.createIcon("route", 16, "icon-overview-accent"));
        }
        if (iconCpuSelector != null && iconCpuSelector.getChildren().isEmpty()) {
            iconCpuSelector.getChildren().add(IconHelper.createIcon("cpu", 16, "icon-overview-accent"));
        }
        if (iconGraphSampleCard != null && iconGraphSampleCard.getChildren().isEmpty()) {
            iconGraphSampleCard.getChildren().add(IconHelper.createIcon("route", 16, "icon-overview-accent"));
        }
        if (iconCpuSampleCard != null && iconCpuSampleCard.getChildren().isEmpty()) {
            iconCpuSampleCard.getChildren().add(IconHelper.createIcon("timer", 16, "icon-overview-accent"));
        }

        // Section 1 navigation: passes selected algorithm to target screen (suppressing auto-calculation)
        if (btnOpenGraph != null) {
            btnOpenGraph.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-white"));
            btnOpenGraph.setOnAction(e -> {
                String alg = getSelectedGraphAlgorithm();
                AppState.getInstance().navigateTo("graph", alg);
            });
        }
        if (btnOpenCpu != null) {
            btnOpenCpu.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-white"));
            btnOpenCpu.setOnAction(e -> {
                String alg = getSelectedCpuAlgorithm();
                AppState.getInstance().navigateTo("cpu", alg);
            });
        }

        // Section 2 navigation: standard navigation without modifying algorithm selection (suppressing auto-calculation)
        if (btnRunItGraph != null) {
            btnRunItGraph.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-white"));
            btnRunItGraph.setOnAction(e -> AppState.getInstance().navigateToFromOverview("graph"));
        }
        if (btnRunItCpu != null) {
            btnRunItCpu.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-white"));
            btnRunItCpu.setOnAction(e -> AppState.getInstance().navigateToFromOverview("cpu"));
        }

        // Responsive width monitoring for adaptive grid stacking
        if (overviewRoot != null) {
            overviewRoot.widthProperty().addListener((obs, oldW, newW) -> {
                if (newW != null) {
                    updateLayoutResponsiveness(newW.doubleValue());
                }
            });
            if (overviewRoot.getWidth() > 0) {
                updateLayoutResponsiveness(overviewRoot.getWidth());
            }
        }
    }

    public void updateLayoutResponsiveness(double width) {
        if (gridSection1 == null || gridSection2 == null) return;
        boolean shouldStack = width > 0 && width < 820;
        if (shouldStack == isStacked) return;
        isStacked = shouldStack;

        if (shouldStack) {
            // Stack into 1 column (2 rows)
            applyStackedGrid(gridSection1, cardGraphSelector, cardCpuSelector);
            applyStackedGrid(gridSection2, cardGraphSample, cardCpuSample);
        } else {
            // Side-by-side (2 columns, 1 row)
            applySideBySideGrid(gridSection1, cardGraphSelector, cardCpuSelector);
            applySideBySideGrid(gridSection2, cardGraphSample, cardCpuSample);
        }
    }

    private void applyStackedGrid(GridPane grid, VBox card1, VBox card2) {
        grid.getColumnConstraints().clear();
        ColumnConstraints col = new ColumnConstraints();
        col.setPercentWidth(100.0);
        col.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().add(col);

        if (card1 != null) {
            GridPane.setColumnIndex(card1, 0);
            GridPane.setRowIndex(card1, 0);
        }
        if (card2 != null) {
            GridPane.setColumnIndex(card2, 0);
            GridPane.setRowIndex(card2, 1);
        }
    }

    private void applySideBySideGrid(GridPane grid, VBox card1, VBox card2) {
        grid.getColumnConstraints().clear();
        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(50.0);
        col1.setHgrow(Priority.ALWAYS);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(50.0);
        col2.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(col1, col2);

        if (card1 != null) {
            GridPane.setColumnIndex(card1, 0);
            GridPane.setRowIndex(card1, 0);
        }
        if (card2 != null) {
            GridPane.setColumnIndex(card2, 1);
            GridPane.setRowIndex(card2, 0);
        }
    }

    public boolean isLayoutStacked() {
        return isStacked;
    }

    public String getSelectedGraphAlgorithm() {
        return comboGraphAlgorithm != null && comboGraphAlgorithm.getValue() != null
                ? comboGraphAlgorithm.getValue()
                : "Dijkstra";
    }

    public void setSelectedGraphAlgorithm(String alg) {
        if (comboGraphAlgorithm != null && alg != null) {
            for (String item : comboGraphAlgorithm.getItems()) {
                if (item.equalsIgnoreCase(alg.trim())) {
                    comboGraphAlgorithm.setValue(item);
                    return;
                }
            }
        }
    }

    public String getSelectedCpuAlgorithm() {
        if (btnAlgFcfs != null && btnAlgFcfs.isSelected()) return "FCFS";
        if (btnAlgSjf != null && btnAlgSjf.isSelected()) return "SJF";
        if (btnAlgPriority != null && btnAlgPriority.isSelected()) return "Priority";
        if (btnAlgRr != null && btnAlgRr.isSelected()) return "RR";
        if (btnAlgSrtf != null && btnAlgSrtf.isSelected()) return "SRTF";
        if (btnAlgMlfq != null && btnAlgMlfq.isSelected()) return "MLFQ";
        return "RR";
    }

    public void setSelectedCpuAlgorithm(String alg) {
        if (alg == null) return;
        String upper = alg.trim().toUpperCase();
        if (upper.contains("FCFS") && btnAlgFcfs != null) btnAlgFcfs.setSelected(true);
        else if (upper.contains("SJF") && btnAlgSjf != null) btnAlgSjf.setSelected(true);
        else if (upper.contains("PRIORITY") && btnAlgPriority != null) btnAlgPriority.setSelected(true);
        else if ((upper.contains("RR") || upper.contains("ROUND")) && btnAlgRr != null) btnAlgRr.setSelected(true);
        else if (upper.contains("SRTF") && btnAlgSrtf != null) btnAlgSrtf.setSelected(true);
        else if (upper.contains("MLFQ") && btnAlgMlfq != null) btnAlgMlfq.setSelected(true);
    }

    // Getters for testing and programmatic validation
    public VBox getOverviewRoot() { return overviewRoot; }
    public ComboBox<String> getComboGraphAlgorithm() { return comboGraphAlgorithm; }
    public GridPane getGridCpuAlgorithms() { return gridCpuAlgorithms; }
    public ToggleGroup getAlgToggleGroup() { return algToggleGroup; }
    public ToggleButton getBtnAlgFcfs() { return btnAlgFcfs; }
    public ToggleButton getBtnAlgSjf() { return btnAlgSjf; }
    public ToggleButton getBtnAlgPriority() { return btnAlgPriority; }
    public ToggleButton getBtnAlgRr() { return btnAlgRr; }
    public ToggleButton getBtnAlgSrtf() { return btnAlgSrtf; }
    public ToggleButton getBtnAlgMlfq() { return btnAlgMlfq; }
    public Button getBtnOpenGraph() { return btnOpenGraph; }
    public Button getBtnOpenCpu() { return btnOpenCpu; }
    public Button getBtnRunItGraph() { return btnRunItGraph; }
    public Button getBtnRunItCpu() { return btnRunItCpu; }
}
