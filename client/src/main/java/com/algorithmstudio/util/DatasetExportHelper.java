package com.algorithmstudio.util;

import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.service.input.InputSupport;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.internal.LazilyParsedNumber;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure helper for exporting stored Graph and CPU datasets into reimportable UTF-8 JSON or XML files,
 * building Windows-safe suggested filenames, and writing files atomically without partial writes.
 */
public final class DatasetExportHelper {

    public enum ExportFormat {
        JSON("JSON", "json", "Tệp JSON (*.json)", "*.json"),
        XML("XML", "xml", "Tệp XML (*.xml)", "*.xml");

        private final String label;
        private final String extension;
        private final String filterDescription;
        private final String filterExtension;

        ExportFormat(String label, String extension, String filterDescription, String filterExtension) {
            this.label = label;
            this.extension = extension;
            this.filterDescription = filterDescription;
            this.filterExtension = filterExtension;
        }

        public String getLabel() {
            return label;
        }

        public String getExtension() {
            return extension;
        }

        public String getFilterDescription() {
            return filterDescription;
        }

        public String getFilterExtension() {
            return filterExtension;
        }

        public static ExportFormat fromLabel(String value) {
            if (value == null || value.isBlank()) {
                return JSON;
            }
            String normalized = value.trim().toUpperCase(Locale.ROOT);
            if ("JSON".equals(normalized)) {
                return JSON;
            }
            if ("XML".equals(normalized)) {
                return XML;
            }
            throw new IllegalArgumentException("Định dạng tải xuống không được hỗ trợ: " + value);
        }
    }

    private static final int MAX_FILENAME_BASE_LENGTH = 100;

    private static final Set<String> WINDOWS_RESERVED_NAMES = Set.of(
            "CON", "PRN", "AUX", "NUL",
            "COM0", "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT0", "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    );

    private static final List<String> GRAPH_CONFIG_KEYS = List.of("algorithm", "mode", "source", "destination");
    private static final List<String> CPU_CONFIG_KEYS = List.of(
            "algorithm", "quantum", "priorityMode", "mlfqQ0", "mlfqQ1", "mlfqQ2", "mlfqBoost"
    );

    private DatasetExportHelper() {}

    /**
     * Exports a dataset detail DTO into UTF-8 JSON or XML accepted by existing Graph/CPU import parsers.
     */
    public static String exportDataset(DatasetDetailDto detail, ExportFormat format) {
        if (detail == null) {
            throw new IllegalArgumentException("Thông tin bộ dữ liệu không được null.");
        }
        ExportFormat effectiveFormat = format != null ? format : ExportFormat.JSON;
        String type = detail.getType();
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("Loại bộ dữ liệu không xác định.");
        }
        String canonicalData = detail.getCanonicalData();
        if (canonicalData == null || canonicalData.isBlank()) {
            throw new IllegalArgumentException("Nội dung dữ liệu của bộ dữ liệu đang trống.");
        }
        Map<String, Object> metadata = detail.getConfigMetadata() != null
                ? detail.getConfigMetadata() : Map.of();

        if ("GRAPH".equalsIgnoreCase(type.trim())) {
            return exportGraph(canonicalData, metadata, effectiveFormat);
        }
        if ("CPU".equalsIgnoreCase(type.trim())) {
            return exportCpu(canonicalData, metadata, effectiveFormat);
        }
        throw new IllegalArgumentException("Loại bộ dữ liệu không được hỗ trợ: " + type);
    }

    /**
     * Builds a Windows-safe suggested filename with the selected extension (.json or .xml).
     */
    public static String buildSuggestedFileName(String title, String datasetType, ExportFormat format) {
        ExportFormat effectiveFormat = format != null ? format : ExportFormat.JSON;
        String base = sanitizeFileNameBase(title, datasetType, effectiveFormat);
        return base + "." + effectiveFormat.getExtension();
    }

