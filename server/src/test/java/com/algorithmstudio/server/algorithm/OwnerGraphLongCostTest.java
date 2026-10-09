package com.algorithmstudio.server.algorithm;
import com.algorithmstudio.protocol.dto.graph.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class OwnerGraphLongCostTest {
 @Test void validCostAboveIntRangeIsPreservedByLongWireDto() throws Exception {
  List<String> nodes=new ArrayList<>(); List<GraphEdgeInputDto> edges=new ArrayList<>();
  for(int i=0;i<10;i++) nodes.add("V"+i);
  for(int i=0;i<9;i++) edges.add(new GraphEdgeInputDto("V"+i,"V"+(i+1),Integer.MAX_VALUE));
  var input=new GraphInputDto("Dijkstra","Directed","V0","V9",nodes,edges);
  var result=new AlgorithmService().solveGraph(input,null);
  assertEquals(9L*Integer.MAX_VALUE,result.getTotalCost());
  assertEquals(nodes,result.getPath());
  assertEquals(List.of(0,1,2,3,4,5,6,7,8),result.getPathEdgeIds());
 }
}
