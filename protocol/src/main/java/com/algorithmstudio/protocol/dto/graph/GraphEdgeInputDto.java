package com.algorithmstudio.protocol.dto.graph;

import java.io.Serializable;
import java.util.Objects;

/**
 * Raw input edge representing a directed or undirected connection between vertices.
 * On the wire, standard tuple format is [u, v, weight].
 */
public final class GraphEdgeInputDto implements Serializable {

    private final String u;
    private final String v;
    private final int weight;

    public GraphEdgeInputDto(String u, String v, int weight) {
        this.u = Objects.requireNonNull(u, "u không được null.");
        this.v = Objects.requireNonNull(v, "v không được null.");
        this.weight = weight;
    }

    public String getU() {
        return u;
    }

    public String getV() {
        return v;
    }

    public int getWeight() {
        return weight;
    }

    public Object[] toTuple() {
        return new Object[]{u, v, weight};
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphEdgeInputDto that = (GraphEdgeInputDto) o;
        return weight == that.weight && u.equals(that.u) && v.equals(that.v);
    }

    @Override
    public int hashCode() {
        return Objects.hash(u, v, weight);
    }

    @Override
    public String toString() {
        return "[" + u + ", " + v + ", " + weight + "]";
    }
}