    static String sanitizeFileNameBase(String rawTitle, String datasetType, ExportFormat format) {
        String fallback = "GRAPH".equalsIgnoreCase(datasetType)
                ? "graph-dataset"
                : ("CPU".equalsIgnoreCase(datasetType) ? "cpu-dataset" : "dataset");
        if (rawTitle == null || rawTitle.isBlank()) {
            return fallback;
        }

        String candidate = rawTitle.trim();
        if (format != null) {
            String extSuffix = "." + format.getExtension();
            if (candidate.length() > extSuffix.length()
                    && candidate.regionMatches(true, candidate.length() - extSuffix.length(), extSuffix, 0, extSuffix.length())) {
                candidate = candidate.substring(0, candidate.length() - extSuffix.length()).trim();
            }
        }

        StringBuilder cleaned = new StringBuilder(candidate.length());
        for (int i = 0; i < candidate.length(); ) {
            int cp = candidate.codePointAt(i);
            i += Character.charCount(cp);
            if (isWindowsForbiddenChar(cp)) {
                cleaned.append('_');
            } else if (Character.isWhitespace(cp)) {
                cleaned.append(' ');
            } else {
                cleaned.appendCodePoint(cp);
            }
        }

        String normalized = cleaned.toString()
                .replaceAll(" {2,}", " ")
                .replaceAll("_{2,}", "_")
                .replaceAll("_(\\s*_)+", "_")
                .trim();

        normalized = stripInvalidEdges(normalized);

        if (normalized.isEmpty() || !containsLetterOrDigit(normalized)) {
            return fallback;
        }

        if (normalized.length() > MAX_FILENAME_BASE_LENGTH) {
            int cut = MAX_FILENAME_BASE_LENGTH;
            if (Character.isHighSurrogate(normalized.charAt(cut - 1))) {
                cut--;
            }
            normalized = stripInvalidEdges(normalized.substring(0, Math.max(0, cut)).trim());
            if (normalized.isEmpty() || !containsLetterOrDigit(normalized)) {
                return fallback;
            }
        }

        if (isWindowsReservedBase(normalized)) {
            normalized = "dataset_" + normalized;
        }

        return normalized;
    }

    private static boolean isWindowsForbiddenChar(int cp) {
        if (cp < 0x20 || cp == 0x7F) {
            return true;
        }
        return cp == '<' || cp == '>' || cp == ':' || cp == '"'
                || cp == '/' || cp == '\\' || cp == '|' || cp == '?' || cp == '*';
    }

