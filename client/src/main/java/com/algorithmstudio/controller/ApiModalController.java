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
                // TCP Framed JSON: GRAPH_SOLVE (Protocol v1)
                {
                  "version": 1,
                  "operation": "GRAPH_SOLVE",
                  "requestId": "req-graph-001",
                  "sessionToken": "<64-hex-token>",
                  "payload": {
                    "algorithm": "DIJKSTRA",
                    "directed": false,
                    "source": "A",
                    "target": "L",
                    "vertices": ["A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L"],
                    "edges": [
                      {"u": "A", "v": "B", "weight": 4},
                      {"u": "A", "v": "C", "weight": 2}
                    ]
                  }
                }""");

        txtCpuContract.setText("""
                // TCP Framed JSON: CPU_SCHEDULE (Protocol v1)
                {
                  "version": 1,
                  "operation": "CPU_SCHEDULE",
                  "requestId": "req-cpu-001",
                  "sessionToken": "<64-hex-token>",
                  "payload": {
                    "algorithm": "ROUND_ROBIN",
                    "timeQuantum": 3,
                    "processes": [
                      {"id": "P1", "arrivalTime": 0, "burstTime": 5, "priority": 2},
                      {"id": "P2", "arrivalTime": 1, "burstTime": 3, "priority": 1}
                    ]
                  }
                }""");

        btnCloseModal.setOnAction(e -> {
            if (onCloseCallback != null) {
                onCloseCallback.run();
            }
        });
    }
}
