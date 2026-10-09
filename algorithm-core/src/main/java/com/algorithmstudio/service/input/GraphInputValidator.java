package com.algorithmstudio.service.input;

import com.algorithmstudio.model.GraphRequest;
import java.util.*;
import static com.algorithmstudio.service.input.InputDiagnostic.Severity.*;

public final class GraphInputValidator implements GraphValidationService {
    @Override
    public List<InputDiagnostic> validate(GraphRequest r) {
        List<InputDiagnostic> issues = new ArrayList<>();
        if (r == null) {
            issues.add(new InputDiagnostic(ERROR, "Dữ liệu rỗng", "GraphRequest không được null.", "request"));
            return issues;
        }

        if (r.getAlgorithm() == null || (!"Dijkstra".equalsIgnoreCase(r.getAlgorithm()) && !"A*".equalsIgnoreCase(r.getAlgorithm()))) {
            issues.add(new InputDiagnostic(ERROR, "Thuật toán không hợp lệ", "Thuật toán phải là Dijkstra hoặc A*.", "algorithm"));
        }
        if (r.getMode() == null || (!"Directed".equalsIgnoreCase(r.getMode()) && !"Undirected".equalsIgnoreCase(r.getMode()))) {
            issues.add(new InputDiagnostic(ERROR, "Chế độ đồ thị không hợp lệ", "Chế độ phải là Directed hoặc Undirected.", "mode"));
        }

        Set<String> nodes = new HashSet<>();
        if (r.getNodes() == null) {
            issues.add(new InputDiagnostic(ERROR, "Thiếu đỉnh", "Danh sách đỉnh không được null.", "nodes"));
        } else {
            for (int i = 0; i < r.getNodes().size(); i++) {
                String node = r.getNodes().get(i);
                if (node == null || node.isBlank() || !node.equals(node.trim()) || !nodes.add(node)) {
                    issues.add(new InputDiagnostic(ERROR, "Mã đỉnh không hợp lệ", "Đỉnh phải có tên duy nhất, không trống và không có khoảng trắng ở hai đầu.", "nodes[" + i + "]"));
                }
            }
        }

        if (nodes.size() < 10) {
            issues.add(new InputDiagnostic(ERROR, "Thiếu đỉnh", "Cần tối thiểu 10 đỉnh duy nhất.", "nodes"));
        }
        if (r.getSource() == null || !nodes.contains(r.getSource())) {
            issues.add(new InputDiagnostic(ERROR, "Nguồn không tồn tại", "Chọn nguồn trong danh sách đỉnh.", "source"));
        }
        if (r.getDestination() == null || !nodes.contains(r.getDestination())) {
            issues.add(new InputDiagnostic(ERROR, "Đích không tồn tại", "Chọn đích trong danh sách đỉnh.", "destination"));
        }

        Set<String> connected = new HashSet<>();
        Set<List<String>> seen = new HashSet<>();
        if (r.getEdges() != null) {
            for (int i = 0; i < r.getEdges().size(); i++) {
                Object[] edge = r.getEdges().get(i);
                String edgeLoc = "edges[" + i + "]";
                if (edge == null || edge.length < 3) {
                    issues.add(new InputDiagnostic(ERROR, "Cấu trúc cạnh không hợp lệ", "Cạnh phải là mảng đủ 3 phần tử [nguồn, đích, trọng số].", edgeLoc));
                    continue;
                }
                String u = edge[0] instanceof String s ? s : (edge[0] != null ? edge[0].toString() : null);
                String v = edge[1] instanceof String s ? s : (edge[1] != null ? edge[1].toString() : null);
                boolean uValid = u != null && nodes.contains(u);
                boolean vValid = v != null && nodes.contains(v);
                if (!uValid || !vValid) {
                    issues.add(new InputDiagnostic(ERROR, "Cạnh tham chiếu đỉnh lạ", "Cả hai đầu cạnh phải tồn tại trong nodes.", edgeLoc));
                } else {
                    connected.add(u);
                    connected.add(v);
                }

                Object rawW = edge[2];
                if (rawW instanceof Integer iw) {
                    if (iw < 0) {
                        issues.add(new InputDiagnostic(ERROR, "Trọng số âm", "Trọng số phải là số nguyên không âm.", edgeLoc + "[2]"));
                    }
                } else if (rawW instanceof Number nw) {
                    double dw = nw.doubleValue();
                    if (dw < 0) {
                        issues.add(new InputDiagnostic(ERROR, "Trọng số âm", "Trọng số phải là số nguyên không âm.", edgeLoc + "[2]"));
                    } else if (dw != Math.floor(dw) || dw > Integer.MAX_VALUE) {
                        issues.add(new InputDiagnostic(ERROR, "Trọng số không hợp lệ", "Trọng số phải là số nguyên không âm.", edgeLoc + "[2]"));
                    }
                } else if (rawW instanceof String sw) {
                    try {
                        int parsedW = Integer.parseInt(sw.trim());
                        if (parsedW < 0) {
                            issues.add(new InputDiagnostic(ERROR, "Trọng số âm", "Trọng số phải là số nguyên không âm.", edgeLoc + "[2]"));
                        }
                    } catch (NumberFormatException nfe) {
                        issues.add(new InputDiagnostic(ERROR, "Trọng số không hợp lệ", "Trọng số phải là số nguyên không âm.", edgeLoc + "[2]"));
                    }
                } else {
                    issues.add(new InputDiagnostic(ERROR, "Trọng số không hợp lệ", "Trọng số phải là số nguyên không âm.", edgeLoc + "[2]"));
                }

                if (u != null && v != null) {
                    if (u.equals(v)) {
                        issues.add(new InputDiagnostic(WARNING, "Cạnh khuyên", "Cạnh nối một đỉnh với chính nó.", edgeLoc));
                    }
                    List<String> key = "Undirected".equalsIgnoreCase(r.getMode()) && u.compareTo(v) > 0 ? List.of(v, u) : List.of(u, v);
                    if (!seen.add(key)) {
                        issues.add(new InputDiagnostic(WARNING, "Cạnh trùng", "Có nhiều cạnh giữa cùng cặp đỉnh; dữ liệu được giữ nguyên.", edgeLoc));
                    }
                }
            }
        }
        for (String node : nodes) {
            if (!connected.contains(node)) {
                issues.add(new InputDiagnostic(ERROR, "Đỉnh tách rời", "Đỉnh " + node + " không tham gia cạnh nào.", "nodes"));
            }
        }
        return issues;
    }
}
