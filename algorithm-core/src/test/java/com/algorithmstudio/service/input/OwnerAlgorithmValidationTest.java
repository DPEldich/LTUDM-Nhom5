package com.algorithmstudio.service.input;
import com.algorithmstudio.model.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class OwnerAlgorithmValidationTest {
 @Test void nullGraphIsDiagnosedWithoutCrashing() {
  var result = assertDoesNotThrow(() -> new GraphInputValidator().validate(null));
  assertTrue(result.stream().anyMatch(d -> d.severity() == InputDiagnostic.Severity.ERROR));
 }
 @Test void malformedInternalEdgeTupleIsDiagnosedWithoutCastingOrIndexCrashes() {
  var nodes=List.of("A","B","C","D","E","F","G","H","I","J");
  List<Object[]> edges=new ArrayList<>();
  edges.add(null); edges.add(new Object[]{"A"}); edges.add(new Object[]{"A","B",1.5}); edges.add(new Object[]{42,"C",1});
  var request=new GraphRequest("Dijkstra","Directed","A","J",nodes,edges);
  var result=assertDoesNotThrow(() -> new GraphInputValidator().validate(request));
  assertTrue(result.stream().anyMatch(d -> d.severity()==InputDiagnostic.Severity.ERROR));
 }
 @Test void nullPriorityModeIsDiagnosedWithoutCrashing() {
  var request=new CpuRequest("Priority",3,null,List.of(new ProcessTask("P1",0,1,1),new ProcessTask("P2",0,1,2),new ProcessTask("P3",1,1,3),new ProcessTask("P4",2,1,4)));
  var result=assertDoesNotThrow(() -> new CpuInputValidator().validate(request));
  assertTrue(result.stream().anyMatch(d -> d.severity()==InputDiagnostic.Severity.ERROR));
 }
}
