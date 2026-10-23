package com.algorithmstudio.service.input;

import com.algorithmstudio.model.GraphRequest;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser and diagnostic engine for Graph Console format (INPUT-CONSOLE-01).
 * <p>
 * Specifications & Owner Contract:
 * <ul>
 *   <li>Header line: 'n m' (first non-blank, non-comment line).</li>
 *   <li>Data lines: exactly m edge lines 'u v w'.</li>
 *   <li>Nodes: 1..n numeric strings without A/B remapping.</li>
 *   <li>Source/destination: strictly from sidebar fields, positive decimal integers 1..n, canonicalized to decimal strings.</li>
 *   <li>Exact token offsets: token spans computed via Matcher with accurate CRLF/tab/indent offsets.</li>
 *   <li>Missing edge error points specifically to header m token span, suppressed during live typing debounced check.</li>
 *   <li>Accurate entered row counter preserved even when diagnostic limit is reached.</li>
 *   <li>Strict validation: header arity, integer bounds, u=v loop rejection, positive integer weights <= 2147483647,
 *       duplicate detection (undirected: reversed duplicate forbidden; directed: reversed duplicate allowed),
 *       defensive size caps, overflow-safe edge count bounds.</li>
 * </ul>
 */
public final class GraphConsoleParser {

    public static final int MAX_CONSOLE_VERTICES = 10000;
    public static final int MAX_CONSOLE_EDGES = 50000;
    public static final int MAX_DIAGNOSTICS_COUNT = 50;

    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\S+");
    private static final Pattern DIGITS_PATTERN = Pattern.compile("^\\d+$");

    public record TokenSpan(String text, int startChar, int endChar) {}

    public record ConsoleParseResult(
            GraphRequest request,
            List<ConsoleDiagnostic> diagnostics,
            int declaredEdges,
            int enteredEdges,
            int totalLines
    ) {
        public boolean hasErrors() {
            return diagnostics.stream().anyMatch(d ->
                    d.severity() == ConsoleDiagnostic.Severity.ERROR ||
                    d.severity() == ConsoleDiagnostic.Severity.PARSE_ERROR);
        }
    }

    public GraphRequest parse(String raw, String algorithm, String mode, String source, String destination) {
        ConsoleParseResult result = parseInternal(raw, algorithm, mode, source, destination, -1, false);
        if (result.hasErrors()) {
            ConsoleDiagnostic firstErr = result.diagnostics().stream()
                    .filter(d -> d.severity() == ConsoleDiagnostic.Severity.ERROR || d.severity() == ConsoleDiagnostic.Severity.PARSE_ERROR)
                    .findFirst()
                    .orElse(null);
            String msg = firstErr != null ? firstErr.display() : "Dữ liệu Console không hợp lệ.";
            throw new InputValidationException(msg);
        }
        if (result.request() == null) {
            throw new InputValidationException("Không thể khởi tạo đồ thị từ Console.");
        }
        return result.request();
    }

    public ConsoleParseResult diagnose(String raw, String algorithm, String mode, String source, String destination, int caretLineIndex, boolean lenientIncomplete) {
        return parseInternal(raw, algorithm, mode, source, destination, caretLineIndex, lenientIncomplete);
    }

    private ConsoleParseResult parseInternal(
            String raw,
            String algorithm,
            String mode,
            String source,
            String destination,
            int caretLineIndex,
            boolean lenientIncomplete
    ) {
        List<ConsoleDiagnostic> diagnostics = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            diagnostics.add(ConsoleDiagnostic.parseError("Dữ liệu rỗng", "Vui lòng nhập dữ liệu đồ thị dạng Console (n m trên dòng đầu tiên).", 1, 0, 0));
            return new ConsoleParseResult(null, diagnostics, 0, 0, 0);
        }

        try {
            InputSupport.checkSize(raw);
        } catch (IllegalArgumentException ex) {
            diagnostics.add(ConsoleDiagnostic.parseError("Vượt kích thước", ex.getMessage(), 1, 0, Math.min(raw.length(), 100)));
            return new ConsoleParseResult(null, diagnostics, 0, 0, 0);
        }

