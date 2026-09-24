package com.algorithmstudio.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Model representing a Shortest Path Graph Response from Server.
 */
public class GraphResponse implements Serializable {
    private String algorithm = "Dijkstra";
    private List<String> nodes = new ArrayList<>();
    private List<Object[]> edges = new ArrayList<>();
    private String source = "A";
    private String destination = "L";
    private List<String> path = new ArrayList<>();
    private int totalCost = 0;

    public GraphResponse() {
    }

    public GraphResponse(String algorithm, List<String> nodes, List<Object[]> edges, String source, String destination, List<String> path, int totalCost) {
        this.algorithm = algorithm;
        this.nodes = nodes != null ? nodes : new ArrayList<>();
        this.edges = edges != null ? edges : new ArrayList<>();
        this.source = source;
        this.destination = destination;
        this.path = path != null ? path : new ArrayList<>();
        this.totalCost = totalCost;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public void setAlgorithm(String algorithm) {
        this.algorithm = algorithm;
    }

    public List<String> getNodes() {
        return nodes;
    }

    public void setNodes(List<String> nodes) {
        this.nodes = nodes;
    }

    public List<Object[]> getEdges() {
        return edges;
    }

    public void setEdges(List<Object[]> edges) {
        this.edges = edges;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public List<String> getPath() {
        return path;
    }

    public void setPath(List<String> path) {
        this.path = path;
    }

    public int getTotalCost() {
        return totalCost;
    }

    public void setTotalCost(int totalCost) {
        this.totalCost = totalCost;
    }
}
