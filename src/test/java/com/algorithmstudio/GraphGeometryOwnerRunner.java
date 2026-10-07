package com.algorithmstudio;

import com.algorithmstudio.component.GraphGeometryHelper;
import com.algorithmstudio.service.graph.GraphEdge;
import java.util.*;

/** Small geometry review: readable badges and exact identity for special edges. */
public final class GraphGeometryOwnerRunner {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++; if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        List<String> names = new ArrayList<>();
        for (int i = 1; i <= 12; i++) names.add("N" + i);
        var positions = GraphGeometryHelper.computeNodePositions(names, 650, 400);
        check(!GraphGeometryHelper.isExactCanonicalDemo(names), "Arbitrary names use generic layout");
        check(positions.size() == 12, "All nodes laid out");
        List<GraphEdge> edges = List.of(
            new GraphEdge(0,"N1","N2",1), new GraphEdge(1,"N1","N2",5),
            new GraphEdge(2,"N2","N1",2), new GraphEdge(3,"N1","N1",0));
        var geometry = GraphGeometryHelper.computeEdgesGeometry(edges, positions,"Directed");
        check(geometry.size() == edges.size(), "Every edge has its own geometry");
        for (int i = 0; i < geometry.size(); i++) {
            var shape = geometry.get(i);
            check(shape.edgeId() == i, "Input identity retained");
            check(shape.arrowPoints().length == 6, "Directed edge has arrow including self-loop");
            check(shape.badgeCenterX() >= 14 && shape.badgeCenterX() <= 636 &&
                  shape.badgeCenterY() >= 10 && shape.badgeCenterY() <= 390,
                  "Weight badge remains inside replay canvas: edge=" + i);
        }
        for (int i = 0; i < 3; i++) for (int j = i + 1; j < 3; j++) {
            var a = geometry.get(i); var b = geometry.get(j);
            check(Math.hypot(a.badgeCenterX()-b.badgeCenterX(), a.badgeCenterY()-b.badgeCenterY()) >= 28,
                  "Parallel/opposite edge weight badges must not overlap");
        }
        check(GraphGeometryHelper.computeEdgesGeometry(edges,positions,"Undirected").stream()
                .allMatch(shape -> shape.arrowPoints().length == 0), "Undirected has no arrows");
        // Different viewports catch accidental hardcoding of the first fixture's bounds.
        for (double[] size : List.of(new double[]{1000,580},new double[]{400,300})) {
            var resized = GraphGeometryHelper.computeNodePositions(names,size[0],size[1]);
            List<GraphEdge> loops = new ArrayList<>();
            for (int i=0;i<names.size();i++) loops.add(new GraphEdge(i,names.get(i),names.get(i),0));
            for (var shape : GraphGeometryHelper.computeEdgesGeometry(loops,resized,"Directed")) {
                check(shape.badgeCenterX()>=14&&shape.badgeCenterX()<=size[0]-14&&
                      shape.badgeCenterY()>=10&&shape.badgeCenterY()<=size[1]-10,
                      "Resized self-loop badge stays inside canvas");
                check(Math.abs(shape.badgeCenterX()-shape.loopCenterX())<1,
                      "Self-loop weight label stays attached to its own loop after resize");
            }
        }
        var delimiterNames = List.of("a","b<->c","a<->b","c");
        var independentPairs = GraphGeometryHelper.computeEdgesGeometry(
                List.of(new GraphEdge(0,"a","b<->c",1),new GraphEdge(1,"a<->b","c",2)),
                GraphGeometryHelper.computeNodePositions(delimiterNames,650,400),"Directed");
        check(independentPairs.stream().noneMatch(GraphGeometryHelper.EdgeGeometry::isCurved),
              "Arbitrary names do not collide in unordered pair grouping");
        var canonicalNames=List.of("A","B","C","D","E","F","G","H","I","J","K","L");
        var canonical=GraphGeometryHelper.computeNodePositions(canonicalNames,560,350);
        double closest=Double.POSITIVE_INFINITY;
        for(int i=0;i<12;i++) for(int j=i+1;j<12;j++) {
            double[] a=canonical.get(canonicalNames.get(i)), b=canonical.get(canonicalNames.get(j));
            closest=Math.min(closest,Math.hypot(a[0]-b[0],a[1]-b[1]));
        }
        check(closest>=44,"Canonical demo nodes do not overlap in default replay viewport");
        System.out.println("GRAPH_GEOMETRY_OWNER_PASS checks="+checks);
    }
}
