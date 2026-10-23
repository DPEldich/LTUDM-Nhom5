package com.algorithmstudio.service.input;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.ProcessTask;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * Pure one-way serializers converting valid CPU Console snapshots into existing
 * canonical JSON, Plaintext, and CSV schemas (INPUT-CPU-CONSOLE-01).
 * <p>
 * Specifications:
 * <ul>
 *   <li>One-way conversion only: no reverse converter.</li>
 *   <li>Preserves original row order, canonical 'P#' process IDs, and all four fields (name, arrival, burst, priority).</li>
 *   <li>JSON: [{ "name": "...", "arrival": ..., "burst": ..., "priority": ... }, ...]</li>
 *   <li>Plaintext: one line per process 'name arrival burst priority'.</li>
 *   <li>CSV: header 'name,arrival,burst,priority' followed by one line per process 'name,arrival,burst,priority'.</li>
 *   <li>Enforces 2 MB size cap via InputSupport.checkSize().</li>
 * </ul>
 */
public final class CpuConsoleSerializers {

    private CpuConsoleSerializers() {}

    /**
     * Serializes CpuRequest processes to Canonical JSON array format.
     */
    public static String toJson(CpuRequest request) {
        if (request == null || request.getProcesses() == null) return "[]";
        JsonArray array = new JsonArray();
        for (ProcessTask task : request.getProcesses()) {
            if (task == null) continue;
            JsonObject obj = new JsonObject();
            obj.addProperty("name", task.getName());
            obj.addProperty("arrival", task.getArrival());
            obj.addProperty("burst", task.getBurst());
            obj.addProperty("priority", task.getPriority());
            array.add(obj);
        }
        String output = InputSupport.JSON.toJson(array);
        InputSupport.checkSize(output);
        return output;
    }

    /**
     * Serializes CpuRequest processes to Plaintext format (name arrival burst priority).
     */
    public static String toPlaintext(CpuRequest request) {
        if (request == null || request.getProcesses() == null) return "";
        StringBuilder sb = new StringBuilder();
        for (ProcessTask task : request.getProcesses()) {
            if (task == null) continue;
            sb.append(task.getName()).append(' ')
              .append(task.getArrival()).append(' ')
              .append(task.getBurst()).append(' ')
              .append(task.getPriority()).append('\n');
        }
        String output = sb.toString();
        InputSupport.checkSize(output);
        return output;
    }

    /**
     * Serializes CpuRequest processes to CSV format with header (name,arrival,burst,priority).
     */
    public static String toCsv(CpuRequest request) {
        if (request == null || request.getProcesses() == null) return "name,arrival,burst,priority\n";
        StringBuilder sb = new StringBuilder();
        sb.append("name,arrival,burst,priority\n");
        for (ProcessTask task : request.getProcesses()) {
            if (task == null) continue;
            sb.append(escapeCsvField(task.getName())).append(',')
              .append(task.getArrival()).append(',')
              .append(task.getBurst()).append(',')
              .append(task.getPriority()).append('\n');
        }
        String output = sb.toString();
        InputSupport.checkSize(output);
        return output;
    }

    private static String escapeCsvField(String field) {
        if (field == null) return "";
        if (field.contains(",") || field.contains("\"") || field.contains("\n") || field.contains("\r")) {
            return "\"" + field.replace("\"", "\"\"") + "\"";
        }
        return field;
    }
}
