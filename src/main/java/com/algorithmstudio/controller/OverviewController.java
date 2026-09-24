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


    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Setup icons for metrics
        metricTop1.getChildren().add(0, IconHelper.createIcon("layout-dashboard", 14, "icon-accent"));
        metricTop2.getChildren().add(0, IconHelper.createIcon("cpu", 14, "icon-success"));
        metricTop3.getChildren().add(0, IconHelper.createIcon("server", 14, "icon-info"));

        // Cards icons
        iconGraphCard.getChildren().add(IconHelper.createIcon("route", 18, "icon-info"));
        iconCpuCard.getChildren().add(IconHelper.createIcon("timer", 18, "icon-success"));
        badgeGraphCard.getChildren().add(0, IconHelper.createIcon("check-circle-2", 12, "icon-success"));
        badgeCpuCard.getChildren().add(0, IconHelper.createIcon("check-circle-2", 12, "icon-success"));

        btnOpenGraph.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-white"));
        btnOpenCpu.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-white"));

        // Navigation
        btnOpenGraph.setOnAction(e -> AppState.getInstance().navigateTo("graph"));
        btnOpenCpu.setOnAction(e -> AppState.getInstance().navigateTo("cpu"));
    }
}
