package com.algorithmstudio.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Model representing a Shortest Path Graph Request.
 */
public class GraphRequest implements Serializable {
    private String algorithm = "Dijkstra";
    private String mode = "Undirected";
    private String source = "A";
    private String destination = "L";
    private List<String> nodes = new ArrayList<>();
    private List<Object[]> edges = new ArrayList<>();
    private String runId;

    public GraphRequest() {
    }

    public GraphRequest(String algorithm, String mode, String source, String destination, List<String> nodes, List<Object[]> edges) {
        this(algorithm, mode, source, destination, nodes, edges, null);
    }

    public GraphRequest(String algorithm, String mode, String source, String destination, List<String> nodes, List<Object[]> edges, String runId) {
        this.algorithm = algorithm;
        this.mode = mode;
        this.source = source;
        this.destination = destination;
        this.nodes = nodes != null ? nodes : new ArrayList<>();
        this.edges = edges != null ? edges : new ArrayList<>();
        this.runId = runId;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public void setAlgorithm(String algorithm) {
        this.algorithm = algorithm;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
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

    public String getRunId() {
        return runId;
    }

    public void setRunId(String runId) {
        this.runId = runId;
    }
}
