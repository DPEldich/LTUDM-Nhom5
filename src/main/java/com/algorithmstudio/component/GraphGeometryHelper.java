package com.algorithmstudio.component;

import com.algorithmstudio.service.graph.GraphEdge;

import java.util.*;

/**
 * Shared geometry and layout calculations for Graph rendering (SIM-GRAPH-03).
 * Shared between main GraphCanvas and step-by-step GraphReplayCanvas.
 *
 * <p>Key specifications:
 * <ul>
 *   <li>Exact canonical 12 A-L demo layout ONLY when the vertex set is exactly {A..L}.</li>
 *   <li>Deterministic generic ellipse layout for other vertex names; dense graphs may need more space.</li>
 *   <li>Parallel and opposite-direction edge grouping with separated smooth curvature offsets.</li>
 *   <li>Self-loop geometry with directed arrows.</li>
 *   <li>Exact tangent calculations for directed edge arrows and midpoint positioning for weight labels.</li>
 * </ul>
 */
public final class GraphGeometryHelper {

    public static final double NODE_RADIUS = 22.0;

    private static final Set<String> CANONICAL_12_NODES = Set.of(
            "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L"
    );

    private static final Map<String, double[]> CANONICAL_POSITIONS = new HashMap<>();

    static {
        CANONICAL_POSITIONS.put("A", new double[]{90, 120});
        CANONICAL_POSITIONS.put("B", new double[]{290, 95});
        CANONICAL_POSITIONS.put("C", new double[]{290, 255});
        CANONICAL_POSITIONS.put("D", new double[]{510, 85});
        CANONICAL_POSITIONS.put("E", new double[]{510, 275});
        CANONICAL_POSITIONS.put("F", new double[]{735, 300});
        CANONICAL_POSITIONS.put("G", new double[]{720, 100});
        CANONICAL_POSITIONS.put("H", new double[]{915, 360});
        CANONICAL_POSITIONS.put("I", new double[]{940, 155});
        CANONICAL_POSITIONS.put("J", new double[]{1090, 270});
        CANONICAL_POSITIONS.put("K", new double[]{930, 70});
        CANONICAL_POSITIONS.put("L", new double[]{1085, 500});
    }

    private GraphGeometryHelper() {}

    /**
     * Determines whether the given vertex list matches the canonical 12 demo set {A..L}.
     */
    public static boolean isExactCanonicalDemo(List<String> nodes) {
        if (nodes == null || nodes.size() != 12) {
            return false;
        }
        return new HashSet<>(nodes).equals(CANONICAL_12_NODES);
    }

    /**
     * Computes deterministic node positions mapped into the target viewport dimensions.
     */
    public static Map<String, double[]> computeNodePositions(List<String> nodes, double width, double height) {
        Map<String, double[]> positions = new LinkedHashMap<>();
        if (nodes == null || nodes.isEmpty()) {
            return positions;
        }

        double w = Math.max(280.0, width);
        double h = Math.max(200.0, height);

        if (isExactCanonicalDemo(nodes)) {
            // Linear scaling of canonical coordinates to target bounds with padding
            double padX = 52.0;
            double padY = 52.0;
            double availW = Math.max(100.0, w - 2 * padX);
            double availH = Math.max(100.0, h - 2 * padY);

            // Ref bounding box: X in [90, 1090] (span 1000), Y in [70, 500] (span 430)
            for (String node : nodes) {
                double[] ref = CANONICAL_POSITIONS.get(node);
                if (ref != null) {
                    double normX = (ref[0] - 90.0) / 1000.0;
                    double normY = (ref[1] - 70.0) / 430.0;
                    double x = padX + normX * availW;
                    double y = padY + normY * availH;
                    positions.put(node, new double[]{x, y});
                }
            }
        } else {
            // Generic ellipse distribution for arbitrary names (10 - 30+ nodes)
            double padX = 55.0;
            double padY = 55.0;
            double cx = w / 2.0;
            double cy = h / 2.0;
            double rx = Math.max(80.0, (w - 2 * padX) / 2.0);
            double ry = Math.max(70.0, (h - 2 * padY) / 2.0);

            int total = nodes.size();
            for (int i = 0; i < total; i++) {
                String node = nodes.get(i);
                double angle = (2.0 * Math.PI * i / total) - (Math.PI / 2.0);
                double x = cx + rx * Math.cos(angle);
                double y = cy + ry * Math.sin(angle);
                positions.put(node, new double[]{x, y});
            }
        }

        return positions;
    }