        String graphMode = (mode != null && !mode.isBlank()) ? mode.trim() : "Undirected";
        boolean isDirected = "Directed".equalsIgnoreCase(graphMode);

        List<LineRecord> lines = splitLinesWithOffsets(raw);
        int totalLines = lines.size();

        Integer headerN = null;
        Integer headerM = null;
        int headerLineNumber = -1;
        TokenSpan headerMSpan = null;

        // 1. Locate and parse Header
        int currentLineIdx = 0;
        for (; currentLineIdx < lines.size(); currentLineIdx++) {
            LineRecord lr = lines.get(currentLineIdx);
            String trimmed = lr.text.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }

            headerLineNumber = lr.lineNumber;
            boolean isCaretHere = (lr.lineNumber == caretLineIndex);
            List<TokenSpan> tokens = extractTokens(lr);

            if (isCaretHere && lenientIncomplete && tokens.size() < 2) {
                int start = tokens.isEmpty() ? lr.startOffset : tokens.get(0).startChar;
                int end = tokens.isEmpty() ? lr.endOffset : tokens.get(tokens.size() - 1).endChar;
                diagnostics.add(ConsoleDiagnostic.incomplete(
                        "Đang nhập header",
                        "Header cần 2 số nguyên [n, m] (đã nhập " + tokens.size() + " giá trị).",
                        lr.lineNumber, start, end
                ));
                return new ConsoleParseResult(null, diagnostics, 0, 0, totalLines);
            }

