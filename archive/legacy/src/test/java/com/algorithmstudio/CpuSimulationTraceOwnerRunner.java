package com.algorithmstudio;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.cpu.*;
import java.util.*;

/** Independent owner invariants: reconstruct CPU consumption from adjacent frame clocks. */
public final class CpuSimulationTraceOwnerRunner {
    private static int checks;
    public static void main(String[] args) throws Exception {
        var mutableNumber=new java.util.concurrent.atomic.AtomicInteger(3);
        CpuSimulationReason copiedReason=null;
        boolean rejectedMutable=false;
        try { copiedReason=new CpuSimulationReason("OWNER","P",null,-1,1,1,1,"test",Map.of("number",mutableNumber)); }
        catch(IllegalArgumentException unsupported) { rejectedMutable=true; }
        mutableNumber.set(99);
        require(rejectedMutable || "3".equals(String.valueOf(copiedReason.getDetails().get("number"))),"Reason context must reject/freeze mutable Number subclasses");
        var reason=CpuSimulationReason.arrival("P",0,1,1,-1);
        var fallback=CpuSimulationSnapshot.fromRequest(new CpuRequest("FCFS",0,null,List.of(p("P",0,1,1)),0,0,0,0));
        require(fallback.getMlfqQ1()==4,"Irrelevant invalid Q1 falls back to documented4, not Q0=2");
        var recorder=new CpuTraceRecorder(fallback);
        recorder.initFrame0(List.of(new ProcessWorkingState(p("P",0,1,1),0)));
        boolean bounded=false;
        for(int i=0;i<=CpuTraceRecorder.MAX_OPERATIONS;i++) {
            try { recorder.addEvent(new CpuSimulationEvent(0,CpuSimulationEventType.ARRIVAL,"P",reason)); }
            catch(CpuSimulationException limit) { bounded=true; break; }
        }
        require(bounded,"Pending event budget enforced before commit/storage grows beyond limit");
        var queueRecorder=new CpuTraceRecorder(fallback);
        queueRecorder.initFrame0(List.of(new ProcessWorkingState(p("P",0,1,1),0)));
        boolean queueBounded=false;
        try { queueRecorder.recordQueueClearAndSet(-1,Collections.nCopies(CpuTraceRecorder.MAX_OPERATIONS,"P")); }
        catch(CpuSimulationException limit) { queueBounded=true; }
        require(queueBounded,"Bulk queue members budgeted before clear/copy/growth");
        CpuSchedulingEngine engine=new CpuSchedulingEngine();
        var rrTrace=engine.scheduleWithTrace(new CpuRequest("RR",2,"Lower number = higher priority",
                List.of(p("R1",0,4,1),p("R2",1,1,1),p("R3",3,1,1),p("R4",9,1,1))));
        require(rrTrace.getProcessStateAt(1,"R1").remainingQuantum()==2,"RR dispatch records full allocated quantum");
        for(var frame:rrTrace.getFrames()) {
            if(frame.getTimestamp()==1) require(rrTrace.getProcessStateAt(frame.getIndex(),"R1").remainingQuantum()==1,"RR quantum decreases at intermediate arrival");
            int completionPosition=-1,arrivalPosition=-1;
            for(int e=0;e<frame.getEvents().size();e++) {
                if(frame.getEvents().get(e).type()==CpuSimulationEventType.COMPLETE)completionPosition=e;
                if(frame.getEvents().get(e).type()==CpuSimulationEventType.ARRIVAL && arrivalPosition<0)arrivalPosition=e;
            }
            if(completionPosition>=0 && arrivalPosition>=0)require(completionPosition<arrivalPosition,"Completion event precedes same-time arrival");
        }
        var longNameRequest=new CpuRequest("RR",1,"Lower number = higher priority",List.of(
                p("A".repeat(60_000),0,64,1),p("B",100,1,1),p("C",101,1,1),p("D",102,1,1)));
        require(engine.schedule(longNameRequest).getMakespan()==103,"Long-name workload remains valid for normal scheduling");
        boolean explanationBounded=false;
        try {
            var amplified=engine.scheduleWithTrace(longNameRequest);
            long chars=amplified.getFrames().stream().flatMap(f->f.getEvents().stream())
                    .mapToLong(e->e.reason().getDescription().length()).sum();
            System.out.println("OWNER_LONG_NAME_STORED_REASON_CHARS="+chars+" operations="+amplified.getTotalOperations());
        } catch(CpuSimulationException limit) { explanationBounded=true; }
        require(explanationBounded,"Explanation storage must be bounded separately from small operation count for valid long names");
        for(String algorithm : List.of("FCFS","SJF","Priority","RR","SRTF","MLFQ")) {
            for(String mode : List.of("Lower number = higher priority","Higher number = higher priority")) {
                for(List<ProcessTask> input : List.of(
                        List.of(p("P1",0,8,2),p("P2",1,4,1),p("P3",2,2,4),p("P4",3,1,3)),
                        List.of(p("P1",0,7,3),p("P2",4,2,2),p("P3",100,1,1),p("P4",100,3,4)),
                        List.of(p("P1",0,10,1),p("P2",0,10,2),p("P3",5,1,3),p("P4",50,1,4)))) {
                    CpuRequest request=new CpuRequest(algorithm,2,mode,input,4,8,16,5);
                    CpuSimulationTrace trace=engine.scheduleWithTrace(request);
                    Map<String,Long> executed=new HashMap<>();
                    int previousTime=0; String previousRunning=null;
                    int operationCount=0;
                    for(int index=0;index<trace.getFrameCount();index++) {
                        var frame=trace.getFrame(index);
                        require(frame.getIndex()==index,"Sequential frame index");
                        int elapsed=frame.getTimestamp()-previousTime;
                        require(elapsed>=0,"Monotonic frame time");
                        if(previousRunning!=null)executed.merge(previousRunning,(long)elapsed,Long::sum);
                        var states=trace.getProcessStatesAt(index);
                        require(states.size()==input.size(),"All processes reconstruct at every frame");
                        List<String> queued=new ArrayList<>(trace.getReadyQueueAt(index));
                        var levels=trace.getMlfqQueuesAt(index);
                        for(int level=0;level<levels.size();level++) {
                            for(String name : levels.get(level)) {
                                queued.add(name);
                                require(states.get(name).currentQueue()==level,"Queue membership agrees with level");
                            }
                        }
                        require(new HashSet<>(queued).size()==queued.size(),"No duplicate queue membership");
                        for(String name:queued)require(states.get(name).isReady(),"Only READY processes queued");
                        long runningCount=0;
                        for(var state : states.values()) {
                            long spent=executed.getOrDefault(state.name(),0L);
                            require(state.remainingBurst()==state.burst()-spent,"CPU conservation: "+algorithm+" "+state.name()+" frame"+index);
                            require(state.remainingBurst()>=0,"Remaining nonnegative");
                            require(state.isReady()==queued.contains(state.name()),"Every READY process queued exactly once");
                            if(state.isRunning()) {
                                runningCount++;
                                require(state.name().equals(frame.getRunningProcess()),"Running identity matches frame");
                                require(state.arrival()<=frame.getTimestamp(),"No execution before arrival");
                            }
                            if(index>0 && state.arrival()<=frame.getTimestamp())require(!state.isNotArrived(),"Arrivals visible at their timestamp");
                            if(state.isCompleted()) {
                                require(state.remainingBurst()==0,"Completed has zero remaining");
                                require(state.completionTime()<=frame.getTimestamp(),"Completion not in future");
                            }
                        }
                        require(runningCount==(frame.getRunningProcess()==null?0:1),"Exactly zero/one running process");
                        for(var event : frame.getEvents())require(event.timestamp()==frame.getTimestamp(),"Atomic events use frame timestamp");
                        operationCount+=frame.getEvents().size()+frame.getDelta().getOperationCount();
                        previousTime=frame.getTimestamp(); previousRunning=frame.getRunningProcess();
                    }
                    require(operationCount==trace.getTotalOperations(),"Every event/process/queue operation charged");
                    require(previousTime==trace.getResponse().getMakespan(),"Final frame reaches makespan");
                    require(previousRunning==null,"Final frame has no running process");
                    int cells=trace.getCheckpoints().stream().mapToInt(CpuSimulationCheckpoint::getCellCount).sum();
                    require(cells==trace.getTotalCheckpointCells(),"Every checkpoint cell charged");
                }
            }
        }
        System.out.println("CPU_SIMULATION_TRACE_OWNER_PASS checks="+checks);
    }
    private static ProcessTask p(String name,int arrival,int burst,int priority) { return new ProcessTask(name,arrival,burst,priority); }
    private static void require(boolean pass,String message) { checks++; if(!pass)throw new AssertionError(message); }
}
