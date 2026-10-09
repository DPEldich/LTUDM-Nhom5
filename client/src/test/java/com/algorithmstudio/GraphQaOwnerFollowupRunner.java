package com.algorithmstudio;

import com.algorithmstudio.service.graph.*;
import java.util.*;

/** SIM-GRAPH-02-FIX1: explain the real heuristic formula, including zero weights. */
public final class GraphQaOwnerFollowupRunner {
    private static int checks;
    private static void check(boolean value,String message) {
        checks++; if(!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        var engine=new GraphShortestPathEngine();
        var nodes=List.of("A","B","C","D");
        var positive=engine.solveWithTrace("A*","Undirected","C","A",nodes,
                List.of(new Object[]{"A","B",3},new Object[]{"B","C",2},new Object[]{"B","D",7}));
        var prepare=positive.frames().stream().filter(f->f.type()==GraphTraceFrameType.PREPARE_HEURISTIC).findFirst().orElseThrow();
        check(prepare.explanation().contains("h = số cạnh × wMin"),"UI explanation explicitly teaches the heuristic formula");
        check(prepare.getVertexState("C").h()==4,"Independent h(C)=2 hops times minimum weight2");
        var zero=engine.solveWithTrace("A*","Undirected","C","A",nodes,
                List.of(new Object[]{"A","B",0},new Object[]{"B","C",2},new Object[]{"B","D",7}));
        var zeroPrepare=zero.frames().stream().filter(f->f.type()==GraphTraceFrameType.PREPARE_HEURISTIC).findFirst().orElseThrow();
        check(zeroPrepare.explanation().contains("h = 0"),"Zero-weight degeneration is explained");
        check(zeroPrepare.vertexStates().values().stream().allMatch(v->v.h()!=null&&v.h()==0),"Reachable vertices have h0 with zero weight");
        System.out.println("GRAPH_QA_OWNER_FOLLOWUP_PASS checks="+checks);
    }
}
