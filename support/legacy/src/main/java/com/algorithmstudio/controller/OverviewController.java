package com.algorithmstudio.controller;

import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

import java.net.URL;
import java.util.ResourceBundle;

/**
 * Controller for the redesigned Overview workspace summary.
 * Provides module navigation, streamlined KPI strips, and system readiness indicators.
 */
public class OverviewController implements Initializable {

    @FXML private HBox metricTop1;
    @FXML private HBox metricTop2;
    @FXML private HBox metricTop3;

    @FXML private StackPane iconGraphCard;
    @FXML private StackPane iconCpuCard;
    @FXML private HBox badgeGraphCard;
    @FXML private HBox badgeCpuCard;

    @FXML private Label pathChipGraph;
    @FXML private Label pathChipCpu;

    @FXML private Button btnOpenGraph;
    @FXML private Button btnOpenCpu;

    @FXML private StackPane iconEngineGraph;
    @FXML private StackPane iconEngineCpu;
    @FXML private StackPane iconEngineDatasets;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Setup icons for KPI chips safely
        if (metricTop1 != null && metricTop1.getChildren().size() <= 1) {
            metricTop1.getChildren().add(0, IconHelper.createIcon("layout-dashboard", 14, "icon-accent"));
        }
        if (metricTop2 != null && metricTop2.getChildren().size() <= 1) {
            metricTop2.getChildren().add(0, IconHelper.createIcon("cpu", 14, "icon-success"));
        }
        if (metricTop3 != null && metricTop3.getChildren().size() <= 1) {
            metricTop3.getChildren().add(0, IconHelper.createIcon("server", 14, "icon-info"));
        }

        // Cards icons
        if (iconGraphCard != null && iconGraphCard.getChildren().isEmpty()) {
            iconGraphCard.getChildren().add(IconHelper.createIcon("route", 16, "icon-info"));
        }
        if (iconCpuCard != null && iconCpuCard.getChildren().isEmpty()) {
            iconCpuCard.getChildren().add(IconHelper.createIcon("timer", 16, "icon-success"));
        }
        if (badgeGraphCard != null && badgeGraphCard.getChildren().size() <= 1) {
            badgeGraphCard.getChildren().add(0, IconHelper.createIcon("check-circle-2", 12, "icon-success"));
        }
        if (badgeCpuCard != null && badgeCpuCard.getChildren().size() <= 1) {
            badgeCpuCard.getChildren().add(0, IconHelper.createIcon("check-circle-2", 12, "icon-success"));
        }

        // Table engine icons
        if (iconEngineGraph != null && iconEngineGraph.getChildren().isEmpty()) {
            iconEngineGraph.getChildren().add(IconHelper.createIcon("route", 14, "icon-info"));
        }
        if (iconEngineCpu != null && iconEngineCpu.getChildren().isEmpty()) {
            iconEngineCpu.getChildren().add(IconHelper.createIcon("cpu", 14, "icon-success"));
        }
        if (iconEngineDatasets != null && iconEngineDatasets.getChildren().isEmpty()) {
            iconEngineDatasets.getChildren().add(IconHelper.createIcon("database", 14, "icon-accent"));
        }

        // Navigation actions
        if (btnOpenGraph != null) {
            btnOpenGraph.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-white"));
            btnOpenGraph.setOnAction(e -> AppState.getInstance().navigateTo("graph"));
        }
        if (btnOpenCpu != null) {
            btnOpenCpu.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-white"));
            btnOpenCpu.setOnAction(e -> AppState.getInstance().navigateTo("cpu"));
        }
    }
}
