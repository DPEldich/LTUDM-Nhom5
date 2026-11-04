package com.algorithmstudio.service.input;

import com.algorithmstudio.model.*;
import com.google.gson.*;
import java.util.*;
import org.w3c.dom.Element;

public final class CpuInputParser {
    public CpuRequest parse(String raw, String format, String algorithm, String quantum, String priorityMode) {
        return parse(raw, format, algorithm, quantum, priorityMode, "2", "4", "8", "20");
    }

    public CpuRequest parse(String raw, String format, String algorithm, String quantum, String priorityMode,
                            String mlfqQ0, String mlfqQ1, String mlfqQ2, String mlfqBoost) {
        InputSupport.checkSize(raw);
        String normAlg = CpuValidationService.normalizeAlgorithm(algorithm);
        if (normAlg == null) {
            throw new InputValidationException("Thuật toán không được hỗ trợ: " + algorithm);
        }

        List<ProcessTask> tasks = new ArrayList<>();
        if ("JSON".equals(format)) {
            JsonElement root = InputSupport.parseJson(raw);
            if (!root.isJsonArray()) throw new InputValidationException("Dữ liệu CPU phải là mảng JSON.");
            int i = 0;
            for (JsonElement value : root.getAsJsonArray()) {
                String field = "processes[" + i++ + "]";
                if (!value.isJsonObject()) throw new InputValidationException(field + " phải là object.");
                JsonObject o = value.getAsJsonObject();
                String name = InputSupport.string(o.get("name"), field + ".name");
                int arrival = InputSupport.integer(o.get("arrival"), field + ".arrival");
                int burst = InputSupport.integer(o.get("burst"), field + ".burst");
                int priority = o.has("priority") ? InputSupport.integer(o.get("priority"), field + ".priority") : defaultPriority(normAlg, field);
                tasks.add(new ProcessTask(name, arrival, burst, priority));
            }
        } else if ("XML".equals(format)) {
            Element root = InputSupport.xml(raw).getDocumentElement();
            if (!"cpu".equals(root.getTagName())) throw new InputValidationException("XML CPU cần phần tử gốc cpu.");
            var processes = root.getElementsByTagName("process");
            for (int i = 0; i < processes.getLength(); i++) {
                Element process = (Element) processes.item(i);
                String field = "processes[" + i + "]";
                if (!process.hasAttribute("name")) throw new InputValidationException(field + ".name là bắt buộc.");
                int priority = process.hasAttribute("priority")
                        ? InputSupport.integer(process.getAttribute("priority"), field + ".priority")
                        : defaultPriority(normAlg, field);
                tasks.add(new ProcessTask(process.getAttribute("name"),
                        InputSupport.integer(process.getAttribute("arrival"), field + ".arrival"),
                        InputSupport.integer(process.getAttribute("burst"), field + ".burst"), priority));
            }
        } else if ("CSV".equals(format) || "Plaintext".equals(format)) {
            boolean csv = "CSV".equals(format); int lineNumber = 0; boolean first = true;
            for (String line : raw.split("\\R")) {
                lineNumber++; line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                List<String> fields = csv ? csvRow(line, lineNumber) : Arrays.asList(line.split("\\s+"));
                if (first && isHeader(fields)) { first = false; continue; }
                first = false;
                if (fields.size() < 3 || fields.size() > 4) throw new InputValidationException("Dòng " + lineNumber + ": cần name, arrival, burst[, priority].");
                String field = "Dòng " + lineNumber;
                tasks.add(new ProcessTask(fields.get(0), InputSupport.integer(fields.get(1), field + ".arrival"),
                        InputSupport.integer(fields.get(2), field + ".burst"), fields.size() == 4 ? InputSupport.integer(fields.get(3), field + ".priority") : defaultPriority(normAlg, field)));
            }
        } else throw new InputValidationException("Định dạng CPU không được hỗ trợ: " + format);

        int q;
        if ("RR".equals(normAlg)) {
            q = InputSupport.integer(quantum, "quantum");
        } else {
            try { q = InputSupport.integer(quantum, "quantum"); }
            catch (InputValidationException ex) { q = 3; }
        }

        int q0 = 2, q1 = 4, q2 = 8, boost = 20;
        if ("MLFQ".equals(normAlg)) {
            q0 = InputSupport.integer(mlfqQ0 != null ? mlfqQ0 : "2", "mlfqQ0");
            if (q0 <= 0) throw new InputValidationException("mlfqQ0 phải > 0.");
            q1 = InputSupport.integer(mlfqQ1 != null ? mlfqQ1 : "4", "mlfqQ1");
            if (q1 <= 0) throw new InputValidationException("mlfqQ1 phải > 0.");
            q2 = InputSupport.integer(mlfqQ2 != null ? mlfqQ2 : "8", "mlfqQ2");
            if (q2 <= 0) throw new InputValidationException("mlfqQ2 phải > 0.");
            boost = InputSupport.integer(mlfqBoost != null ? mlfqBoost : "20", "mlfqBoost");
            if (boost <= 0) throw new InputValidationException("mlfqBoost phải > 0.");
        } else {
            try { if (mlfqQ0 != null) q0 = InputSupport.integer(mlfqQ0, "mlfqQ0"); } catch (Exception ignored) {}
            try { if (mlfqQ1 != null) q1 = InputSupport.integer(mlfqQ1, "mlfqQ1"); } catch (Exception ignored) {}
            try { if (mlfqQ2 != null) q2 = InputSupport.integer(mlfqQ2, "mlfqQ2"); } catch (Exception ignored) {}
            try { if (mlfqBoost != null) boost = InputSupport.integer(mlfqBoost, "mlfqBoost"); } catch (Exception ignored) {}
            if (q0 <= 0) q0 = 2;
            if (q1 <= 0) q1 = 4;
            if (q2 <= 0) q2 = 8;
            if (boost <= 0) boost = 20;
        }

        return new CpuRequest(algorithm, q, priorityMode, tasks, q0, q1, q2, boost);
    }
    private int defaultPriority(String algorithm, String field) {
        if ("Priority".equals(algorithm)) throw new InputValidationException(field + ".priority là bắt buộc với Priority.");
        return 1;
    }
    private boolean isHeader(List<String> f) {
        return (f.size() == 3 || f.size() == 4) && (f.get(0).equalsIgnoreCase("name") || f.get(0).equalsIgnoreCase("process"))
                && f.get(1).equalsIgnoreCase("arrival") && f.get(2).equalsIgnoreCase("burst") && (f.size() == 3 || f.get(3).equalsIgnoreCase("priority"));
    }
    /** RFC-style quoted fields within one record. Multiline names are intentionally unsupported. */
    private List<String> csvRow(String line, int number) {
        List<String> fields = new ArrayList<>(); int i = 0;
        while (true) {
            while (i < line.length() && Character.isWhitespace(line.charAt(i))) i++;
            StringBuilder field = new StringBuilder();
            if (i < line.length() && line.charAt(i) == '"') {
                i++; boolean closed = false;
                while (i < line.length()) {
                    char c = line.charAt(i++);
                    if (c == '"') {
                        if (i < line.length() && line.charAt(i) == '"') { field.append('"'); i++; }
                        else { closed = true; break; }
                    } else field.append(c);
                }
                if (!closed) throw new IllegalArgumentException("Dòng " + number + ": dấu ngoặc kép CSV chưa đóng.");
                while (i < line.length() && Character.isWhitespace(line.charAt(i))) i++;
                if (i < line.length() && line.charAt(i) != ',') throw new IllegalArgumentException("Dòng " + number + ": nội dung thừa sau dấu ngoặc kép.");
            } else {
                while (i < line.length() && line.charAt(i) != ',') {
                    char c = line.charAt(i++);
                    if (c == '"') throw new IllegalArgumentException("Dòng " + number + ": dấu ngoặc kép CSV sai vị trí.");
                    field.append(c);
                }
            }
            fields.add(field.toString().trim());
            if (i >= line.length()) break;
            i++; if (i == line.length()) { fields.add(""); break; }
        }
        return fields;
    }
    public String canonical(CpuRequest request) { return InputSupport.JSON.toJson(request.getProcesses()); }

    /** Seam for parsing CPU Console format (INPUT-CPU-CONSOLE-01). */
    public CpuRequest parseConsole(String raw, String algorithm, String quantum, String priorityMode,
                                   String mlfqQ0, String mlfqQ1, String mlfqQ2, String mlfqBoost) {
        return new CpuConsoleParser().parse(raw, algorithm, quantum, priorityMode, mlfqQ0, mlfqQ1, mlfqQ2, mlfqBoost);
    }
}