            if (tokens.size() != 2) {
                int start = tokens.isEmpty() ? lr.startOffset : tokens.get(0).startChar;
                int end = tokens.isEmpty() ? lr.endOffset : tokens.get(tokens.size() - 1).endChar;
                diagnostics.add(ConsoleDiagnostic.parseError(
                        "Cú pháp header không hợp lệ",
                        "Dòng header cần đúng 2 giá trị [n m] (nhận " + tokens.size() + " giá trị).",
                        lr.lineNumber, start, end
                ));
            } else {
                TokenSpan spanN = tokens.get(0);
                TokenSpan spanM = tokens.get(1);
                headerMSpan = spanM;

                // Validate N (must be ASCII digits)
                if (!DIGITS_PATTERN.matcher(spanN.text).matches()) {
                    diagnostics.add(ConsoleDiagnostic.parseError(
                            "Số đỉnh n không phải số nguyên",
                            "Số đỉnh n phải là số nguyên dương hợp lệ. Nhận: '" + spanN.text + "'",
                            lr.lineNumber, spanN.startChar, spanN.endChar
                    ));
                } else {
                    try {
                        long parsedN = Long.parseLong(spanN.text);
                        if (parsedN <= 0) {
                            diagnostics.add(ConsoleDiagnostic.error(
                                    "Số đỉnh n không dương",
                                    "Số đỉnh n phải là số nguyên dương (> 0). Nhận: " + spanN.text,
                                    lr.lineNumber, spanN.startChar, spanN.endChar
                            ));
                        } else if (parsedN > MAX_CONSOLE_VERTICES) {
                            diagnostics.add(ConsoleDiagnostic.error(
                                    "Số đỉnh n vượt giới hạn",
                                    "Số đỉnh n = " + parsedN + " vượt ngưỡng an toàn tối đa (" + MAX_CONSOLE_VERTICES + ").",
                                    lr.lineNumber, spanN.startChar, spanN.endChar
                            ));
                        } else {
                            headerN = (int) parsedN;
                        }
                    } catch (NumberFormatException nfe) {
                        diagnostics.add(ConsoleDiagnostic.parseError(
                                "Số đỉnh n không phải số nguyên",
                                "Số đỉnh n vượt phạm vi số nguyên 32-bit. Nhận: " + spanN.text,
                                lr.lineNumber, spanN.startChar, spanN.endChar
                        ));
                    }
                }

                // Validate M (must be ASCII digits)
                if (!DIGITS_PATTERN.matcher(spanM.text).matches()) {
                    if (spanM.text.startsWith("-")) {
                        diagnostics.add(ConsoleDiagnostic.error(
                                "Số cạnh m âm",
                                "Số cạnh m không được âm. Nhận: " + spanM.text,
                                lr.lineNumber, spanM.startChar, spanM.endChar
                        ));
                    } else {
                        diagnostics.add(ConsoleDiagnostic.parseError(
                                "Số cạnh m không phải số nguyên",
                                "Số cạnh m phải là số nguyên không âm hợp lệ. Nhận: '" + spanM.text + "'",
                                lr.lineNumber, spanM.startChar, spanM.endChar
                        ));
                    }
                } else {
                    try {
                        long parsedM = Long.parseLong(spanM.text);
                        if (parsedM < 0) {
                            diagnostics.add(ConsoleDiagnostic.error(
                                    "Số cạnh m âm",
                                    "Số cạnh m không được âm. Nhận: " + spanM.text,
                                    lr.lineNumber, spanM.startChar, spanM.endChar
                            ));
                        } else if (parsedM > MAX_CONSOLE_EDGES) {
                            diagnostics.add(ConsoleDiagnostic.error(
                                    "Số cạnh m vượt giới hạn",
                                    "Số cạnh m = " + parsedM + " vượt ngưỡng an toàn tối đa (" + MAX_CONSOLE_EDGES + ").",
                                    lr.lineNumber, spanM.startChar, spanM.endChar
                            ));
                        } else {
                            headerM = (int) parsedM;
                        }
                    } catch (NumberFormatException nfe) {
                        diagnostics.add(ConsoleDiagnostic.parseError(
                                "Số cạnh m không phải số nguyên",
                                "Số cạnh m vượt phạm vi số nguyên 32-bit. Nhận: " + spanM.text,
                                lr.lineNumber, spanM.startChar, spanM.endChar
                        ));
                    }
                }

                // Check impossible edge count
                if (headerN != null && headerM != null) {
                    long nVal = headerN;
                    long maxPossible = isDirected ? (nVal * (nVal - 1)) : ((nVal * (nVal - 1)) / 2);
                    if (headerM > maxPossible) {
                        diagnostics.add(ConsoleDiagnostic.error(
                                "Số cạnh m bất khả thi",
                                "Đồ thị " + (isDirected ? "Directed" : "Undirected") + " có " + nVal + " đỉnh chỉ có tối đa "
                                        + maxPossible + " cạnh đơn không khuyên, nhưng m khai báo là " + headerM + ".",
                                lr.lineNumber, spanM.startChar, spanM.endChar
                        ));
                    }
                }
            }
            currentLineIdx++;
            break;
        }

        if (headerLineNumber == -1) {
            diagnostics.add(ConsoleDiagnostic.parseError(
                    "Thiếu dòng header",
                    "Chưa tìm thấy dòng header [n m]. Hãy nhập 'n m' trên dòng đầu tiên.",
                    1, 0, Math.min(raw.length(), 20)
            ));
            return new ConsoleParseResult(null, diagnostics, 0, 0, totalLines);
        }

        int declaredM = (headerM != null) ? headerM : 0;
        int nVertices = (headerN != null) ? headerN : 0;

        // Sidebar source & destination check and canonicalization
        String canonicalSource = validateAndCanonicalizeSidebar(source, nVertices, "nguồn", "source", diagnostics);
        String canonicalDestination = validateAndCanonicalizeSidebar(destination, nVertices, "đích", "destination", diagnostics);

        // If header was fundamentally invalid, avoid cascading errors into data lines
        if (headerN == null || headerM == null) {
            return new ConsoleParseResult(null, diagnostics, declaredM, 0, totalLines);
        }

        // 2. Parse edge lines
        List<Object[]> edges = new ArrayList<>();
        Map<String, Integer> seenEdgeKeys = new HashMap<>();
        int enteredEdgesCount = 0;
        boolean hasIncompleteLine = false;

        for (; currentLineIdx < lines.size(); currentLineIdx++) {
            LineRecord lr = lines.get(currentLineIdx);
            String trimmed = lr.text.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }

            // Always count entered non-blank non-comment rows
            enteredEdgesCount++;

            if (diagnostics.size() >= MAX_DIAGNOSTICS_COUNT) {
                // If reached cap, continue counting rows accurately without adding duplicate diagnostics
                continue;
            }

            boolean isCaretHere = (lr.lineNumber == caretLineIndex);
            List<TokenSpan> tokens = extractTokens(lr);

            if (isCaretHere && lenientIncomplete && tokens.size() < 3) {
                hasIncompleteLine = true;
                int start = tokens.isEmpty() ? lr.startOffset : tokens.get(0).startChar;
                int end = tokens.isEmpty() ? lr.endOffset : tokens.get(tokens.size() - 1).endChar;
                diagnostics.add(ConsoleDiagnostic.incomplete(
                        "Đang nhập cạnh",
                        "Dòng cạnh đang nhập dở dang (cần 3 giá trị [u, v, w]).",
                        lr.lineNumber, start, end
                ));
                continue;
            }

            if (enteredEdgesCount > declaredM) {
                int start = tokens.isEmpty() ? lr.startOffset : tokens.get(0).startChar;
                int end = tokens.isEmpty() ? lr.endOffset : tokens.get(tokens.size() - 1).endChar;
                diagnostics.add(ConsoleDiagnostic.error(
                        "Dòng cạnh thừa",
                        "Dòng " + lr.lineNumber + " thừa cạnh: header chỉ khai báo m = " + declaredM + " cạnh.",
                        lr.lineNumber, start, end
                ));
                continue;
            }

            if (tokens.size() != 3) {
                int start = tokens.isEmpty() ? lr.startOffset : tokens.get(0).startChar;
                int end = tokens.isEmpty() ? lr.endOffset : tokens.get(tokens.size() - 1).endChar;
                diagnostics.add(ConsoleDiagnostic.error(
                        "Cú pháp dòng cạnh không hợp lệ",
                        "Dòng cạnh cần đúng 3 giá trị [u v w] (nhận " + tokens.size() + " giá trị).",
                        lr.lineNumber, start, end
                ));
                continue;
            }

            TokenSpan spanU = tokens.get(0);
            TokenSpan spanV = tokens.get(1);
            TokenSpan spanW = tokens.get(2);

            Integer uVal = parseEndpoint(spanU, nVertices, "nguồn u", lr.lineNumber, diagnostics);
            Integer vVal = parseEndpoint(spanV, nVertices, "đích v", lr.lineNumber, diagnostics);
            Integer wVal = parseWeight(spanW, lr.lineNumber, diagnostics);

            if (uVal != null && vVal != null) {
                if (uVal.equals(vVal)) {
                    diagnostics.add(ConsoleDiagnostic.error(
                            "Cạnh khuyên không hợp lệ",
                            "Cạnh khuyên không được phép trong Console: đỉnh " + uVal + " nối với chính nó.",
                            lr.lineNumber, spanU.startChar, spanV.endChar
                    ));
                } else {
                    String edgeKey = isDirected ? (uVal + "->" + vVal) : (Math.min(uVal, vVal) + "<->" + Math.max(uVal, vVal));
                    if (seenEdgeKeys.containsKey(edgeKey)) {
                        int originalLine = seenEdgeKeys.get(edgeKey);
                        diagnostics.add(ConsoleDiagnostic.duplicateError(
                                "Cạnh trùng lặp",
                                "Cạnh giữa cặp đỉnh (" + uVal + ", " + vVal + ") đã được khai báo tại dòng " + originalLine + ".",
                                lr.lineNumber, spanU.startChar, spanV.endChar, originalLine
                        ));
                    } else {
                        seenEdgeKeys.put(edgeKey, lr.lineNumber);
                    }
                }
            }

            if (uVal != null && vVal != null && wVal != null && !uVal.equals(vVal)) {
                edges.add(new Object[]{String.valueOf(uVal), String.valueOf(vVal), wVal});
            }
        }

        // Check insufficient edge rows: point specifically to header m token span!
        // Suppress missing-edges red error during live typing if current edge is incomplete or lenient typing
        if (enteredEdgesCount < declaredM) {
            boolean suppressForTyping = lenientIncomplete && (hasIncompleteLine || enteredEdgesCount > 0);
            if (!suppressForTyping) {
                int start = headerMSpan != null ? headerMSpan.startChar : 0;
                int end = headerMSpan != null ? headerMSpan.endChar : Math.min(raw.length(), 10);
                diagnostics.add(ConsoleDiagnostic.error(
                        "Thiếu dữ liệu cạnh",
                        "Đã khai báo m = " + declaredM + " cạnh tại header, nhưng hiện chỉ có " + enteredEdgesCount + " dòng cạnh.",
                        headerLineNumber, start, end
                ));
            }
        }

        boolean hasBlockingErrors = diagnostics.stream().anyMatch(d ->
                d.severity() == ConsoleDiagnostic.Severity.ERROR ||
                d.severity() == ConsoleDiagnostic.Severity.PARSE_ERROR ||
                d.severity() == ConsoleDiagnostic.Severity.INCOMPLETE);

        GraphRequest request = null;
        if (!hasBlockingErrors && headerN != null && enteredEdgesCount == declaredM) {
            List<String> nodes = new ArrayList<>(headerN);
            for (int i = 1; i <= headerN; i++) {
                nodes.add(String.valueOf(i));
            }
            String validSrc = canonicalSource != null ? canonicalSource : "1";
            String validDst = canonicalDestination != null ? canonicalDestination : String.valueOf(headerN);
            String alg = (algorithm != null && !algorithm.isBlank()) ? algorithm.trim() : "Dijkstra";
            request = new GraphRequest(alg, graphMode, validSrc, validDst, nodes, edges);
        }

        return new ConsoleParseResult(request, diagnostics, declaredM, enteredEdgesCount, totalLines);
    }

    private static String validateAndCanonicalizeSidebar(String value, int nVertices, String label, String fieldTarget, List<ConsoleDiagnostic> diagnostics) {
        if (nVertices <= 0) return null;
        if (value == null || value.isBlank()) {
            diagnostics.add(ConsoleDiagnostic.sidebarError("Thiếu đỉnh " + label, "Vui lòng nhập đỉnh " + label + " (1.." + nVertices + ") ở thanh bên.", fieldTarget));
            return null;
        }

        String trimmed = value.trim();
        if (!DIGITS_PATTERN.matcher(trimmed).matches()) {
            diagnostics.add(ConsoleDiagnostic.sidebarError("Đỉnh " + label + " không hợp lệ", "Đỉnh " + label + " thanh bên phải là số nguyên 1.." + nVertices + " (chỉ gồm ký tự số).", fieldTarget));
            return null;
        }

        try {
            int intVal = Integer.parseInt(trimmed);
            if (intVal < 1 || intVal > nVertices) {
                diagnostics.add(ConsoleDiagnostic.sidebarError("Đỉnh " + label + " ngoài phạm vi", "Đỉnh " + label + " (" + intVal + ") nằm ngoài phạm vi 1.." + nVertices + ".", fieldTarget));
                return null;
            }
            // Canonicalized decimal string without extraneous leading zeros
            return String.valueOf(intVal);
        } catch (NumberFormatException nfe) {
            diagnostics.add(ConsoleDiagnostic.sidebarError("Đỉnh " + label + " vượt giới hạn", "Đỉnh " + label + " thanh bên vượt phạm vi số nguyên 32-bit.", fieldTarget));
            return null;
        }
    }

    private static Integer parseEndpoint(TokenSpan span, int nVertices, String name, int lineNumber, List<ConsoleDiagnostic> diagnostics) {
        if (!DIGITS_PATTERN.matcher(span.text).matches()) {
            diagnostics.add(ConsoleDiagnostic.error(
                    "Đỉnh " + name + " không phải số nguyên",
                    "Đỉnh " + name + " phải là số nguyên trong khoảng 1.." + nVertices + ". Nhận: '" + span.text + "'",
                    lineNumber, span.startChar, span.endChar
            ));
            return null;
        }

        try {
            int val = Integer.parseInt(span.text);
            if (val < 1 || val > nVertices) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Đỉnh " + name + " ngoài phạm vi",
                        "Đỉnh " + name + " (" + val + ") nằm ngoài phạm vi 1.." + nVertices + ".",
                        lineNumber, span.startChar, span.endChar
                ));
                return null;
            }
            return val;
        } catch (NumberFormatException nfe) {
            diagnostics.add(ConsoleDiagnostic.error(
                    "Đỉnh " + name + " vượt giới hạn số nguyên",
                    "Đỉnh " + name + " vượt phạm vi số nguyên 32-bit. Nhận: " + span.text,
                    lineNumber, span.startChar, span.endChar
            ));
            return null;
        }
    }

    private static Integer parseWeight(TokenSpan span, int lineNumber, List<ConsoleDiagnostic> diagnostics) {
        String token = span.text;
        if (token.contains(".") || token.contains("e") || token.contains("E")) {
            diagnostics.add(ConsoleDiagnostic.error(
                    "Trọng số không được là số thực",
                    "Trọng số w phải là số nguyên dương decimal <= 2147483647 (không chấp nhận số thực hoặc ký pháp khoa học). Nhận: '" + token + "'",
                    lineNumber, span.startChar, span.endChar
            ));
            return null;
        }

        if (token.startsWith("-")) {
            diagnostics.add(ConsoleDiagnostic.error(
                    "Trọng số không được âm",
                    "Trọng số w phải là số nguyên dương (> 0). Nhận: " + token,
                    lineNumber, span.startChar, span.endChar
            ));
            return null;
        }

        if (!DIGITS_PATTERN.matcher(token).matches()) {
            diagnostics.add(ConsoleDiagnostic.error(
                    "Trọng số không hợp lệ",
                    "Trọng số w phải là số nguyên dương decimal <= 2147483647. Nhận: '" + token + "'",
                    lineNumber, span.startChar, span.endChar
            ));
            return null;
        }

        try {
            long val = Long.parseLong(token);
            if (val == 0) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Trọng số phải dương",
                        "Trọng số w trong định dạng Console phải là số nguyên dương (> 0). Không chấp nhận trọng số 0.",
                        lineNumber, span.startChar, span.endChar
                ));
                return null;
            }
            if (val > Integer.MAX_VALUE) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Trọng số vượt quá 32-bit",
                        "Trọng số w = " + val + " vượt quá giá trị số nguyên 32-bit tối đa (2147483647).",
                        lineNumber, span.startChar, span.endChar
                ));
                return null;
            }
            return (int) val;
        } catch (NumberFormatException nfe) {
            diagnostics.add(ConsoleDiagnostic.error(
                    "Trọng số vượt quá 32-bit",
                    "Trọng số w vượt quá giới hạn số nguyên 32-bit. Nhận: " + token,
                    lineNumber, span.startChar, span.endChar
            ));
            return null;
        }
    }

    private static List<TokenSpan> extractTokens(LineRecord lr) {
        List<TokenSpan> tokens = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(lr.text);
        while (matcher.find()) {
            tokens.add(new TokenSpan(matcher.group(), lr.startOffset + matcher.start(), lr.startOffset + matcher.end()));
        }
        return tokens;
    }

    private static List<LineRecord> splitLinesWithOffsets(String text) {
        List<LineRecord> list = new ArrayList<>();
        int len = text.length();
        int lineStart = 0;
        int lineNum = 1;

        for (int i = 0; i < len; i++) {
            char c = text.charAt(i);
            if (c == '\r') {
                if (i + 1 < len && text.charAt(i + 1) == '\n') {
                    list.add(new LineRecord(lineNum++, text.substring(lineStart, i), lineStart, i));
                    i++;
                    lineStart = i + 1;
                } else {
                    list.add(new LineRecord(lineNum++, text.substring(lineStart, i), lineStart, i));
                    lineStart = i + 1;
                }
            } else if (c == '\n') {
                list.add(new LineRecord(lineNum++, text.substring(lineStart, i), lineStart, i));
                lineStart = i + 1;
            }
        }
        if (lineStart <= len) {
            list.add(new LineRecord(lineNum, text.substring(lineStart, len), lineStart, len));
        }
        return list;
    }

    private record LineRecord(int lineNumber, String text, int startOffset, int endOffset) {}
}
