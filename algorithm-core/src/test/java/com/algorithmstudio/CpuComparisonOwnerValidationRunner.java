package com.algorithmstudio;

import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.model.*;
import java.util.*;

/** Independent hand-calculated default workload, rather than the implementation as oracle. */
public final class CpuComparisonOwnerValidationRunner {
    public static void main(String[] args) throws Exception {
        String data = """
            [{"name":"P1","arrival":0,"burst":5,"priority":2},
             {"name":"P2","arrival":1,"burst":3,"priority":1},
             {"name":"P3","arrival":2,"burst":6,"priority":4},
             {"name":"P4","arrival":3,"burst":2,"priority":3},
             {"name":"P5","arrival":5,"burst":4,"priority":2},
             {"name":"P6","arrival":6,"burst":5,"priority":1}]
            """;
        var snapshot = CpuComparisonSnapshot.capture(data,"3","Lower number = higher priority","2","4","8","20");
        var result = new DefaultCpuComparisonService().compare(snapshot);
        // Numerators from independent timelines; denominator is the six input processes.
        double[][] sums = {{46,71,46},{38,63,38},{45,70,45},{58,83,30},{36,61,31},{64,89,13}};
        int checks=0;
        for (int i=0;i<6;i++) {
            var e=result.getChartEntries().get(i);
            double[] actual={e.getAvgWait(),e.getAvgTurnaround(),e.getAvgResponse()};
            for(int j=0;j<3;j++) {
                checks++;
                if(Math.abs(actual[j]-sums[i][j]/6)>1e-9)
                    throw new AssertionError(e.getAlgorithm()+" metric "+j+" expected "+sums[i][j]/6+" actual "+actual[j]);
            }
        }
        List<String> ranking=result.getRankedEntries().stream().map(CpuAlgorithmMetricEntry::getAlgorithm).toList();
        checks++;
        if(!ranking.equals(List.of("SRTF","SJF","Priority","FCFS","RR","MLFQ"))) throw new AssertionError("Default ranking: "+ranking);
        checks++;
        if(!result.getEntry("SRTF").isBestWait() || !result.getEntry("SRTF").isBestTurnaround()) throw new AssertionError("Default best badges");
        checks++;
        if(!(result.getEntry("MLFQ").getAvgResponse()<result.getEntry("SRTF").getAvgResponse())) throw new AssertionError("Ranking does not imply best RT");
        System.out.println("CPU_COMPARISON_OWNER_PASS checks="+checks);
    }
}
