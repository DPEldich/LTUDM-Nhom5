package com.algorithmstudio.service.input;

import com.algorithmstudio.model.GraphRequest;
import java.util.*;
import static com.algorithmstudio.service.input.InputDiagnostic.Severity.*;

public final class GraphInputValidator {
    public List<InputDiagnostic> validate(GraphRequest r) {
        List<InputDiagnostic> issues = new ArrayList<>();
        Set<String> nodes = new HashSet<>();
        for (int i = 0; i < r.getNodes().size(); i++) {
            String node = r.getNodes().get(i);
            if (node.isBlank() || !node.equals(node.trim()) || !nodes.add(node))
                issues.add(new InputDiagnostic(ERROR, "Mã đỉnh không hợp lệ", "Đỉnh phải có tên duy nhất, không trống và không có khoảng trắng ở hai đầu.", "nodes[" + i + "]"));
        }
        if (nodes.size() < 10) issues.add(new InputDiagnostic(ERROR, "Thiếu đỉnh", "Cần tối thiểu 10 đỉnh duy nhất.", "nodes"));
        if (!nodes.contains(r.getSource())) issues.add(new InputDiagnostic(ERROR, "Nguồn không tồn tại", "Chọn nguồn trong danh sách đỉnh.", "source"));
        if (!nodes.contains(r.getDestination())) issues.add(new InputDiagnostic(ERROR, "Đích không tồn tại", "Chọn đích trong danh sách đỉnh.", "destination"));
        Set<String> connected = new HashSet<>();
        Set<List<String>> seen = new HashSet<>();
        for (int i = 0; i < r.getEdges().size(); i++) {
            Object[] edge = r.getEdges().get(i); String u = (String) edge[0], v = (String) edge[1];
            if (!nodes.contains(u) || !nodes.contains(v)) issues.add(new InputDiagnostic(ERROR, "Cạnh tham chiếu đỉnh lạ", "Cả hai đầu cạnh phải tồn tại trong nodes.", "edges[" + i + "]"));
            else { connected.add(u); connected.add(v); }
            if ((Integer) edge[2] < 0) issues.add(new InputDiagnostic(ERROR, "Trọng số âm", "Trọng số phải là số nguyên không âm.", "edges[" + i + "][2]"));
            if (u.equals(v)) issues.add(new InputDiagnostic(WARNING, "Cạnh khuyên", "Cạnh nối một đỉnh với chính nó.", "edges[" + i + "]"));
            List<String> key = "Undirected".equals(r.getMode()) && u.compareTo(v) > 0 ? List.of(v, u) : List.of(u, v);
            if (!seen.add(key)) issues.add(new InputDiagnostic(WARNING, "Cạnh trùng", "Có nhiều cạnh giữa cùng cặp đỉnh; dữ liệu được giữ nguyên.", "edges[" + i + "]"));
        }
        for (String node : nodes) if (!connected.contains(node)) issues.add(new InputDiagnostic(ERROR, "Đỉnh tách rời", "Đỉnh " + node + " không tham gia cạnh nào.", "nodes"));
        if (nodes.stream().anyMatch(n -> !n.matches("[A-L]"))) issues.add(new InputDiagnostic(WARNING, "Giới hạn hiển thị đồ thị", "Canvas hiện đặt vị trí cố định cho A–L; các tên khác có thể chồng nhau. Dữ liệu vẫn giữ nguyên.", "nodes"));
        return issues;
    }
}
