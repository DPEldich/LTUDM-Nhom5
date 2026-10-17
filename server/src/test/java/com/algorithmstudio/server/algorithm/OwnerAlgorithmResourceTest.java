package com.algorithmstudio.server.algorithm;
import com.algorithmstudio.protocol.dto.cpu.*;
import com.algorithmstudio.protocol.error.ErrorCode;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class OwnerAlgorithmResourceTest {
 private CpuInputDto input(List<ProcessInputDto> processes) {
  return new CpuInputDto("FCFS",processes,3,"Lower number = higher priority",2,4,8,20);
 }
 @Test void processCountBudgetIsResourceLimitForRun() {
  List<ProcessInputDto> processes=new ArrayList<>();
  for(int i=0;i<1001;i++) processes.add(new ProcessInputDto("P"+i,0,1,1));
  var error=assertThrows(AlgorithmException.class,()->new AlgorithmService().scheduleCpu(input(processes),null));
  assertEquals(ErrorCode.RESOURCE_LIMIT,error.getErrorCode());
 }
 @Test void aggregateTimelineOverflowIsResourceLimitForRun() {
  List<ProcessInputDto> processes=List.of(new ProcessInputDto("P1",0,Integer.MAX_VALUE,1),new ProcessInputDto("P2",0,1,1),new ProcessInputDto("P3",0,1,1),new ProcessInputDto("P4",0,1,1));
  var error=assertThrows(AlgorithmException.class,()->new AlgorithmService().scheduleCpu(input(processes),null));
  assertEquals(ErrorCode.RESOURCE_LIMIT,error.getErrorCode());
 }
 @Test void aggregateTimelineOverflowIsResourceLimitForTrace() {
  List<ProcessInputDto> processes=List.of(new ProcessInputDto("P1",0,Integer.MAX_VALUE,1),new ProcessInputDto("P2",0,1,1),new ProcessInputDto("P3",0,1,1),new ProcessInputDto("P4",0,1,1));
  try (var fixture=AuthenticatedAlgorithmContext.open()) {
   var error=assertThrows(AlgorithmException.class,()->new AlgorithmService().traceCpu(input(processes),fixture.context));
   assertEquals(ErrorCode.RESOURCE_LIMIT,error.getErrorCode());
  }
 }
}
