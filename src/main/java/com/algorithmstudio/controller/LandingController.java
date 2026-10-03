package com.algorithmstudio.controller;

import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.InputStream;
import java.net.URL;
import java.util.ResourceBundle;

/**
 * Controller for the redesigned desktop Landing view.
 * Provides quick module actions, clean recent-work empty state, and de-emphasized visual accent.
 */
public class LandingController implements Initializable {

    @FXML private VBox rootContainer;
    @FXML private ImageView heroImageView;

    @FXML private StackPane iconGraphAction;
    @FXML private StackPane iconCpuAction;
    @FXML private StackPane iconRecentState;

    @FXML private Button btnQuickGraph;
    @FXML private Button btnQuickCpu;
    @FXML private Button btnOpenDatasets;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Load artwork asset safely if not already populated
        if (heroImageView != null && heroImageView.getImage() == null) {
            try {
                InputStream is = getClass().getResourceAsStream("/com/algorithmstudio/images/graph-hero.png");
                if (is != null) {
                    heroImageView.setImage(new Image(is));
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        // Setup SVG icons for action cards and empty state
        if (iconGraphAction != null && iconGraphAction.getChildren().isEmpty()) {
            iconGraphAction.getChildren().add(IconHelper.createIcon("route", 16, "icon-info"));
        }
        if (iconCpuAction != null && iconCpuAction.getChildren().isEmpty()) {
            iconCpuAction.getChildren().add(IconHelper.createIcon("timer", 16, "icon-success"));
        }
        if (iconRecentState != null && iconRecentState.getChildren().isEmpty()) {
            iconRecentState.getChildren().add(IconHelper.createIcon("history", 22, "icon-muted"));
        }

        // Quick action navigation
        if (btnQuickGraph != null) {
            btnQuickGraph.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-white"));
            btnQuickGraph.setOnAction(e -> AppState.getInstance().navigateTo("graph"));
        }

        if (btnQuickCpu != null) {
            btnQuickCpu.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-accent"));
            btnQuickCpu.setOnAction(e -> AppState.getInstance().navigateTo("cpu"));
        }

        if (btnOpenDatasets != null) {
            btnOpenDatasets.setGraphic(IconHelper.createIcon("database", 14, "icon-muted"));
            btnOpenDatasets.setOnAction(e -> AppState.getInstance().navigateTo("datasets"));
        }
    }
}
