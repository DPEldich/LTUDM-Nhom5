package com.algorithmstudio.service.cpu;
import com.algorithmstudio.model.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
/** Independent hand-worked completion and response-time oracle, not another engine invocation. */
class OwnerCpuHandOracleTest {
 private CpuRequest input(String algorithm) {
  return new CpuRequest(algorithm,3,"Lower number = higher priority",List.of(
   new ProcessTask("P1",0,6,2),new ProcessTask("P2",1,2,1),new ProcessTask("P3",2,1,3),new ProcessTask("P4",3,3,4)));
 }
 private void check(String algorithm,int[] completions,int[] responses,double avgWait,double avgTat) throws Exception {
  var result=new CpuSchedulingEngine().schedule(input(algorithm));
  var metrics=result.getMetrics().stream().collect(Collectors.toMap(ProcessMetric::getProcessName,m->m));
  for(int i=0;i<4;i++) {
   var metric=metrics.get("P"+(i+1));
   assertEquals(completions[i],metric.getCompletion(),algorithm+" completion P"+(i+1));
   assertEquals(responses[i],metric.getResponse(),algorithm+" response P"+(i+1));
   assertEquals(metric.getCompletion()-metric.getArrival(),metric.getTurnaround());
   assertEquals(metric.getTurnaround()-metric.getBurst(),metric.getWaiting());
  }
  assertEquals(avgWait,result.getAvgWait(),1e-9);
  assertEquals(avgTat,result.getAvgTurnaround(),1e-9);
  assertEquals(12,result.getMakespan());
  assertEquals(1.0/3,result.getThroughput(),1e-9);
 }
 @Test void fcfs() throws Exception {check("FCFS",new int[]{6,8,9,12},new int[]{0,5,6,6},4.25,7.25);}
 @Test void sjf() throws Exception {check("SJF",new int[]{6,9,7,12},new int[]{0,6,4,6},4,7);}
 @Test void priority() throws Exception {check("Priority",new int[]{6,8,9,12},new int[]{0,5,6,6},4.25,7.25);}
 @Test void rr() throws Exception {check("RR",new int[]{12,5,6,9},new int[]{0,2,3,3},3.5,6.5);}
 @Test void srtf() throws Exception {check("SRTF",new int[]{12,3,4,7},new int[]{0,0,1,1},2,5);}
 @Test void mlfq() throws Exception {check("MLFQ",new int[]{11,4,5,12},new int[]{0,1,2,2},3.5,6.5);}
}
