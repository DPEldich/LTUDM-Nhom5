package com.algorithmstudio.service.input;

import com.algorithmstudio.model.GraphRequest;
import com.google.gson.*;
import java.util.*;
import org.w3c.dom.Element;

public final class GraphInputParser {
    public GraphRequest parse(String raw, String format, String algorithm, String mode, String source, String destination) {
        InputSupport.checkSize(raw);
        List<String> nodes = new ArrayList<>();
        List<Object[]> edges = new ArrayList<>();
        switch (format) {
            case "JSON" -> {
                JsonElement root = InputSupport.parseJson(raw);
                if (!root.isJsonObject()) throw new InputValidationException("Graph JSON phải là object có nodes và edges.");
                JsonObject json = root.getAsJsonObject();
                if (!json.has("nodes") || !json.get("nodes").isJsonArray() || !json.has("edges") || !json.get("edges").isJsonArray())
                    throw new InputValidationException("Thiếu mảng nodes hoặc edges.");
                int i = 0;
                for (JsonElement node : json.getAsJsonArray("nodes")) nodes.add(InputSupport.string(node, "nodes[" + i++ + "]"));
                i = 0;
                for (JsonElement edge : json.getAsJsonArray("edges")) {
                    String field = "edges[" + i++ + "]";
                    if (!edge.isJsonArray() || edge.getAsJsonArray().size() != 3) throw new InputValidationException(field + " cần đúng [nguồn, đích, trọng số].");
                    JsonArray a = edge.getAsJsonArray();
                    edges.add(new Object[]{InputSupport.string(a.get(0), field + "[0]"), InputSupport.string(a.get(1), field + "[1]"), InputSupport.integer(a.get(2), field + "[2]")});
                }
            }
            case "Plaintext" -> {
                LinkedHashSet<String> inferred = new LinkedHashSet<>();
                int lineNumber = 0;
                for (String line : raw.split("\\R")) {
                    lineNumber++;
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    if (line.startsWith("nodes:")) {
                        nodes.addAll(Arrays.asList(line.substring(6).trim().split("\\s+")));
                        continue;
                    }
                    String[] fields = line.split("\\s+");
                    if (fields.length != 3) throw new InputValidationException("Dòng " + lineNumber + ": cần nguồn đích trọng_số.");
                    inferred.add(fields[0]); inferred.add(fields[1]);
                    edges.add(new Object[]{fields[0], fields[1], InputSupport.integer(fields[2], "Dòng " + lineNumber + " trọng số")});
                }
                if (nodes.isEmpty()) nodes.addAll(inferred);
            }
            case "XML" -> {
                Element root = InputSupport.xml(raw).getDocumentElement();
                if (!"graph".equals(root.getTagName())) throw new InputValidationException("XML cần phần tử gốc graph.");
                var nodeElements = root.getElementsByTagName("node");
                for (int i = 0; i < nodeElements.getLength(); i++) nodes.add(nodeElements.item(i).getTextContent().trim());
                var edgeElements = root.getElementsByTagName("edge");
                for (int i = 0; i < edgeElements.getLength(); i++) {
                    Element e = (Element) edgeElements.item(i);
                    edges.add(new Object[]{e.getAttribute("source"), e.getAttribute("target"), InputSupport.integer(e.getAttribute("weight"), "edge[" + i + "].weight")});
                }
            }
            case "Console" -> {
                return new GraphConsoleParser().parse(raw, algorithm, mode, source, destination);
            }
            default -> throw new InputValidationException("Định dạng không được hỗ trợ: " + format);
        }
        return new GraphRequest(algorithm, mode, source.trim(), destination.trim(), nodes, edges);
    }
    public String canonical(GraphRequest request) {
        JsonObject json = new JsonObject();
        json.add("nodes", InputSupport.JSON.toJsonTree(request.getNodes()));
        json.add("edges", InputSupport.JSON.toJsonTree(request.getEdges()));
        json.addProperty("source", request.getSource()); json.addProperty("destination", request.getDestination());
        return InputSupport.JSON.toJson(json);
    }
}
