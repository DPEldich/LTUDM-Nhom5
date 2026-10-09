package com.algorithmstudio.protocol.dto.graph;

import java.io.Serializable;
import java.util.Objects;

/**
 * Graph edge with deterministic server-assigned input index ID (PROTOCOL_V1 §7.3).
 */
public final class GraphEdgeWireDto implements Serializable {

    private final int id;
    private final String u;
    private final String v;
    private final int weight;

    public GraphEdgeWireDto(int id, String u, String v, int weight) {
        this.id = id;
        this.u = Objects.requireNonNull(u, "u không được null.");
        this.v = Objects.requireNonNull(v, "v không được null.");
        this.weight = weight;
    }

    public int getId() {
        return id;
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

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphEdgeWireDto that = (GraphEdgeWireDto) o;
        return id == that.id && weight == that.weight && u.equals(that.u) && v.equals(that.v);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, u, v, weight);
    }

    @Override
    public String toString() {
        return "GraphEdgeWireDto{id=" + id + ", u='" + u + "', v='" + v + "', weight=" + weight + '}';
    }
}
