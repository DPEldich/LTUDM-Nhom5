package com.algorithmstudio.service.input;

import com.algorithmstudio.model.GraphRequest;
import com.google.gson.JsonObject;

/**
 * Pure one-way serializers converting valid Graph Console snapshots
 * into existing canonical JSON, Plaintext, and XML schemas (INPUT-CONSOLE-01).
 * <p>
 * No reverse converter from JSON/Plaintext/XML to Console is provided per approved specification.
 */
public final class GraphConsoleSerializers {

    private GraphConsoleSerializers() {}

    /**
     * Serializes GraphRequest to Canonical JSON format.
     */
    public static String toJson(GraphRequest request) {
        if (request == null) return "";
        JsonObject json = new JsonObject();
        json.add("nodes", InputSupport.JSON.toJsonTree(request.getNodes()));
        json.add("edges", InputSupport.JSON.toJsonTree(request.getEdges()));
        json.addProperty("source", request.getSource() != null ? request.getSource() : "1");
        json.addProperty("destination", request.getDestination() != null ? request.getDestination() : "1");
        String output = InputSupport.JSON.toJson(json);
        InputSupport.checkSize(output);
        return output;
    }

    /**
     * Serializes GraphRequest to Plaintext format with nodes: header line.
     */
    public static String toPlaintext(GraphRequest request) {
        if (request == null) return "";
        StringBuilder sb = new StringBuilder();
        if (request.getNodes() != null && !request.getNodes().isEmpty()) {
            sb.append("nodes: ");
            for (int i = 0; i < request.getNodes().size(); i++) {
                if (i > 0) sb.append(' ');
                sb.append(request.getNodes().get(i));
            }
            sb.append("\n");
        }
        if (request.getEdges() != null) {
            for (Object[] edge : request.getEdges()) {
                if (edge != null && edge.length >= 3) {
                    sb.append(edge[0]).append(' ')
                      .append(edge[1]).append(' ')
                      .append(edge[2]).append("\n");
                }
            }
        }
        String output = sb.toString();
        InputSupport.checkSize(output);
        return output;
    }

    /**
     * Serializes GraphRequest to XML format.
     */
    public static String toXml(GraphRequest request) {
        if (request == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<graph>\n");
        sb.append("  <nodes>\n");
        if (request.getNodes() != null) {
            for (String node : request.getNodes()) {
                sb.append("    <node>").append(escapeXml(node)).append("</node>\n");
            }
        }
        sb.append("  </nodes>\n");
        sb.append("  <edges>\n");
        if (request.getEdges() != null) {
            for (Object[] edge : request.getEdges()) {
                if (edge != null && edge.length >= 3) {
                    sb.append("    <edge source=\"").append(escapeXml(String.valueOf(edge[0])))
                      .append("\" target=\"").append(escapeXml(String.valueOf(edge[1])))
                      .append("\" weight=\"").append(edge[2]).append("\"/>\n");
                }
            }
        }
        sb.append("  </edges>\n");
        sb.append("</graph>\n");
        String output = sb.toString();
        InputSupport.checkSize(output);
        return output;
    }

    private static String escapeXml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;")
                   .replace("\"", "&quot;")
                   .replace("'", "&apos;");
    }
}
