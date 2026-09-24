package com.algorithmstudio.controller;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;

import java.io.InputStream;
import java.net.URL;
import java.util.ResourceBundle;

/**
 * Controller for the clean Landing view (Tab 'Bắt đầu').
 * Displays solely the Graph Theory artwork centered with responsive scaling and drop shadow.
 */
public class LandingController implements Initializable {

    @FXML private StackPane rootContainer;
    @FXML private ImageView heroImageView;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Load the image directly from classpath if not already loaded by FXML
        if (heroImageView.getImage() == null) {
            try {
                InputStream is = getClass().getResourceAsStream("/com/algorithmstudio/images/graph-hero.png");
                if (is != null) {
                    Image img = new Image(is);
                    heroImageView.setImage(img);
                } else {
                    System.err.println("Resource not found: /com/algorithmstudio/images/graph-hero.png");
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        // Configure ImageView
        heroImageView.setPreserveRatio(true);
        heroImageView.setSmooth(true);

        // Elegant drop shadow for aesthetic depth
        heroImageView.setEffect(new DropShadow(24, 0, 8, Color.rgb(0, 0, 0, 0.35)));

        // Responsive resizing based on root container dimensions
        if (rootContainer != null) {
            rootContainer.widthProperty().addListener((obs, oldW, newW) -> {
                if (newW != null && newW.doubleValue() > 50) {
                    resizeImage(newW.doubleValue(), rootContainer.getHeight());
                }
            });

            rootContainer.heightProperty().addListener((obs, oldH, newH) -> {
                if (newH != null && newH.doubleValue() > 50) {
                    resizeImage(rootContainer.getWidth(), newH.doubleValue());
                }
            });

            Platform.runLater(() -> {
                resizeImage(rootContainer.getWidth(), rootContainer.getHeight());
            });
        }
    }

    private void resizeImage(double containerWidth, double containerHeight) {
        if (containerWidth <= 0) containerWidth = 960;
        if (containerHeight <= 0) containerHeight = 650;

        // Apply padding so the image fits comfortably inside the workspace
        double targetWidth = Math.max(300, containerWidth - 48);
        double targetHeight = Math.max(200, containerHeight - 48);

        heroImageView.setFitWidth(targetWidth);
        heroImageView.setFitHeight(targetHeight);
    }
}
