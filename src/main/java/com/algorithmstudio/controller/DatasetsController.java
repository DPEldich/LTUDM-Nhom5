package com.algorithmstudio.controller;

import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;

import java.net.URL;
import java.util.ResourceBundle;

public class DatasetsController implements Initializable {

    @FXML private StackPane iconGraphDatasets;
    @FXML private StackPane iconCpuDatasets;

    @FXML private Button btnAddGraphDataset;
    @FXML private Button btnAddCpuDataset;

    @FXML private Button btnRunGraph1;
    @FXML private Button btnShareGraph2;

    @FXML private Button btnRunCpu1;
    @FXML private Button btnShareCpu2;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        iconGraphDatasets.getChildren().add(IconHelper.createIcon("database", 18, "icon-info"));
        iconCpuDatasets.getChildren().add(IconHelper.createIcon("database", 18, "icon-success"));

        btnAddGraphDataset.setGraphic(IconHelper.createIcon("plus", 14, "icon-white"));
        btnAddCpuDataset.setGraphic(IconHelper.createIcon("plus", 14, "icon-white"));

        btnRunGraph1.setGraphic(IconHelper.createIcon("play", 13, "icon"));
        btnShareGraph2.setGraphic(IconHelper.createIcon("share-2", 13, "icon"));

        btnRunCpu1.setGraphic(IconHelper.createIcon("play", 13, "icon"));
        btnShareCpu2.setGraphic(IconHelper.createIcon("share-2", 13, "icon"));

        btnRunGraph1.setOnAction(e -> AppState.getInstance().navigateTo("graph"));
        btnRunCpu1.setOnAction(e -> AppState.getInstance().navigateTo("cpu"));

        btnAddGraphDataset.setOnAction(e -> showNotice());
        btnAddCpuDataset.setOnAction(e -> showNotice());
        btnShareGraph2.setOnAction(e -> showNotice());
        btnShareCpu2.setOnAction(e -> showNotice());
    }

    private void showNotice() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Bộ dữ liệu mẫu");
        alert.setHeaderText(null);
        alert.setContentText("Tính năng lưu và chia sẻ bộ dữ liệu trực tuyến sẽ được đồng bộ khi kết nối với Java Socket Server / Database.");
        alert.showAndWait();
    }
}