    /**
     * Geometry metadata for rendering a graph edge.
     */
    public record EdgeGeometry(
            int edgeId,
            String u,
            String v,
            long weight,
            boolean isSelfLoop,
            // For standard / curved edges
            double startX,
            double startY,
            double controlX,
            double controlY,
            double endX,
            double endY,
            boolean isCurved,
            // Weight badge center
            double badgeCenterX,
            double badgeCenterY,
            // Self loop circle center and radius
            double loopCenterX,
            double loopCenterY,
            double loopRadius,
            // Arrow polygon coordinates (empty if undirected or self loop without arrow)
            double[] arrowPoints
    ) {}

    /**
     * Computes rendering geometry for all edges in the graph.
     */
    public static List<EdgeGeometry> computeEdgesGeometry(
            List<GraphEdge> edges,
            Map<String, double[]> positions,
            String mode
    ) {
        List<EdgeGeometry> result = new ArrayList<>();
        if (edges == null || edges.isEmpty() || positions == null) {
            return result;
        }

        boolean isDirected = "Directed".equalsIgnoreCase(mode);

        // Record representing collision-free unordered pair {u, v}
        record VertexPair(String a, String b) {
            static VertexPair of(String u, String v) {
                return u.compareTo(v) <= 0 ? new VertexPair(u, v) : new VertexPair(v, u);
            }
        }

        // Group non-self-loop edges by unordered vertex pair {u, v}
        Map<VertexPair, List<GraphEdge>> pairGroups = new LinkedHashMap<>();
        for (GraphEdge edge : edges) {
            if (!edge.u().equals(edge.v())) {
                VertexPair key = VertexPair.of(edge.u(), edge.v());
                pairGroups.computeIfAbsent(key, k -> new ArrayList<>()).add(edge);
            }
        }

        for (GraphEdge edge : edges) {
            String u = edge.u();
            String v = edge.v();
            long w = edge.weight();

            double[] posU = positions.getOrDefault(u, new double[]{100, 100});
            double[] posV = positions.getOrDefault(v, new double[]{200, 200});

            if (u.equals(v)) {
                // Self-loop
                double loopRadius = 18.0;
                double loopCenterX = posU[0];
                double loopCenterY;
                double badgeX = loopCenterX;
                double badgeY;
                double[] arrowPoints = new double[0];

                if (posU[1] < 75.0) {
                    // Place below topmost nodes; above other nodes. Layout padding
                    // reserves room for the loop and badge at every viewport size.
                    loopCenterY = posU[1] + NODE_RADIUS + loopRadius - 4.0;
                    badgeY = loopCenterY + loopRadius + 10.0;
                    if (isDirected) {
                        double tipX = posU[0] + 6.0;
                        double tipY = posU[1] + NODE_RADIUS;
                        double wing1X = tipX + 5.0;
                        double wing1Y = tipY + 8.0;
                        double wing2X = tipX - 5.0;
                        double wing2Y = tipY + 8.0;
                        arrowPoints = new double[]{tipX, tipY, wing1X, wing1Y, wing2X, wing2Y};
                    }
                } else {
                    // Place above node
                    loopCenterY = posU[1] - NODE_RADIUS - loopRadius + 4.0;
                    badgeY = loopCenterY - loopRadius - 10.0;
                    if (isDirected) {
                        double tipX = posU[0] + 6.0;
                        double tipY = posU[1] - NODE_RADIUS;
                        double wing1X = tipX + 5.0;
                        double wing1Y = tipY - 8.0;
                        double wing2X = tipX - 5.0;
                        double wing2Y = tipY - 8.0;
                        arrowPoints = new double[]{tipX, tipY, wing1X, wing1Y, wing2X, wing2Y};
                    }
                }

                result.add(new EdgeGeometry(
                        edge.id(), u, v, w, true,
                        posU[0], posU[1], posU[0], posU[1], posU[0], posU[1], false,
                        badgeX, badgeY, loopCenterX, loopCenterY, loopRadius, arrowPoints
                ));
            } else {
                VertexPair key = VertexPair.of(u, v);
                List<GraphEdge> group = pairGroups.get(key);
                int groupSize = group != null ? group.size() : 1;
                int groupIndex = group != null ? group.indexOf(edge) : 0;

                // Base direction: from smaller vertex name to larger vertex name
                String uCanon = u.compareTo(v) <= 0 ? u : v;
                String vCanon = u.compareTo(v) <= 0 ? v : u;
                double[] pUCanon = positions.getOrDefault(uCanon, new double[]{100, 100});
                double[] pVCanon = positions.getOrDefault(vCanon, new double[]{200, 200});

                double dxCanon = pVCanon[0] - pUCanon[0];
                double dyCanon = pVCanon[1] - pUCanon[1];
                double lenCanon = Math.max(1.0, Math.sqrt(dxCanon * dxCanon + dyCanon * dyCanon));
                double nx = -dyCanon / lenCanon;
                double ny = dxCanon / lenCanon;

                // Curvature offset: step 60.0 ensures adjacent badge centers separate by 30.0px (>= 28px)
                double offset = 0.0;
                if (groupSize > 1) {
                    double step = 60.0;
                    offset = (groupIndex - (groupSize - 1) / 2.0) * step;
                }

                double midX = (posU[0] + posV[0]) / 2.0;
                double midY = (posU[1] + posV[1]) / 2.0;

                double ctrlX = midX + nx * offset;
                double ctrlY = midY + ny * offset;
                boolean isCurved = Math.abs(offset) > 1.0;

                // Badge position: midpoint of quad curve at t=0.5: B(0.5) = (posU + 2*ctrl + posV) / 4
                double badgeX = (posU[0] + 2 * ctrlX + posV[0]) / 4.0;
                double badgeY = (posU[1] + 2 * ctrlY + posV[1]) / 4.0;

                double[] arrowPoints = new double[0];
                if (isDirected) {
                    // Tangent vector approaching posV: T(1) = posV - ctrl
                    double tx = posV[0] - ctrlX;
                    double ty = posV[1] - ctrlY;
                    double tlen = Math.max(1.0, Math.sqrt(tx * tx + ty * ty));
                    double tux = tx / tlen;
                    double tuy = ty / tlen;
                    double tnx = -tuy;
                    double tny = tux;

                    // Tip at distance NODE_RADIUS from posV
                    double tipX = posV[0] - tux * NODE_RADIUS;
                    double tipY = posV[1] - tuy * NODE_RADIUS;
                    double baseX = tipX - tux * 10.0;
                    double baseY = tipY - tuy * 10.0;

                    double wing1X = baseX + tnx * 5.0;
                    double wing1Y = baseY + tny * 5.0;
                    double wing2X = baseX - tnx * 5.0;
                    double wing2Y = baseY - tny * 5.0;

                    arrowPoints = new double[]{tipX, tipY, wing1X, wing1Y, wing2X, wing2Y};
                }

                result.add(new EdgeGeometry(
                        edge.id(), u, v, w, false,
                        posU[0], posU[1], ctrlX, ctrlY, posV[0], posV[1], isCurved,
                        badgeX, badgeY, 0, 0, 0, arrowPoints
                ));
            }
        }

        return result;
    }
}
