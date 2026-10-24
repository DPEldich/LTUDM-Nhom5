package com.algorithmstudio.service.graph;

import java.util.Objects;

/**
 * Immutable representation of a graph edge with its input index.
 */
public final class GraphEdge {
    private final int id;
    private final String u;
    private final String v;
    private final int weight;

    public GraphEdge(int id, String u, String v, int weight) {
        this.id = id;
        this.u = Objects.requireNonNull(u, "u");
        this.v = Objects.requireNonNull(v, "v");
        this.weight = weight;
    }

    public int id() {
        return id;
    }

    public String u() {
        return u;
    }

    public String v() {
        return v;
    }

    public int weight() {
        return weight;
    }

    public Object[] toObjectArray() {
        return new Object[]{u, v, weight};
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphEdge graphEdge = (GraphEdge) o;
        return id == graphEdge.id && weight == graphEdge.weight && u.equals(graphEdge.u) && v.equals(graphEdge.v);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, u, v, weight);
    }

    @Override
    public String toString() {
        return "GraphEdge{id=" + id + ", u='" + u + "', v='" + v + "', weight=" + weight + '}';
    }
}
