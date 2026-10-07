package com.algorithmstudio;

import com.algorithmstudio.service.graph.*;
import java.util.*;

/** Small independent owner oracle; deliberately no random/stress campaign. */
public final class GraphEngineOwnerRunner {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        List<String> nodes = List.of("S", "A", "B", "C", "G", "X");
        List<Object[]> edges = List.of(new Object[]{"S","A",9}, new Object[]{"S","B",2},
                new Object[]{"B","A",1}, new Object[]{"A","C",0}, new Object[]{"C","G",3},
                new Object[]{"B","G",12}, new Object[]{"A","A",0}, new Object[]{"S","B",7},
                new Object[]{"G","X",4});
        var engine = new GraphShortestPathEngine();
        long inf = 1_000_000L;
        for (String mode : List.of("Directed", "Undirected")) {
            long[][] oracle = new long[nodes.size()][nodes.size()];
            for (int i=0;i<nodes.size();i++) { Arrays.fill(oracle[i], inf); oracle[i][i]=0; }
            for (Object[] edge : edges) {
                int u=nodes.indexOf(edge[0]), v=nodes.indexOf(edge[1]), w=(Integer)edge[2];
                oracle[u][v]=Math.min(oracle[u][v],w);
                if (mode.equals("Undirected")) oracle[v][u]=Math.min(oracle[v][u],w);
            }
            for (int k=0;k<nodes.size();k++) for (int i=0;i<nodes.size();i++)
                for (int j=0;j<nodes.size();j++) oracle[i][j]=Math.min(oracle[i][j],oracle[i][k]+oracle[k][j]);
            for (String algorithm : List.of("Dijkstra","A*")) {
                for (List<String> query : List.of(List.of("S","G"),List.of("X","S"),List.of("A","A"))) {
                    var result=engine.solve(algorithm,mode,query.get(0),query.get(1),nodes,edges);
                    long expected=oracle[nodes.indexOf(query.get(0))][nodes.indexOf(query.get(1))];
                    check(result.isFound()==(expected<inf),"Status independently matches oracle");
                    check(result.totalCost()==(expected<inf?expected:-1),"Cost independently matches oracle");
                    if (!result.isFound()) { check(result.path().isEmpty(),"No fabricated path"); continue; }
                    check(result.pathEdgeIds().size()==result.path().size()-1,"Edge count");
                    long sum=0;
                    for (int i=0;i<result.pathEdgeIds().size();i++) {
                        var edge=result.edges().get(result.pathEdgeIds().get(i));
                        String u=result.path().get(i),v=result.path().get(i+1);
                        check(edge.u().equals(u)&&edge.v().equals(v) || mode.equals("Undirected")&&edge.u().equals(v)&&edge.v().equals(u),"Exact edge direction");
                        sum+=edge.weight();
                    }
                    check(sum==result.totalCost(),"Sum of chosen actual edges");
                }
            }
        }
        Thread.currentThread().interrupt();
        boolean canceled=false;
        try { engine.solve("A*","Directed","S","G",nodes,edges); }
        catch (java.util.concurrent.CancellationException expected) { canceled=true; }
        finally { Thread.interrupted(); }
        check(canceled,"Pre-interrupted solve must stop rather than return a result");
        System.out.println("GRAPH_ENGINE_OWNER_PASS checks="+checks);
    }
}
