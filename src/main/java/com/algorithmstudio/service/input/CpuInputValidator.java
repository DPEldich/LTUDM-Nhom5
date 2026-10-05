package com.algorithmstudio.service.input;

import com.algorithmstudio.model.*;
import java.util.*;
import static com.algorithmstudio.service.input.InputDiagnostic.Severity.*;

public final class CpuInputValidator {
    public List<InputDiagnostic> validate(CpuRequest r) {
        List<InputDiagnostic> issues = new ArrayList<>(); Set<String> names = new HashSet<>();
        if (r.getProcesses().size() < 4) issues.add(new InputDiagnostic(ERROR,"Thiếu tiến trình","Cần tối thiểu 4 tiến trình theo contract hiện tại.","processes"));
        long timeline = 0, latest = 0;
        for (int i=0; i<r.getProcesses().size(); i++) {
            ProcessTask p = r.getProcesses().get(i); String location = "processes[" + i + "]";
            if (p.getName().isBlank() || !p.getName().equals(p.getName().trim()) || p.getName().contains("\n") || p.getName().contains("\r") || !names.add(p.getName()))
                issues.add(new InputDiagnostic(ERROR,"Tên tiến trình không hợp lệ","Tên phải duy nhất, không trống, không chứa xuống dòng/khoảng trắng hai đầu.",location + ".name"));
            if (p.getBurst() <= 0) issues.add(new InputDiagnostic(ERROR,"Burst không hợp lệ","Burst phải > 0.",location + ".burst"));
            if (p.getArrival() < 0) issues.add(new InputDiagnostic(ERROR,"Arrival không hợp lệ","Arrival phải ≥ 0.",location + ".arrival"));
            timeline += Math.max(0, p.getBurst()); latest = Math.max(latest, p.getArrival());
        }
        if (timeline + latest > Integer.MAX_VALUE) issues.add(new InputDiagnostic(ERROR,"Thời gian vượt phạm vi","Tổng burst và arrival tối đa vượt phạm vi timeline 32-bit.","processes"));
        if ("RR".equals(r.getAlgorithm()) && r.getQuantum() <= 0) issues.add(new InputDiagnostic(ERROR,"Quantum không hợp lệ","Quantum phải > 0 với RR.","quantum"));
        if ("Priority".equals(r.getAlgorithm()) && !List.of("Lower number = higher priority","Higher number = higher priority").contains(r.getPriorityMode()))
            issues.add(new InputDiagnostic(ERROR,"Chế độ ưu tiên không hợp lệ","Chọn cách diễn giải priority.","priorityMode"));
        return issues;
    }
}
