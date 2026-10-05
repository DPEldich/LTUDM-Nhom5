package com.algorithmstudio;

import com.algorithmstudio.service.input.*;
import com.algorithmstudio.service.DemoAlgorithmAdapter;
import java.util.*;

public final class CpuInputValidationRunner {
    private static int checks;
    public static void main(String[] args) throws Exception {
        CpuInputParser p = new CpuInputParser(); CpuInputValidator v = new CpuInputValidator();
        String text = "P1 0 5 2\nP2 1 3 1\nP3 2 6 4\nP4 3 2 3\nP5 5 4 2\nP6 6 5 1";
        String csv = "name,arrival,burst,priority\r\n" + text.replace(' ', ',');
        for (String algorithm : List.of("FCFS","SJF","Priority","RR")) {
            var r = p.parse(text,"Plaintext",algorithm,"3","Lower number = higher priority");
            require(v.validate(r).isEmpty(), "Valid " + algorithm);
            require(p.canonical(p.parse(csv,"CSV",algorithm,"3",r.getPriorityMode())).equals(p.canonical(r)), "CSV equivalent " + algorithm);
            require(p.canonical(p.parse(p.canonical(r),"JSON",algorithm,"3",r.getPriorityMode())).equals(p.canonical(r)), "JSON equivalent " + algorithm);
            var res = new DemoAlgorithmAdapter().scheduleCpu(r);
            require(res.getMetrics().size() == 6 && res.getMakespan() == 25, "Protected schedule " + algorithm);
            if ("RR".equals(algorithm)) require(res.getAvgWait() == 6.8 && res.getSegments().size() == 10, "RR sample regression");
        }
        var r = p.parse(csv.replace("P1", "\"P,1\""),"CSV","FCFS","n/a","Lower number = higher priority");
        require(r.getProcesses().get(0).getName().equals("P,1"), "Quoted CSV name");
        require(v.validate(p.parse(text.replace("P2", "P1"),"Plaintext","RR","3","Lower number = higher priority")).size() > 0, "Duplicate names");
        require(v.validate(p.parse(text.replace("P1 0 5 2", "P1 -1 0 2"),"Plaintext","RR","0","Lower number = higher priority")).size() == 3, "Arrival burst quantum errors");
        reject(() -> p.parse(text,"Plaintext","RR","abc","Lower number = higher priority"), "Invalid quantum");
        reject(() -> p.parse("[{\"name\":\"P1\",\"arrival\":0,\"burst\":1}]","JSON","Priority","3","Lower number = higher priority"), "Priority required");
        reject(() -> p.parse("P1,0,1.5,1","CSV","RR","3","Lower number = higher priority"), "Fraction rejected");
        reject(() -> p.parse("\"P1,0,1,1","CSV","RR","3","Lower number = higher priority"), "Unclosed CSV quote");
        reject(() -> p.parse("\"P1\"extra,0,1,1","CSV","RR","3","Lower number = higher priority"), "Trailing quoted CSV content");
        reject(() -> p.parse("[null]","JSON","RR","3","Lower number = higher priority"), "Malformed process element");
        require(v.validate(p.parse("[]","JSON","RR","3","Lower number = higher priority")).size() == 1, "Empty process list");
        require(v.validate(p.parse(text.replace("P1 0 5 2","P1 0 2147483647 2"),"Plaintext","FCFS","3","Lower number = higher priority")).stream().anyMatch(d -> d.title().equals("Thời gian vượt phạm vi")), "Timeline overflow");
        System.out.println("CPU_INPUT_PASS checks=" + checks);
    }
    private static void require(boolean ok, String label) { checks++; if (!ok) throw new AssertionError(label); }
    private static void reject(Runnable action, String label) { boolean failed=false; try { action.run(); } catch (IllegalArgumentException ex) { failed=true; } require(failed,label); }
}
