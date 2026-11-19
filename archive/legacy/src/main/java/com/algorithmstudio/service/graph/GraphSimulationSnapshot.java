package com.algorithmstudio.service.graph;

import java.io.Serializable;
import java.util.Objects;

/**
 * Immutable snapshot of graph parameters captured on the JavaFX Application Thread
 * for step-by-step graph simulation (SIM-GRAPH-03).
 */
public final class GraphSimulationSnapshot implements Serializable {

    private final String rawPayload;
    private final String algorithm;
    private final String mode;
    private final String source;
    private final String destination;

    public GraphSimulationSnapshot(String rawPayload, String algorithm, String mode, String source, String destination) {
        this.rawPayload = rawPayload;
        this.algorithm = algorithm;
        this.mode = mode;
        this.source = source != null ? source.trim() : null;
        this.destination = destination != null ? destination.trim() : null;
    }

    public String getRawPayload() {
        return rawPayload;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public String getMode() {
        return mode;
    }

    public String getSource() {
        return source;
    }

    public String getDestination() {
        return destination;
    }

    @Override
    public String toString() {
        return "GraphSimulationSnapshot{" +
                "algorithm='" + algorithm + '\'' +
                ", mode='" + mode + '\'' +
                ", source='" + source + '\'' +
                ", destination='" + destination + '\'' +
                '}';
    }
}
