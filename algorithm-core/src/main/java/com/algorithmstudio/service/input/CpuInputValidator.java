package com.algorithmstudio.service.input;

import com.algorithmstudio.model.*;
import java.util.*;
import static com.algorithmstudio.service.input.InputDiagnostic.Severity.*;

public final class CpuInputValidator implements CpuValidationService {
    public static final Set<String> CANONICAL_ALGORITHMS = Collections.unmodifiableSet(
            new LinkedHashSet<>(List.of("FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ"))
    );

    public static String normalizeAlgorithm(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if ("FCFS".equalsIgnoreCase(trimmed)) return "FCFS";
        if ("SJF".equalsIgnoreCase(trimmed)) return "SJF";
        if ("Priority".equalsIgnoreCase(trimmed) || "PRIORITY".equalsIgnoreCase(trimmed)) return "Priority";
        if ("RR".equalsIgnoreCase(trimmed) || "Round Robin".equalsIgnoreCase(trimmed) || "ROUND_ROBIN".equalsIgnoreCase(trimmed) || "ROUND ROBIN".equalsIgnoreCase(trimmed)) return "RR";
        if ("SRTF".equalsIgnoreCase(trimmed)) return "SRTF";
        if ("MLFQ".equalsIgnoreCase(trimmed)) return "MLFQ";
        return null;
    }

    @Override
    public List<InputDiagnostic> validate(CpuRequest r) {
        List<InputDiagnostic> issues = new ArrayList<>(); Set<String> names = new HashSet<>();
        if (r == null) {
            issues.add(new InputDiagnostic(ERROR, "Dữ liệu rỗng", "CpuRequest không được null.", "request"));
            return issues;
        }

        String normAlg = normalizeAlgorithm(r.getAlgorithm());
        if (normAlg == null) {
            issues.add(new InputDiagnostic(ERROR, "Thuật toán không hợp lệ",
                    "Thuật toán không được hỗ trợ: " + r.getAlgorithm() + ". Chỉ chấp nhận 6 thuật toán chuẩn: FCFS, SJF, Priority, RR, SRTF, MLFQ.", "algorithm"));
        }

        if (r.getProcesses() == null || r.getProcesses().size() < 4) {
            issues.add(new InputDiagnostic(ERROR, "Thiếu tiến trình", "Cần tối thiểu 4 tiến trình theo contract hiện tại.", "processes"));
        } else if (r.getProcesses().size() > 1000) {
            issues.add(new InputDiagnostic(ERROR, "Quá nhiều tiến trình", "Số lượng tiến trình vượt quá giới hạn tối đa 1000.", "processes"));
        }

        if (r.getProcesses() != null) {
            long timeline = 0, latest = 0;
            for (int i = 0; i < r.getProcesses().size(); i++) {
                ProcessTask p = r.getProcesses().get(i); String location = "processes[" + i + "]";
                if (p == null) {
                    issues.add(new InputDiagnostic(ERROR, "Tiến trình null", "Tiến trình không được null.", location));
                    continue;
                }
                if (p.getName() == null || p.getName().isBlank() || !p.getName().equals(p.getName().trim()) || p.getName().contains("\n") || p.getName().contains("\r") || !names.add(p.getName())) {
                    issues.add(new InputDiagnostic(ERROR, "Tên tiến trình không hợp lệ", "Tên phải duy nhất, không trống, không chứa xuống dòng/khoảng trắng hai đầu.", location + ".name"));
                } else if ("IDLE".equalsIgnoreCase(p.getName())) {
                    issues.add(new InputDiagnostic(ERROR, "Tên tiến trình được bảo lưu", "Tên 'IDLE' được bảo lưu cho khoảng thời gian CPU rảnh rỗi.", location + ".name"));
                }
                if (p.getBurst() <= 0) issues.add(new InputDiagnostic(ERROR, "Burst không hợp lệ", "Burst phải > 0.", location + ".burst"));
                if (p.getArrival() < 0) issues.add(new InputDiagnostic(ERROR, "Arrival không hợp lệ", "Arrival phải ≥ 0.", location + ".arrival"));
                timeline += Math.max(0, p.getBurst()); latest = Math.max(latest, p.getArrival());
            }
            if (timeline + latest > Integer.MAX_VALUE) {
                issues.add(new InputDiagnostic(ERROR, "Thời gian vượt phạm vi", "Tổng burst và arrival tối đa vượt phạm vi timeline 32-bit.", "processes"));
            }
        }

        if ("RR".equals(normAlg) && r.getQuantum() <= 0) {
            issues.add(new InputDiagnostic(ERROR, "Quantum không hợp lệ", "Quantum phải > 0 với RR.", "quantum"));
        }
        if ("Priority".equals(normAlg) && (r.getPriorityMode() == null || (!"Lower number = higher priority".equalsIgnoreCase(r.getPriorityMode()) && !"Higher number = higher priority".equalsIgnoreCase(r.getPriorityMode())))) {
            issues.add(new InputDiagnostic(ERROR, "Chế độ ưu tiên không hợp lệ", "Chọn cách diễn giải priority.", "priorityMode"));
        }
        if ("MLFQ".equals(normAlg)) {
            if (r.getMlfqQ0() <= 0) issues.add(new InputDiagnostic(ERROR, "Quantum Q0 không hợp lệ", "Quantum Q0 của MLFQ phải > 0.", "mlfqQ0"));
            if (r.getMlfqQ1() <= 0) issues.add(new InputDiagnostic(ERROR, "Quantum Q1 không hợp lệ", "Quantum Q1 của MLFQ phải > 0.", "mlfqQ1"));
            if (r.getMlfqQ2() <= 0) issues.add(new InputDiagnostic(ERROR, "Quantum Q2 không hợp lệ", "Quantum Q2 của MLFQ phải > 0.", "mlfqQ2"));
            if (r.getMlfqBoost() <= 0) issues.add(new InputDiagnostic(ERROR, "Chu kỳ boost không hợp lệ", "Chu kỳ boost của MLFQ phải > 0.", "mlfqBoost"));
        }
        return issues;
    }
}
