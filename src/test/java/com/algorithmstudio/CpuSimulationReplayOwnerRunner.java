package com.algorithmstudio;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.service.cpu.replay.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

/** Independent replay oracle uses Gantt-prefix CPU consumption and absolute fake-clock values. */
public final class CpuSimulationReplayOwnerRunner {
    private static int checks;
    public static void main(String[] args) throws Exception {
        CpuSchedulingEngine engine=new CpuSchedulingEngine();
        var idleTrace=engine.scheduleWithTrace(request("FCFS",List.of(p("I1",0,1),p("I2",1_000_000_000,1))));
        var idleClock=new AtomicLong(); var idle=new CpuReplaySession(idleTrace,idleClock::get);
        idle.stepNext(); idle.stepNext();
        near(idle.getSimulatedTime(),1,"Idle begins immediately after first completion");
        require(idle.getView().isIdle(),"Long idle frame has no running process");
        idle.play(); idleClock.set(500_000_000L); idle.tick();
        near(idle.getSimulatedTime(),500_000_000.5,"Billion-unit idle half interval is half wall second");
        require(idle.getView().isIdle(),"No early arrival during compressed idle");
        idleClock.set(1_000_000_000L); idle.tick();
        near(idle.getSimulatedTime(),1_000_000_000,"Long idle ends after exactly one wall second");
        var input=List.of(p("P1",0,8),p("P2",1,4),p("P3",2,2),p("P4",3,1));
        var trace=engine.scheduleWithTrace(request("SRTF",input));
        var clock=new AtomicLong();
        var session=new CpuReplaySession(trace,clock::get);
        require(session.getState()==CpuReplayState.READY && session.getCurrentFrameIndex()==0,"Ready pre-admission baseline");
        require(!session.getView().canReset() && !session.getView().canStepPrevious(),"Initial controls disabled");
        session.play();
        require(session.getCurrentFrameIndex()==1,"Same-time initial dispatch is atomic");
        clock.set(500_000_000L); session.tick();
        near(session.getSimulatedTime(),0.5,"Half first interval");
        near(session.getView().getProcess("P1").remainingBurst(),7.5,"Genuine remaining at half interval");
        require(session.getView().getProcess("P1").getResponseTime().isEmpty(),"Known RT still hidden before completion");
        session.pause();
        clock.set(20_500_000_000L); session.tick();
        near(session.getSimulatedTime(),0.5,"Paused wall time excluded");
        session.play(); clock.set(20_750_000_000L); session.tick();
        near(session.getSimulatedTime(),0.75,"Resume continues position");
        session.setSpeed(2); clock.set(21_000_000_000L); session.tick();
        near(session.getSimulatedTime(),1.25,"Speed changes only following elapsed time");
        near(session.getView().getProcess("P2").remainingBurst(),3.75,"After preemption interpolation belongs to P2");
        session.stepPrevious(); require(session.getCurrentFrameIndex()==2,"Partial previous uses left boundary");
        session.stepPrevious(); require(session.getCurrentFrameIndex()==1,"Exact previous uses adjacent frame");
        session.stepPrevious(); require(session.getCurrentFrameIndex()==0,"Preadmission individually reachable");
        require(!session.getView().canReset(),"No reset work exists at exact frame0 even when PAUSED");
        session.reset(); require(session.getTrace()==trace && session.getSpeed()==2,"Reset preserves immutable trace and speed");

        // Nanosecond rounding must not move the playhead of a billion-unit interval.
        var large=engine.scheduleWithTrace(request("FCFS",List.of(p("L",0,1_000_000_000))));
        var tinyClock=new AtomicLong();
        var precision=new CpuReplaySession(large,tinyClock::get);
        precision.setSpeed(.5); precision.play(); tinyClock.set(1); precision.tick();
        near(precision.getSimulatedTime(),.5,"One nanosecond at half speed on large interval");
        precision.setSpeed(2); near(precision.getSimulatedTime(),.5,"Speed setter preserves exact playhead");
        tinyClock.set(2); precision.tick();
        near(precision.getSimulatedTime(),2.5,"No rescale rounding drops fractional elapsed at speed change");
        var edgeTrace=engine.scheduleWithTrace(request("FCFS",List.of(p("E1",0,1),p("E2",0,1_000_000_000))));
        var edgeClock=new AtomicLong(); var edge=new CpuReplaySession(edgeTrace,edgeClock::get);
        edge.setSpeed(.5); edge.play(); edgeClock.set(1); edge.tick(); edge.setSpeed(2);
        edgeClock.set(500_000_001L); edge.tick();
        near(edge.getSimulatedTime(),1.5,"Fractional wall-time overshoot retained across interval boundary");
        var negativeClock=new AtomicLong(-2_000_000_000L);
        var signedOrigin=new CpuReplaySession(trace,negativeClock::get);
        signedOrigin.play(); negativeClock.set(-1_500_000_000L); signedOrigin.tick();
        near(signedOrigin.getSimulatedTime(),.5,"Monotonic nanoclock may have a negative origin");

        // All control paths must ignore a backwards clock, not re-anchor into an already consumed past.
        var backClock=new AtomicLong(); var backwards=new CpuReplaySession(trace,backClock::get);
        backwards.play(); backClock.set(400_000_000L); backwards.tick();
        backClock.set(300_000_000L); backwards.pause(); backwards.play();
        backClock.set(400_000_000L); backwards.tick();
        near(backwards.getSimulatedTime(),.4,"Pause/resume cannot recount time after backwards clock");

        for(String algorithm:List.of("FCFS","SJF","Priority","RR","SRTF","MLFQ")) {
            var eachTrace=engine.scheduleWithTrace(request(algorithm,input));
            var eachClock=new AtomicLong(); var replay=new CpuReplaySession(eachTrace,eachClock::get);
            for(int index=0;index<eachTrace.getFrameCount();index++) {
                require(replay.getCurrentFrameIndex()==index,"Sequential manual replay");
                verifyPrefix(replay.getView(),eachTrace);
                if(index<eachTrace.getFrameCount()-1)replay.stepNext();
            }
            var finished=replay.getView();
            require(finished.getState()==CpuReplayState.FINISHED && !finished.canStepNext() && !finished.canPlay(),"Terminal state has no auto-loop");
            double expectedWait=eachTrace.getResponse().getAvgWait();
            finished.getFinalResponseOrThrow().setAvgWait(999);
            near(finished.getAvgWaitOrThrow(),expectedWait,"Finished view finalResponse getter defensively copies mutable DTO");
            near(replay.getView().getAvgWaitOrThrow(),expectedWait,"External DTO mutation cannot alter session statistics");
            for(int index=eachTrace.getFrameCount()-2;index>=0;index--) {
                replay.stepPrevious(); require(replay.getCurrentFrameIndex()==index,"Reverse replay across boundaries");
                verifyPrefix(replay.getView(),eachTrace);
            }
            replay.reset(); eachClock.set(0); replay.play();
            for(int pulse=1;pulse<=2*(eachTrace.getFrameCount()+1);pulse++) {
                eachClock.set(pulse*500_000_000L); replay.tick(); verifyPrefix(replay.getView(),eachTrace);
            }
            require(replay.getState()==CpuReplayState.FINISHED,"Continuous replay reaches terminal");
            replay.close(); replay.close(); require(replay.isClosed(),"Idempotent disposal");
        }
        System.out.println("CPU_SIMULATION_REPLAY_OWNER_PASS checks="+checks);
    }
    private static void verifyPrefix(CpuReplayView view,CpuSimulationTrace trace) {
        double time=view.getSimulatedTime();
        for(var state:view.getOrderedProcessStates()) {
            double spent=0;
            for(var segment:trace.getResponse().getSegments())if(segment.getName().equals(state.name()))
                spent+=Math.max(0,Math.min(time,segment.getEnd())-segment.getStart());
            near(state.remainingBurst(),state.burst()-spent,"Remaining matches genuine Gantt CPU prefix");
            near(state.executedBurst(),spent,"Executed time matches independent prefix");
            if(!state.isCompleted())require(state.getCompletionTime().isEmpty() && state.getWaitingTime().isEmpty()
                    && state.getTurnaroundTime().isEmpty() && state.getResponseTime().isEmpty(),"Completion metrics hidden");
        }
        int index=view.getCurrentFrameIndex();
        require(view.getReadyQueue().equals(trace.getReadyQueueAt(index)),"Ready order matches immutable trace");
        require(view.getMlfqQueues().equals(trace.getMlfqQueuesAt(index)),"MLFQ order matches immutable trace");
        require(view.isFinalStatisticsAvailable()==(view.getState()==CpuReplayState.FINISHED),"Final statistics gated");
    }
    private static CpuRequest request(String algorithm,List<ProcessTask> input) {return new CpuRequest(algorithm,2,"Lower number = higher priority",input,2,4,8,5);}
    private static ProcessTask p(String name,int arrival,int burst){return new ProcessTask(name,arrival,burst,1);}
    private static void near(double actual,double expected,String why){require(Math.abs(actual-expected)<1e-6,why+" expected="+expected+" actual="+actual);}
    private static void require(boolean good,String why){checks++;if(!good)throw new AssertionError(why);}
}
