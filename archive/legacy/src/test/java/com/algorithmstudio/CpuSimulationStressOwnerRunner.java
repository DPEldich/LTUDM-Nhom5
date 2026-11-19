package com.algorithmstudio;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.service.cpu.replay.*;
import java.io.*;
import java.util.*;

/** Measured retained serialized trace size, not a heap-size claim. Independent bounded stress. */
public final class CpuSimulationStressOwnerRunner {
    private static int checks;
    public static void main(String[] args) throws Exception {
        var engine=new CpuSchedulingEngine();
        for(String algorithm:List.of("FCFS","SJF","Priority","RR","SRTF","MLFQ")) {
            var tasks=new ArrayList<ProcessTask>();
            for(int i=0;i<1000;i++) tasks.add(process("P"+i,0,1));
            var input=request(algorithm,tasks);
            long before=System.nanoTime(); var trace=engine.scheduleWithTrace(input); long generated=System.nanoTime()-before;
            require(trace.getFrameCount()<=1100,algorithm+": 1000 simultaneous arrivals recorded by milestones");
            require(trace.getResponse().getMakespan()==1000,algorithm+": exact consumed work");
            require(trace.getProcessStatesAt(trace.getFrameCount()-1).size()==1000,algorithm+": final state includes all processes");
            long seekStart=System.nanoTime();
            for(int index:new int[]{trace.getFrameCount()-1,128,256,1,0,trace.getFrameCount()/2,trace.getFrameCount()-1}) {
                var states=trace.getProcessStatesAt(index);
                require(states.size()==1000,algorithm+": sparse reverse/random checkpoint restore retains all rows");
                long remaining=0;
                for(var state:states.values()) remaining+=state.remainingBurst();
                require(remaining==1000-trace.getFrame(index).getTimestamp(),algorithm+": restored remaining from independent total-time oracle");
            }
            long sought=System.nanoTime()-seekStart;
            var buffer=new ByteArrayOutputStream(); try(var out=new ObjectOutputStream(buffer)) { out.writeObject(trace); }
            long serializedBytes=buffer.size();
            require(serializedBytes>0,algorithm+": serialization measured");
            var session=new CpuReplaySession(trace); while(session.getState()!=CpuReplayState.FINISHED) session.stepNext();
            require(session.getView().getMakespan().orElseThrow()==1000,algorithm+": full replay completes"); session.close();
            System.out.printf(Locale.US,"STRESS_MEASURE alg=%s processes=1000 frames=%d bytes=%d generateMs=%.3f seek7Ms=%.3f%n",algorithm,trace.getFrameCount(),serializedBytes,generated/1e6,sought/1e6);
        }
        for(var input:List.of(
                request("FCFS",List.of(process("A",0,1_000_000_000),process("B",1,1),process("C",2,1),process("D",3,1))),
                request("FCFS",List.of(process("A",1_000_000_000,1),process("B",1_000_000_001,1),process("C",1_000_000_002,1),process("D",1_000_000_003,1))))) {
            var trace=engine.scheduleWithTrace(input); require(trace.getFrameCount()<15,"Billion-time workload remains sparse");
            var response=engine.schedule(input); require(trace.getResponse().getMakespan()==response.getMakespan(),"Extreme-time normal/trace makespan parity");
        }
        System.out.println("CPU_SIMULATION_STRESS_OWNER_PASS checks="+checks);
    }
    private static CpuRequest request(String algorithm,List<ProcessTask> tasks) { var input=new CpuRequest(); input.setAlgorithm(algorithm); input.setProcesses(tasks); input.setQuantum(3); input.setPriorityMode("Lower number = higher priority"); input.setMlfqQ0(2); input.setMlfqQ1(4); input.setMlfqQ2(8); input.setMlfqBoost(20); return input; }
    private static ProcessTask process(String name,int arrival,int burst) { var process=new ProcessTask(); process.setName(name); process.setArrival(arrival); process.setBurst(burst); process.setPriority(1); return process; }
    private static void require(boolean value,String message) { checks++; if(!value)throw new AssertionError(message); }
}
