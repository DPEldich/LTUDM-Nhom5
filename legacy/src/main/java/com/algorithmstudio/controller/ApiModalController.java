package com.algorithmstudio.controller;

import com.algorithmstudio.util.IconHelper;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;

import java.net.URL;
import java.util.ResourceBundle;

public class ApiModalController implements Initializable {

    @FXML private StackPane iconModalHead;
    @FXML private Button btnCloseModal;
    @FXML private TextArea txtGraphContract;
    @FXML private TextArea txtCpuContract;

    private Runnable onCloseCallback;

    public void setOnCloseCallback(Runnable callback) {
        this.onCloseCallback = callback;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        iconModalHead.getChildren().add(IconHelper.createIcon("plug", 18, "icon-accent"));
        btnCloseModal.setGraphic(IconHelper.createIcon("x", 16, "icon"));
        btnCloseModal.setTooltip(new Tooltip("Đóng cửa sổ (Escape)"));
        btnCloseModal.setAccessibleText("Đóng cửa sổ");

        txtGraphContract.setText("""
                POST /api/graph/shortest-path
                {
                  "algorithm": "DIJKSTRA",
                  "source": "A",
                  "destination": "L",
                  "nodes": ["A","B","C","D","E","F","G","H","I","J","K","L"],
                  "edges": [
                    {"from":"A","to":"B","weight":4},
                    {"from":"A","to":"C","weight":2}
                  ]
                }""");

        txtCpuContract.setText("""
                POST /api/cpu/schedule
                {
                  "algorithm": "ROUND_ROBIN",
                  "quantum": 3,
                  "processes": [
                    {"name":"P1","arrival":0,"burst":5,"priority":2},
                    {"name":"P2","arrival":1,"burst":3,"priority":1}
                  ]
                }""");

        btnCloseModal.setOnAction(e -> {
            if (onCloseCallback != null) {
                onCloseCallback.run();
            }
        });
    }
}
