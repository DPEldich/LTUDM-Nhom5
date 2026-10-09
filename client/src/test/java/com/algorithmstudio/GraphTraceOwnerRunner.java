package com.algorithmstudio;

import com.algorithmstudio.service.graph.*;
import com.algorithmstudio.service.graph.replay.*;
import java.util.*;

/** Owner checks focus on faithful decisions, not stress or large fixtures. */
public final class GraphTraceOwnerRunner {
    private static int checks;
    private static void check(boolean value,String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        var engine=new GraphShortestPathEngine();
        var nodes=List.of("A","B","C","D");
        List<Object[]> edges=List.of(new Object[]{"A","B",3},new Object[]{"B","C",2},new Object[]{"B","D",7});
        for (String algorithm:List.of("Dijkstra","A*")) {
            var trace=engine.solveWithTrace(algorithm,"Undirected","C","A",nodes,edges);
            check(trace.totalCost()==5,"Independent reverse path cost=5");
            check(trace.getFirstFrame().frontier().isEmpty(),"INITIAL before admission");
            check(trace.getFirstFrame().reconstructedPath().isEmpty(),"INITIAL no future path");
            boolean reverseExplanation=false;
            for(var frame:trace.frames()) {
                if(frame.type()==GraphTraceFrameType.INSPECT_EDGE && "B".equals(frame.currentVertex())
                        && frame.currentEdge().id()==0 && frame.decision()==GraphEdgeDecision.UPDATED) {
                    reverseExplanation=frame.explanation().contains("B → A") || frame.explanation().contains("B -> A");
                    check(frame.candidateG()==5,"Candidate matches g(B)=2 plus weight3");
                    check(frame.getVertexState("A").parentEdgeId()==0,"Actual parent edge identity");
                }
            }
            check(reverseExplanation,"Explanation must show actual reverse traversal B -> A");
            var replay=new GraphReplaySession(trace);
            var initial=replay.getCurrentFrame();
            replay.play(); replay.tick(); replay.pause();
            check(replay.getCurrentFrameIndex()==1,"Tick advances one event");
            replay.stepPrevious();
            check(replay.getCurrentFrame()==initial,"Previous restores exact immutable snapshot");
            replay.setSpeed(2); replay.reset();
            check(replay.getSpeedMultiplier()==2,"Reset keeps selected display speed");
            replay.jumpToFrame(trace.getFrameCount()-1); replay.play();
            check(replay.getState()==GraphReplayState.FINISHED,"No implicit looping");
            replay.close(); check(!replay.tick(),"Closed clock cannot advance");
        }
        var same=engine.solveWithTrace("A*","Undirected","B","B",nodes,edges);
        check(same.totalCost()==0,"Trivial cost zero");
        check(same.frames().stream().noneMatch(f->f.type()==GraphTraceFrameType.PREPARE_HEURISTIC),
                "Trivial shortcut must not claim a BFS that did not execute");
        check(same.frames().stream().noneMatch(f->f.type()==GraphTraceFrameType.START_SEARCH
                || f.type()==GraphTraceFrameType.GOAL_REACHED),
                "Trivial engine shortcut must not fabricate heap insertion/pop events");
        check(same.frames().stream().allMatch(f->f.vertexStates().values().stream()
                .noneMatch(s->s.status()==GraphVertexStatus.UNREACHABLE_TO_GOAL)),
                "Trivial connected graph must not fabricate unreachable vertices");
        check(same.getLastFrame().reconstructedPath().equals(List.of("B")),"Trivial final path");
        var forward=engine.solveWithTrace("Dijkstra","Undirected","A","C",nodes,edges);
        check(forward.frames().stream().anyMatch(f->f.type()==GraphTraceFrameType.INSPECT_EDGE
                && "B".equals(f.currentVertex()) && f.currentEdge().id()==0
                && f.decision()==GraphEdgeDecision.ALREADY_SETTLED
                && (f.explanation().contains("B -> A") || f.explanation().contains("B → A"))),
                "Reverse rejected edge must also explain actual traversal B -> A");
        boolean rejected=false;
        try { engine.solveWithTrace("Dijkstra","Directed","A","C",List.of("A","B","C"),
                List.of(new Object[]{"A","B",Integer.MAX_VALUE},new Object[]{"B","C",1})); }
        catch(ArithmeticException expected) { rejected=true; }
        check(rejected,"Trace creation must reject int overflow like normal Run");
        System.out.println("GRAPH_TRACE_OWNER_PASS checks="+checks);
    }
}
