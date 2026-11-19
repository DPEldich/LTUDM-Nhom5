package com.algorithmstudio;

import com.algorithmstudio.service.input.*;
import com.algorithmstudio.service.DemoAlgorithmAdapter;
import java.util.*;

public final class GraphInputValidationRunner {
    private static int checks;
    public static void main(String[] args) throws Exception {
        GraphInputParser parser = new GraphInputParser(); GraphInputValidator validator = new GraphInputValidator();
        String text = "nodes: A B C D E F G H I J K L\nA B 4\nB C 1\nC D 2\nD E 1\nE F 1\nF G 1\nG H 1\nH I 1\nI J 1\nJ K 1\nK L 1";
        var request = parser.parse(text,"Plaintext","Dijkstra","Undirected","A","L");
        require(validator.validate(request).isEmpty(), "Valid plaintext");
        String canonical = parser.canonical(request);
        var copy = parser.parse(canonical,"JSON","Dijkstra","Directed","A","L");
        require(copy.getNodes().equals(request.getNodes()) && copy.getEdges().size() == 11, "Canonical round trip");
        StringBuilder xml = new StringBuilder("<graph><nodes>");
        for (String node : request.getNodes()) xml.append("<node>").append(node).append("</node>");
        xml.append("</nodes><edges>");
        for (Object[] edge : request.getEdges()) xml.append("<edge source=\"").append(edge[0]).append("\" target=\"").append(edge[1]).append("\" weight=\"").append(edge[2]).append("\"/>");
        xml.append("</edges></graph>");
        require(parser.canonical(parser.parse(xml.toString(),"XML","Dijkstra","Undirected","A","L")).equals(canonical), "XML equivalent");
        reject(() -> parser.parse("<!DOCTYPE graph [<!ENTITY x SYSTEM 'file:///C:/Windows/win.ini'>]><graph><nodes><node>&x;</node></nodes></graph>","XML","Dijkstra","Undirected","A","L"), "XXE rejected");
        for (String weight : List.of("1.5", "2147483648", "\"4\"", "null")) reject(() -> parser.parse(canonical.replace("4\n",weight + "\n"),"JSON","Dijkstra","Undirected","A","L"), "Bad weight " + weight);
        reject(() -> parser.parse("{nodes:[]}","JSON","Dijkstra","Undirected","A","L"), "Strict JSON");
        reject(() -> parser.parse(canonical + " {}","JSON","Dijkstra","Undirected","A","L"), "Trailing JSON");
        var bad = parser.parse(text.replace("K L 1", "K K 1"),"Plaintext","Dijkstra","Undirected","A","L");
        require(validator.validate(bad).stream().anyMatch(d -> d.title().equals("Đỉnh tách rời")), "Isolated error");
        request.setSource("UNKNOWN"); require(validator.validate(request).stream().anyMatch(d -> d.title().equals("Nguồn không tồn tại")), "Source error");
        request.setSource("A"); request.getNodes().add("A"); require(validator.validate(request).stream().anyMatch(d -> d.title().equals("Mã đỉnh không hợp lệ")), "Duplicate node error");
        request.getNodes().remove(request.getNodes().size()-1);
        var response = new DemoAlgorithmAdapter().solveShortestPath(request);
        require(response.getTotalCost() == 15 && response.getPath().equals(List.of("A","B","C","D","E","F","G","H","I","J","K","L")), "Protected graph demo regression");
        System.out.println("GRAPH_INPUT_PASS checks=" + checks);
    }
    private static void require(boolean ok, String label) { checks++; if (!ok) throw new AssertionError(label); }
    private static void reject(Runnable action, String label) { boolean failed=false; try { action.run(); } catch (IllegalArgumentException ex) { failed=true; } require(failed,label); }
}