    private static String stripInvalidEdges(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && (value.charAt(start) == ' ' || value.charAt(start) == '.')) {
            start++;
        }
        while (end > start && (value.charAt(end - 1) == ' ' || value.charAt(end - 1) == '.')) {
            end--;
        }
        return value.substring(start, end);
    }

    private static boolean containsLetterOrDigit(String value) {
        for (int i = 0; i < value.length(); ) {
            int cp = value.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isLetterOrDigit(cp)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWindowsReservedBase(String name) {
        int dot = name.indexOf('.');
        String stem = (dot >= 0 ? name.substring(0, dot) : name).trim().toUpperCase(Locale.ROOT);
        return WINDOWS_RESERVED_NAMES.contains(stem);
    }

    /**
     * Atomically writes UTF-8 text to the target path via a sibling temp file, preventing partial writes
     * and preserving any existing target file if writing or moving fails.
     */
    public static void writeUtf8Atomically(Path targetPath, String content) throws IOException {
        if (targetPath == null) {
            throw new IOException("Đường dẫn lưu tệp không hợp lệ.");
        }
        if (content == null) {
            throw new IOException("Nội dung tệp xuất không được null.");
        }

        Path normalizedTarget = targetPath.toAbsolutePath().normalize();
        if (Files.exists(normalizedTarget) && Files.isDirectory(normalizedTarget)) {
            throw new IOException("Đường dẫn đích là thư mục, không thể ghi tệp: " + normalizedTarget);
        }

        Path parent = normalizedTarget.getParent();
        if (parent == null || !Files.exists(parent) || !Files.isDirectory(parent)) {
            throw new IOException("Thư mục đích không tồn tại: " + (parent != null ? parent : normalizedTarget));
        }

        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        Path tempFile = Files.createTempFile(parent, ".algovisual-export-", ".tmp");
        boolean moved = false;
        try {
            try (FileChannel channel = FileChannel.open(
                    tempFile,
                    StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING
            )) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }

            try {
                Files.move(tempFile, normalizedTarget, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tempFile, normalizedTarget, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
        } catch (IOException | RuntimeException ex) {
            if (!moved) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException cleanupEx) {
                    ex.addSuppressed(cleanupEx);
                }
            }
            throw ex;
        }
    }

    // =========================================================================
    // GRAPH EXPORT
    // =========================================================================

    private record GraphEdgeRecord(String source, String target, String weightText) {}

    private static String exportGraph(String canonicalData, Map<String, Object> metadata, ExportFormat format) {
        JsonElement root = InputSupport.parseJson(canonicalData);
        if (!root.isJsonObject()) {
            throw new IllegalArgumentException("Dữ liệu đồ thị lưu trữ phải là JSON Object.");
        }
        JsonObject obj = root.getAsJsonObject();
        if (!obj.has("nodes") || !obj.get("nodes").isJsonArray()) {
            throw new IllegalArgumentException("Dữ liệu đồ thị thiếu mảng 'nodes'.");
        }
        if (!obj.has("edges") || !obj.get("edges").isJsonArray()) {
            throw new IllegalArgumentException("Dữ liệu đồ thị thiếu mảng 'edges'.");
        }

        JsonArray rawNodes = obj.getAsJsonArray("nodes");
        List<String> nodes = new ArrayList<>(rawNodes.size());
        for (int i = 0; i < rawNodes.size(); i++) {
            JsonElement elem = rawNodes.get(i);
            if (elem == null || !elem.isJsonPrimitive() || !elem.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Đỉnh tại vị trí " + i + " phải là chuỗi ký tự.");
            }
            nodes.add(elem.getAsString());
        }

        JsonArray rawEdges = obj.getAsJsonArray("edges");
        List<GraphEdgeRecord> edges = new ArrayList<>(rawEdges.size());
        for (int i = 0; i < rawEdges.size(); i++) {
            JsonElement elem = rawEdges.get(i);
            if (elem == null || !elem.isJsonArray() || elem.getAsJsonArray().size() != 3) {
                throw new IllegalArgumentException("Cạnh tại vị trí " + i + " phải là mảng [nguồn, đích, trọng số].");
            }
            JsonArray tuple = elem.getAsJsonArray();
            String u = requireString(tuple.get(0), "edges[" + i + "][0]");
            String v = requireString(tuple.get(1), "edges[" + i + "][1]");
            String weightText = formatExactJsonNumber(tuple.get(2), "edges[" + i + "][2]");
            edges.add(new GraphEdgeRecord(u, v, weightText));
        }

        Map<String, String> resolvedConfig = new LinkedHashMap<>();
        for (String key : GRAPH_CONFIG_KEYS) {
            String value = resolveConfigString(metadata, obj, key);
            if (value != null) {
                resolvedConfig.put(key, value);
            }
        }

        String output = (format == ExportFormat.XML)
                ? buildGraphXml(nodes, edges, resolvedConfig)
                : buildGraphJson(obj, nodes, edges, resolvedConfig);
        InputSupport.checkSize(output);
        return output;
    }

    private static String buildGraphJson(
            JsonObject originalObj,
            List<String> nodes,
            List<GraphEdgeRecord> edges,
            Map<String, String> resolvedConfig
    ) {
        JsonObject out = new JsonObject();

        JsonArray nodesArr = new JsonArray();
        for (String node : nodes) {
            nodesArr.add(node);
        }
        out.add("nodes", nodesArr);

        JsonArray edgesArr = new JsonArray();
        for (GraphEdgeRecord edge : edges) {
            JsonArray tuple = new JsonArray();
            tuple.add(edge.source());
            tuple.add(edge.target());
            tuple.add(new JsonPrimitive(new LazilyParsedNumber(edge.weightText())));
            edgesArr.add(tuple);
        }
        out.add("edges", edgesArr);

        for (String key : List.of("mode", "source", "destination", "algorithm")) {
            String value = resolvedConfig.get(key);
            if (value != null) {
                out.addProperty(key, value);
            }
        }

        // Preserve any extra non-null stored fields from canonicalData without overwriting resolved fields.
        for (Map.Entry<String, JsonElement> entry : originalObj.entrySet()) {
            String key = entry.getKey();
            if (!out.has(key) && entry.getValue() != null && !entry.getValue().isJsonNull()) {
                out.add(key, entry.getValue().deepCopy());
            }
        }

        return InputSupport.JSON.toJson(out);
    }

    private static String buildGraphXml(
            List<String> nodes,
            List<GraphEdgeRecord> edges,
            Map<String, String> resolvedConfig
    ) {
        StringBuilder sb = new StringBuilder(256 + nodes.size() * 24 + edges.size() * 48);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<graph");
        for (String key : GRAPH_CONFIG_KEYS) {
            String value = resolvedConfig.get(key);
            if (value != null) {
                sb.append(' ').append(key).append("=\"").append(escapeXmlAttribute(value)).append('"');
            }
        }
        sb.append(">\n");

        sb.append("  <nodes>\n");
        for (String node : nodes) {
            sb.append("    <node>").append(escapeXmlText(node)).append("</node>\n");
        }
        sb.append("  </nodes>\n");

        sb.append("  <edges>\n");
        for (GraphEdgeRecord edge : edges) {
            sb.append("    <edge source=\"").append(escapeXmlAttribute(edge.source()))
              .append("\" target=\"").append(escapeXmlAttribute(edge.target()))
              .append("\" weight=\"").append(escapeXmlAttribute(edge.weightText()))
              .append("\" />\n");
        }
        sb.append("  </edges>\n");
        sb.append("</graph>\n");
        return sb.toString();
    }

    // =========================================================================
    // CPU EXPORT
    // =========================================================================

    private record CpuProcessRecord(String name, String arrivalText, String burstText, String priorityText) {}

    private static String exportCpu(String canonicalData, Map<String, Object> metadata, ExportFormat format) {
        JsonElement root = InputSupport.parseJson(canonicalData);
        JsonObject rootObj = null;
        JsonArray rawProcesses;

        if (root.isJsonArray()) {
            rawProcesses = root.getAsJsonArray();
        } else if (root.isJsonObject()) {
            rootObj = root.getAsJsonObject();
            if (!rootObj.has("processes") || !rootObj.get("processes").isJsonArray()) {
                throw new IllegalArgumentException("Dữ liệu CPU thiếu mảng 'processes'.");
            }
            rawProcesses = rootObj.getAsJsonArray("processes");
        } else {
            throw new IllegalArgumentException("Dữ liệu CPU phải là mảng tiến trình JSON hoặc đối tượng chứa 'processes'.");
        }

        List<CpuProcessRecord> processes = new ArrayList<>(rawProcesses.size());
        for (int i = 0; i < rawProcesses.size(); i++) {
            JsonElement elem = rawProcesses.get(i);
            String field = "processes[" + i + "]";
            if (elem == null || !elem.isJsonObject()) {
                throw new IllegalArgumentException(field + " phải là đối tượng JSON.");
            }
            JsonObject pObj = elem.getAsJsonObject();
            String name = requireString(pObj.get("name"), field + ".name");
            String arrival = formatExactJsonNumber(pObj.get("arrival"), field + ".arrival");
            String burst = formatExactJsonNumber(pObj.get("burst"), field + ".burst");
            String priority = (pObj.has("priority") && !pObj.get("priority").isJsonNull())
                    ? formatExactJsonNumber(pObj.get("priority"), field + ".priority")
                    : null;
            processes.add(new CpuProcessRecord(name, arrival, burst, priority));
        }

        Map<String, String> resolvedConfig = new LinkedHashMap<>();
        for (String key : CPU_CONFIG_KEYS) {
            String value = resolveConfigValue(metadata, rootObj, key);
            if (value != null) {
                resolvedConfig.put(key, value);
            }
        }

        String output = (format == ExportFormat.XML)
                ? buildCpuXml(processes, resolvedConfig)
                : buildCpuJson(processes);
        InputSupport.checkSize(output);
        return output;
    }

    private static String buildCpuJson(List<CpuProcessRecord> processes) {
        JsonArray out = new JsonArray();
        for (CpuProcessRecord proc : processes) {
            JsonObject obj = new JsonObject();
            obj.addProperty("name", proc.name());
            obj.add("arrival", new JsonPrimitive(new LazilyParsedNumber(proc.arrivalText())));
            obj.add("burst", new JsonPrimitive(new LazilyParsedNumber(proc.burstText())));
            if (proc.priorityText() != null) {
                obj.add("priority", new JsonPrimitive(new LazilyParsedNumber(proc.priorityText())));
            }
            out.add(obj);
        }
        return InputSupport.JSON.toJson(out);
    }

    private static String buildCpuXml(List<CpuProcessRecord> processes, Map<String, String> resolvedConfig) {
        StringBuilder sb = new StringBuilder(192 + processes.size() * 64);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<cpu");
        for (String key : CPU_CONFIG_KEYS) {
            String value = resolvedConfig.get(key);
            if (value != null) {
                sb.append(' ').append(key).append("=\"").append(escapeXmlAttribute(value)).append('"');
            }
        }
        sb.append(">\n");
        sb.append("  <processes>\n");
        for (CpuProcessRecord proc : processes) {
            sb.append("    <process name=\"").append(escapeXmlAttribute(proc.name()))
              .append("\" arrival=\"").append(escapeXmlAttribute(proc.arrivalText()))
              .append("\" burst=\"").append(escapeXmlAttribute(proc.burstText())).append('"');
            if (proc.priorityText() != null) {
                sb.append(" priority=\"").append(escapeXmlAttribute(proc.priorityText())).append('"');
            }
            sb.append(" />\n");
        }
        sb.append("  </processes>\n");
        sb.append("</cpu>\n");
        return sb.toString();
    }

    // =========================================================================
    // VALUE PARSING & XML ESCAPING HELPERS
    // =========================================================================

    private static String requireString(JsonElement elem, String field) {
        if (elem == null || !elem.isJsonPrimitive() || !elem.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(field + " phải là chuỗi ký tự.");
        }
        return elem.getAsString();
    }

    private static String formatExactJsonNumber(JsonElement elem, String field) {
        if (elem == null || !elem.isJsonPrimitive() || !elem.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(field + " phải là giá trị số hợp lệ.");
        }
        return formatExactNumberText(elem.getAsJsonPrimitive().getAsString(), field);
    }

    private static String formatExactNumberText(String rawNumber, String field) {
        if (rawNumber == null || rawNumber.isBlank()) {
            throw new IllegalArgumentException(field + " phải là giá trị số hợp lệ.");
        }
        try {
            BigDecimal bd = new BigDecimal(rawNumber.trim());
            if (Math.abs(bd.scale()) > 1000 || bd.precision() > 1000) {
                throw new IllegalArgumentException(field + " vượt quá độ chính xác cho phép.");
            }
            BigDecimal stripped = bd.stripTrailingZeros();
            if (stripped.scale() <= 0) {
                return stripped.toBigIntegerExact().toString();
            }
            return bd.toPlainString();
        } catch (NumberFormatException | ArithmeticException ex) {
            throw new IllegalArgumentException(field + " chứa số không hợp lệ: " + rawNumber, ex);
        }
    }

    private static String resolveConfigString(Map<String, Object> metadata, JsonObject obj, String key) {
        if (metadata != null && metadata.containsKey(key) && metadata.get(key) != null) {
            String value = String.valueOf(metadata.get(key)).trim();
            if (!value.isBlank()) {
                return value;
            }
        }
        if (obj != null && obj.has(key) && !obj.get(key).isJsonNull() && obj.get(key).isJsonPrimitive()) {
            String value = obj.get(key).getAsString().trim();
            if (!value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static String resolveConfigValue(Map<String, Object> metadata, JsonObject obj, String key) {
        if (metadata != null && metadata.containsKey(key) && metadata.get(key) != null) {
            Object raw = metadata.get(key);
            if (raw instanceof Number num) {
                return formatExactObjectNumber(num, key);
            }
            String value = String.valueOf(raw).trim();
            if (!value.isBlank()) {
                return value;
            }
        }
        if (obj != null && obj.has(key) && !obj.get(key).isJsonNull() && obj.get(key).isJsonPrimitive()) {
            JsonPrimitive prim = obj.get(key).getAsJsonPrimitive();
            if (prim.isNumber()) {
                return formatExactNumberText(prim.getAsString(), key);
            }
            String value = prim.getAsString().trim();
            if (!value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static String formatExactObjectNumber(Number number, String field) {
        if (number instanceof Double d && (!Double.isFinite(d))) {
            throw new IllegalArgumentException(field + " không phải số hữu hạn hợp lệ.");
        }
        if (number instanceof Float f && (!Float.isFinite(f))) {
            throw new IllegalArgumentException(field + " không phải số hữu hạn hợp lệ.");
        }
        return formatExactNumberText(number.toString(), field);
    }

    static String escapeXmlText(String text) {
        return escapeXml(text, false);
    }

    static String escapeXmlAttribute(String text) {
        return escapeXml(text, true);
    }

    private static String escapeXml(String text, boolean forAttribute) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (!isValidXml10CodePoint(cp)) {
                throw new IllegalArgumentException(
                        "Dữ liệu chứa ký tự không hợp lệ trong XML 1.0 (U+"
                                + Integer.toHexString(cp).toUpperCase(Locale.ROOT) + ").");
            }
            switch (cp) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append(forAttribute ? "&quot;" : "\"");
                case '\'' -> sb.append(forAttribute ? "&apos;" : "'");
                case '\t' -> sb.append(forAttribute ? "&#x9;" : "\t");
                case '\n' -> sb.append(forAttribute ? "&#xA;" : "\n");
                case '\r' -> sb.append("&#xD;");
                default -> sb.appendCodePoint(cp);
            }
        }
        return sb.toString();
    }

    private static boolean isValidXml10CodePoint(int cp) {
        return cp == 0x9
                || cp == 0xA
                || cp == 0xD
                || (cp >= 0x20 && cp <= 0xD7FF)
                || (cp >= 0xE000 && cp <= 0xFFFD)
                || (cp >= 0x10000 && cp <= 0x10FFFF);
    }
}
