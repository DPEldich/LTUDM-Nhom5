package com.algorithmstudio.service.graph;

/**
 * Thrown when the simulation recorder exceeds the maximum allowed frame budget.
 */
public class GraphTraceLimitExceededException extends IllegalStateException {
    public GraphTraceLimitExceededException(String message) {
        super(message);
    }
}
