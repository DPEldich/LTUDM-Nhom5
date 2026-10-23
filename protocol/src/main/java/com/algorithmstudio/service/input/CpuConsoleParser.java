package com.algorithmstudio.service.input;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.ProcessTask;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser and diagnostic engine for CPU Console format (INPUT-CPU-CONSOLE-01).
 * <p>
 * Specifications:
 * <ul>
 *   <li>No header or declared process count. First non-blank line is the first process.</li>
 *   <li>Each process row contains exactly four tokens: 'p# arrival burst priority'.</li>
 *   <li>Process ID: case-insensitive p/P prefix, decimal nonnegative integer <= 2147483647 (P0 allowed).</li>
 *   <li>Canonicalize to uppercase 'P#' without leading zeros (e.g. 'p001' and 'P1' become 'P1', 'p0' becomes 'P0').</li>
 *   <li>Registers canonical ID at first occurrence even if numeric values or arity are malformed.</li>
 *   <li>Preserve original row order: never sort by arrival or ID.</li>
 *   <li>Arrival: decimal int >= 0.</li>
 *   <li>Burst: decimal int > 0.</li>
 *   <li>Priority: signed int32 (negative, zero, positive allowed).</li>
 *   <li>Duplicates: identical 4-field row reports duplicate row issue; duplicate ID differing values reports error (no overwrite). Both cross-reference first line.</li>
 *   <li>Bounds: min 4, max 1000 processes; total burst + max arrival <= 2147483647; max 2 MB UTF-8.</li>
 *   <li>Diagnostics bounded at 50 with truncation notice, while memory is bounded to max 1000 and entered count is accurate.</li>
 *   <li>Relevant sidebar parameters: RR quantum, Priority mode, MLFQ quanta and boost.</li>
 * </ul>
 */
public final class CpuConsoleParser {

    public static final int MAX_PROCESS_COUNT = 1000;
    public static final int MIN_PROCESS_COUNT = 4;
    public static final int MAX_DIAGNOSTICS_COUNT = 50;

    public static final String DEFAULT_CONSOLE_SAMPLE = """
            p5 5 4 2
            p1 0 5 2
            p4 3 2 3
            p2 1 3 1
            p6 6 5 1
            p3 2 6 4
            """;

    public static final String CONSOLE_HINT = "Mỗi dòng 'p# arrival burst priority'. Tối thiểu 4 tiến trình, tối đa 1000. Tiền tố p/P, arrival ≥ 0, burst > 0, priority có dấu. Thuật toán không dùng độ ưu tiên sẽ bỏ qua thứ tự priority. Tham số thuật toán ở thanh bên. UTF-8 • tối đa 2 MB.";

    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\S+");
    private static final Pattern DIGITS_PATTERN = Pattern.compile("^\\d+$");
    private static final Pattern SIGNED_INT_PATTERN = Pattern.compile("^[+-]?\\d+$");
    private static final Pattern ID_PREFIX_PATTERN = Pattern.compile("^([pP])(.*)$");

    public record TokenSpan(String text, int startChar, int endChar) {}

    public record ProcessRowRecord(
            int lineNumber,
            String canonicalId,
            TokenSpan idSpan,
            TokenSpan arrivalSpan,
            TokenSpan burstSpan,
            TokenSpan prioritySpan,
            int lineStart,
            int lineEnd
    ) {}

    public record ConsoleParseResult(
            CpuRequest request,
            List<ConsoleDiagnostic> diagnostics,
            int processCount,
            int totalLines,
            List<ProcessRowRecord> processRows
    ) {
        public boolean hasErrors() {
            return diagnostics.stream().anyMatch(d ->
                    d.severity() == ConsoleDiagnostic.Severity.ERROR ||
                    d.severity() == ConsoleDiagnostic.Severity.PARSE_ERROR);
        }
    }

    public CpuRequest parse(String raw, String algorithm, String quantum, String priorityMode,
                            String mlfqQ0, String mlfqQ1, String mlfqQ2, String mlfqBoost) {
        ConsoleParseResult result = diagnose(raw, algorithm, quantum, priorityMode, mlfqQ0, mlfqQ1, mlfqQ2, mlfqBoost, -1, false);
        if (result.hasErrors()) {
            ConsoleDiagnostic firstErr = result.diagnostics().stream()
                    .filter(d -> d.severity() == ConsoleDiagnostic.Severity.ERROR || d.severity() == ConsoleDiagnostic.Severity.PARSE_ERROR)
                    .findFirst()
                    .orElse(null);
            String msg = firstErr != null ? firstErr.display() : "Dữ liệu CPU Console không hợp lệ.";
            throw new InputValidationException(msg);
        }
        if (result.request() == null) {
            throw new InputValidationException("Không thể khởi tạo yêu cầu CPU từ Console.");
        }
        return result.request();
    }

    public ConsoleParseResult diagnose(
            String raw,
            String algorithm,
            String quantum,
            String priorityMode,
            String mlfqQ0,
            String mlfqQ1,
            String mlfqQ2,
            String mlfqBoost,
            int caretLineIndex,
            boolean lenientIncomplete
    ) {
        List<ConsoleDiagnostic> diagnostics = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            diagnostics.add(ConsoleDiagnostic.parseError(
                    "Dữ liệu rỗng",
                    "Vui lòng nhập danh sách tiến trình theo định dạng 'p# arrival burst priority'.",
                    1, 0, 0
            ));
            return new ConsoleParseResult(null, diagnostics, 0, 0, Collections.emptyList());
        }

        try {
            InputSupport.checkSize(raw);
        } catch (IllegalArgumentException ex) {
            diagnostics.add(ConsoleDiagnostic.parseError(
                    "Vượt kích thước",
                    ex.getMessage(),
                    1, 0, Math.min(raw.length(), 100)
            ));
            return new ConsoleParseResult(null, diagnostics, 0, 0, Collections.emptyList());
        }

        String normAlg = CpuValidationService.normalizeAlgorithm(algorithm);
        if (normAlg == null) {
            diagnostics.add(ConsoleDiagnostic.error(
                    "Thuật toán không hợp lệ",
                    "Thuật toán không được hỗ trợ: " + algorithm + ". Chỉ chấp nhận FCFS, SJF, Priority, RR, SRTF, MLFQ.",
                    1, 0, 0
            ));
            normAlg = "RR";
        }

        // Validate relevant sidebar fields
        Integer parsedQuantum = validateSidebarQuantum(normAlg, quantum, diagnostics);
        String parsedPriorityMode = validateSidebarPriorityMode(normAlg, priorityMode, diagnostics);
        int[] parsedMlfqParams = validateSidebarMlfq(normAlg, mlfqQ0, mlfqQ1, mlfqQ2, mlfqBoost, diagnostics);

        List<LineRecord> lines = splitLinesWithOffsets(raw);
        int totalLines = lines.size();

        List<ProcessTask> tasks = new ArrayList<>();
        List<ProcessRowRecord> processRows = new ArrayList<>();
        Map<String, ProcessRecord> seenIds = new HashMap<>();
        int enteredProcessesCount = 0;
        boolean hasIncompleteLine = false;
        boolean truncationNoticeAdded = false;

        for (LineRecord lr : lines) {
            String trimmed = lr.text.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }

            // Always increment process count for non-blank, non-comment rows
            enteredProcessesCount++;

            boolean isCaretHere = (lr.lineNumber == caretLineIndex);
            List<TokenSpan> tokens = extractTokens(lr);

            if (isCaretHere && lenientIncomplete && tokens.size() < 4) {
                hasIncompleteLine = true;
                if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT - 1) {
                    int start = tokens.isEmpty() ? lr.startOffset : tokens.get(0).startChar;
                    int end = tokens.isEmpty() ? lr.endOffset : tokens.get(tokens.size() - 1).endChar;
                    diagnostics.add(ConsoleDiagnostic.incomplete(
                            "Đang nhập tiến trình",
                            "Dòng tiến trình đang nhập dở dang (cần 4 giá trị [p# arrival burst priority], hiện có " + tokens.size() + ").",
                            lr.lineNumber, start, end
                    ));
                } else if (!truncationNoticeAdded && diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                    diagnostics.add(ConsoleDiagnostic.warning("Quá nhiều lỗi", "Đã đạt giới hạn hiển thị " + (MAX_DIAGNOSTICS_COUNT - 1) + " lỗi đầu tiên. Các lỗi tiếp theo đã được rút gọn.", -1, -1, -1));
                    truncationNoticeAdded = true;
                }
                // Try resolving token 0 for early duplicate registration
                if (!tokens.isEmpty()) {
                    String candidateId = parseProcessIdQuiet(tokens.get(0));
                    if (candidateId != null && !seenIds.containsKey(candidateId) && seenIds.size() < MAX_PROCESS_COUNT) {
                        seenIds.put(candidateId, new ProcessRecord(lr.lineNumber, candidateId, null, null, null));
                    }
                }
                continue;
            }

            if (tokens.size() != 4) {
                if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT - 1) {
                    int start = tokens.isEmpty() ? lr.startOffset : tokens.get(0).startChar;
                    int end = tokens.isEmpty() ? lr.endOffset : tokens.get(tokens.size() - 1).endChar;
                    diagnostics.add(ConsoleDiagnostic.error(
                            "Cú pháp dòng tiến trình không hợp lệ",
                            "Dòng tiến trình cần đúng 4 giá trị [p# arrival burst priority] (nhận " + tokens.size() + " giá trị).",
                            lr.lineNumber, start, end
                    ));
                } else if (!truncationNoticeAdded && diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                    diagnostics.add(ConsoleDiagnostic.warning("Quá nhiều lỗi", "Đã đạt giới hạn hiển thị " + (MAX_DIAGNOSTICS_COUNT - 1) + " lỗi đầu tiên. Các lỗi tiếp theo đã được rút gọn.", -1, -1, -1));
                    truncationNoticeAdded = true;
                }

                // If token 0 is present and valid ID, register it so subsequent duplicates are caught
                if (!tokens.isEmpty()) {
                    String candidateId = parseProcessIdQuiet(tokens.get(0));
                    if (candidateId != null) {
                        if (seenIds.containsKey(candidateId)) {
                            ProcessRecord prev = seenIds.get(candidateId);
                            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT - 1) {
                                diagnostics.add(ConsoleDiagnostic.duplicateError(
                                        "Mã tiến trình trùng lặp",
                                        "Mã tiến trình " + candidateId + " đã tồn tại ở dòng " + prev.lineNumber + " với giá trị khác.",
                                        lr.lineNumber, tokens.get(0).startChar, tokens.get(0).endChar, prev.lineNumber
                                ));
                            } else if (!truncationNoticeAdded && diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                                diagnostics.add(ConsoleDiagnostic.warning("Quá nhiều lỗi", "Đã đạt giới hạn hiển thị " + (MAX_DIAGNOSTICS_COUNT - 1) + " lỗi đầu tiên. Các lỗi tiếp theo đã được rút gọn.", -1, -1, -1));
                                truncationNoticeAdded = true;
                            }
                        } else if (seenIds.size() < MAX_PROCESS_COUNT) {
                            seenIds.put(candidateId, new ProcessRecord(lr.lineNumber, candidateId, null, null, null));
                        }
                    }
                }
                continue;
            }

            TokenSpan spanId = tokens.get(0);
            TokenSpan spanArrival = tokens.get(1);
            TokenSpan spanBurst = tokens.get(2);
            TokenSpan spanPriority = tokens.get(3);

            String canonicalId = parseProcessId(spanId, lr.lineNumber, diagnostics);
            Integer arrivalVal = parseArrival(spanArrival, lr.lineNumber, diagnostics);
            Integer burstVal = parseBurst(spanBurst, lr.lineNumber, diagnostics);
            Integer priorityVal = parsePriority(spanPriority, lr.lineNumber, diagnostics);

            if (diagnostics.size() >= MAX_DIAGNOSTICS_COUNT - 1 && !truncationNoticeAdded) {
                if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                    diagnostics.add(ConsoleDiagnostic.warning("Quá nhiều lỗi", "Đã đạt giới hạn hiển thị " + (MAX_DIAGNOSTICS_COUNT - 1) + " lỗi đầu tiên. Các lỗi tiếp theo đã được rút gọn.", -1, -1, -1));
                }
                truncationNoticeAdded = true;
            }

            if (canonicalId != null) {
                if (seenIds.containsKey(canonicalId)) {
                    ProcessRecord prev = seenIds.get(canonicalId);
                    if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT - 1) {
                        boolean exactDuplicateRow = arrivalVal != null && burstVal != null && priorityVal != null
                                && prev.arrival != null && prev.burst != null && prev.priority != null
                                && prev.arrival.equals(arrivalVal)
                                && prev.burst.equals(burstVal)
                                && prev.priority.equals(priorityVal);
                        if (exactDuplicateRow) {
                            diagnostics.add(ConsoleDiagnostic.duplicateError(
                                    "Dòng tiến trình trùng lặp",
                                    "Tiến trình " + canonicalId + " bị khai báo trùng lặp hoàn toàn với dòng " + prev.lineNumber + ".",
                                    lr.lineNumber, lr.startOffset, lr.endOffset, prev.lineNumber
                            ));
                        } else {
                            diagnostics.add(ConsoleDiagnostic.duplicateError(
                                    "Mã tiến trình trùng lặp",
                                    "Mã tiến trình " + canonicalId + " đã tồn tại ở dòng " + prev.lineNumber + " với giá trị khác.",
                                    lr.lineNumber, spanId.startChar, spanId.endChar, prev.lineNumber
                            ));
                        }
                    } else if (!truncationNoticeAdded && diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                        diagnostics.add(ConsoleDiagnostic.warning("Quá nhiều lỗi", "Đã đạt giới hạn hiển thị " + (MAX_DIAGNOSTICS_COUNT - 1) + " lỗi đầu tiên. Các lỗi tiếp theo đã được rút gọn.", -1, -1, -1));
                        truncationNoticeAdded = true;
                    }
                } else {
                    // Register canonical ID at first occurrence even if numeric values are malformed!
                    if (seenIds.size() < MAX_PROCESS_COUNT) {
                        seenIds.put(canonicalId, new ProcessRecord(lr.lineNumber, canonicalId, arrivalVal, burstVal, priorityVal));
                    }
                    if (arrivalVal != null && burstVal != null && priorityVal != null) {
                        if (tasks.size() < MAX_PROCESS_COUNT) {
                            tasks.add(new ProcessTask(canonicalId, arrivalVal, burstVal, priorityVal));
                        }
                    }
                }

                // Record source mapping for server diagnostics routing
                if (processRows.size() < MAX_PROCESS_COUNT) {
                    processRows.add(new ProcessRowRecord(lr.lineNumber, canonicalId, spanId, spanArrival, spanBurst, spanPriority, lr.startOffset, lr.endOffset));
                }
            }
        }

        // Process count range check: min 4, max 1000
        if (enteredProcessesCount < MIN_PROCESS_COUNT) {
            boolean suppressForTyping = lenientIncomplete && (hasIncompleteLine || enteredProcessesCount > 0);
            if (!suppressForTyping && diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Thiếu tiến trình",
                        "Cần tối thiểu 4 tiến trình theo quy định (hiện có " + enteredProcessesCount + " tiến trình).",
                        -1, -1, -1
                ));
            }
        } else if (enteredProcessesCount > MAX_PROCESS_COUNT) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Quá nhiều tiến trình",
                        "Số lượng tiến trình (" + enteredProcessesCount + ") vượt quá giới hạn tối đa " + MAX_PROCESS_COUNT + ".",
                        -1, -1, -1
                ));
            }
        }

        // Timeline overflow limit (total burst + max arrival <= 2^31 - 1)
        long totalBurst = 0;
        long maxArrival = 0;
        for (ProcessTask t : tasks) {
            totalBurst += t.getBurst();
            maxArrival = Math.max(maxArrival, t.getArrival());
        }
        if (totalBurst + maxArrival > Integer.MAX_VALUE) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Thời gian vượt phạm vi",
                        "Tổng burst (" + totalBurst + ") và arrival tối đa (" + maxArrival + ") vượt phạm vi timeline 32-bit (tối đa 2147483647).",
                        -1, -1, -1
                ));
            }
        }

        boolean hasBlockingErrors = diagnostics.stream().anyMatch(d ->
                d.severity() == ConsoleDiagnostic.Severity.ERROR ||
                d.severity() == ConsoleDiagnostic.Severity.PARSE_ERROR ||
                d.severity() == ConsoleDiagnostic.Severity.INCOMPLETE);

        CpuRequest request = null;
        if (!hasBlockingErrors && enteredProcessesCount >= MIN_PROCESS_COUNT && enteredProcessesCount <= MAX_PROCESS_COUNT && tasks.size() == enteredProcessesCount) {
            int q = parsedQuantum != null ? parsedQuantum : 3;
            String pm = parsedPriorityMode != null ? parsedPriorityMode : "Lower number = higher priority";
            int q0 = parsedMlfqParams[0];
            int q1 = parsedMlfqParams[1];
            int q2 = parsedMlfqParams[2];
            int boost = parsedMlfqParams[3];
            request = new CpuRequest(normAlg, q, pm, tasks, q0, q1, q2, boost);
        }

        return new ConsoleParseResult(request, diagnostics, enteredProcessesCount, totalLines, processRows);
    }

    private static String parseProcessIdQuiet(TokenSpan span) {
        if (span == null || span.text == null) return null;
        Matcher prefixMatcher = ID_PREFIX_PATTERN.matcher(span.text);
        if (!prefixMatcher.matches()) return null;
        String numPart = prefixMatcher.group(2);
        if (!DIGITS_PATTERN.matcher(numPart).matches()) return null;
        try {
            long val = Long.parseLong(numPart);
            if (val < 0 || val > Integer.MAX_VALUE) return null;
            return "P" + val;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String parseProcessId(TokenSpan span, int lineNumber, List<ConsoleDiagnostic> diagnostics) {
        String token = span.text;
        Matcher prefixMatcher = ID_PREFIX_PATTERN.matcher(token);
        if (!prefixMatcher.matches()) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Tiền tố tiến trình không hợp lệ",
                        "Mã tiến trình phải bắt đầu bằng 'p' hoặc 'P' theo sau là số nguyên không âm (ví dụ: p1, P2). Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }

        String numPart = prefixMatcher.group(2);
        if (numPart.isEmpty()) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Thiếu số thứ tự tiến trình",
                        "Thiếu số thứ tự tiến trình sau tiền tố '" + prefixMatcher.group(1) + "'. Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }

        if (!DIGITS_PATTERN.matcher(numPart).matches()) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Số thứ tự tiến trình không hợp lệ",
                        "Số thứ tự tiến trình phải là các chữ số ASCII không âm (không chấp nhận số âm, số thực hoặc ký tự khác). Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }

        try {
            long parsedNum = Long.parseLong(numPart);
            if (parsedNum < 0 || parsedNum > Integer.MAX_VALUE) {
                if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                    diagnostics.add(ConsoleDiagnostic.error(
                            "Mã tiến trình vượt giới hạn",
                            "Số thứ tự tiến trình vượt quá phạm vi số nguyên 32-bit (tối đa 2147483647). Nhận: '" + token + "'",
                            lineNumber, span.startChar, span.endChar
                    ));
                }
                return null;
            }
            // Canonicalized form: 'P' + decimal without leading zeros (P0 for 0)
            return "P" + parsedNum;
        } catch (NumberFormatException nfe) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Mã tiến trình vượt giới hạn",
                        "Số thứ tự tiến trình vượt quá phạm vi số nguyên 32-bit. Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }
    }

    private static Integer parseArrival(TokenSpan span, int lineNumber, List<ConsoleDiagnostic> diagnostics) {
        String token = span.text;
        if (token.contains(".") || token.contains("e") || token.contains("E")) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Arrival không được là số thực",
                        "Arrival phải là số nguyên không âm (≥ 0, không chấp nhận số thực hoặc ký pháp khoa học). Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }

        if (token.startsWith("-")) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Arrival không được âm",
                        "Arrival phải là số nguyên không âm (≥ 0). Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }

        if (!DIGITS_PATTERN.matcher(token).matches()) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Arrival không hợp lệ",
                        "Arrival phải là số nguyên không âm (≥ 0). Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }

        try {
            long val = Long.parseLong(token);
            if (val > Integer.MAX_VALUE) {
                if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                    diagnostics.add(ConsoleDiagnostic.error(
                            "Arrival vượt quá 32-bit",
                            "Arrival = " + val + " vượt quá giá trị số nguyên 32-bit tối đa (2147483647).",
                            lineNumber, span.startChar, span.endChar
                    ));
                }
                return null;
            }
            return (int) val;
        } catch (NumberFormatException nfe) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Arrival vượt quá 32-bit",
                        "Arrival vượt quá giới hạn số nguyên 32-bit. Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }
    }

    private static Integer parseBurst(TokenSpan span, int lineNumber, List<ConsoleDiagnostic> diagnostics) {
        String token = span.text;
        if (token.contains(".") || token.contains("e") || token.contains("E")) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Burst không được là số thực",
                        "Burst phải là số nguyên dương (> 0, không chấp nhận số thực hoặc ký pháp khoa học). Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }

        if (token.startsWith("-")) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Burst không được âm",
                        "Burst phải là số nguyên dương (> 0). Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }

        if (!DIGITS_PATTERN.matcher(token).matches()) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Burst không hợp lệ",
                        "Burst phải là số nguyên dương (> 0). Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }

        try {
            long val = Long.parseLong(token);
            if (val <= 0) {
                if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                    diagnostics.add(ConsoleDiagnostic.error(
                            "Burst phải dương",
                            "Burst phải là số nguyên dương (> 0). Không chấp nhận burst bằng 0.",
                            lineNumber, span.startChar, span.endChar
                    ));
                }
                return null;
            }
            if (val > Integer.MAX_VALUE) {
                if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                    diagnostics.add(ConsoleDiagnostic.error(
                            "Burst vượt quá 32-bit",
                            "Burst = " + val + " vượt quá giá trị số nguyên 32-bit tối đa (2147483647).",
                            lineNumber, span.startChar, span.endChar
                    ));
                }
                return null;
            }
            return (int) val;
        } catch (NumberFormatException nfe) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Burst vượt quá 32-bit",
                        "Burst vượt quá giới hạn số nguyên 32-bit. Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }
    }

    private static Integer parsePriority(TokenSpan span, int lineNumber, List<ConsoleDiagnostic> diagnostics) {
        String token = span.text;
        if (token.contains(".") || token.contains("e") || token.contains("E")) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Priority không được là số thực",
                        "Priority phải là số nguyên có dấu (signed 32-bit integer, không chấp nhận số thực hoặc ký pháp khoa học). Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }

        if (!SIGNED_INT_PATTERN.matcher(token).matches()) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Priority không hợp lệ",
                        "Priority phải là số nguyên có dấu 32-bit hợp lệ (ví dụ: -2, 0, 5). Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }

        try {
            long val = Long.parseLong(token);
            if (val < Integer.MIN_VALUE || val > Integer.MAX_VALUE) {
                if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                    diagnostics.add(ConsoleDiagnostic.error(
                            "Priority vượt quá 32-bit",
                            "Priority = " + val + " vượt ngoài phạm vi số nguyên 32-bit có dấu [" + Integer.MIN_VALUE + " .. " + Integer.MAX_VALUE + "].",
                            lineNumber, span.startChar, span.endChar
                    ));
                }
                return null;
            }
            return (int) val;
        } catch (NumberFormatException nfe) {
            if (diagnostics.size() < MAX_DIAGNOSTICS_COUNT) {
                diagnostics.add(ConsoleDiagnostic.error(
                        "Priority vượt quá 32-bit",
                        "Priority vượt ngoài phạm vi số nguyên 32-bit có dấu. Nhận: '" + token + "'",
                        lineNumber, span.startChar, span.endChar
                ));
            }
            return null;
        }
    }

    private static Integer validateSidebarQuantum(String algorithm, String quantum, List<ConsoleDiagnostic> diagnostics) {
        if (!"RR".equals(algorithm)) {
            return 3;
        }
        if (quantum == null || quantum.isBlank()) {
            diagnostics.add(ConsoleDiagnostic.sidebarError(
                    "Thiếu Quantum",
                    "Vui lòng nhập Quantum cho thuật toán Round Robin ở thanh bên.",
                    "quantum"
            ));
            return null;
        }
        String trimmed = quantum.trim();
        if (!DIGITS_PATTERN.matcher(trimmed).matches()) {
            diagnostics.add(ConsoleDiagnostic.sidebarError(
                    "Quantum không hợp lệ",
                    "Quantum phải là số nguyên dương (> 0). Nhận: '" + trimmed + "'",
                    "quantum"
            ));
            return null;
        }
        try {
            long val = Long.parseLong(trimmed);
            if (val <= 0 || val > Integer.MAX_VALUE) {
                diagnostics.add(ConsoleDiagnostic.sidebarError(
                        "Quantum không hợp lệ",
                        "Quantum phải là số nguyên dương (> 0 và ≤ 2147483647).",
                        "quantum"
                ));
                return null;
            }
            return (int) val;
        } catch (NumberFormatException nfe) {
            diagnostics.add(ConsoleDiagnostic.sidebarError(
                    "Quantum vượt giới hạn",
                    "Quantum vượt quá phạm vi số nguyên 32-bit.",
                    "quantum"
            ));
            return null;
        }
    }

    private static String validateSidebarPriorityMode(String algorithm, String priorityMode, List<ConsoleDiagnostic> diagnostics) {
        if (!"Priority".equals(algorithm)) {
            return "Lower number = higher priority";
        }
        if (priorityMode == null || (!"Lower number = higher priority".equalsIgnoreCase(priorityMode.trim())
                && !"Higher number = higher priority".equalsIgnoreCase(priorityMode.trim()))) {
            diagnostics.add(ConsoleDiagnostic.sidebarError(
                    "Chế độ ưu tiên không hợp lệ",
                    "Vui lòng chọn chế độ ưu tiên ở thanh bên ('Lower number = higher priority' hoặc 'Higher number = higher priority').",
                    "priorityMode"
            ));
            return null;
        }
        return "Higher number = higher priority".equalsIgnoreCase(priorityMode.trim())
                ? "Higher number = higher priority" : "Lower number = higher priority";
    }

    private static int[] validateSidebarMlfq(String algorithm, String q0, String q1, String q2, String boost, List<ConsoleDiagnostic> diagnostics) {
        if (!"MLFQ".equals(algorithm)) {
            return new int[]{2, 4, 8, 20};
        }
        int parsedQ0 = validateSingleMlfqParam(q0, "Quantum Q0", "mlfqQ0", 2, diagnostics);
        int parsedQ1 = validateSingleMlfqParam(q1, "Quantum Q1", "mlfqQ1", 4, diagnostics);
        int parsedQ2 = validateSingleMlfqParam(q2, "Quantum Q2", "mlfqQ2", 8, diagnostics);
        int parsedBoost = validateSingleMlfqParam(boost, "Chu kỳ boost", "mlfqBoost", 20, diagnostics);
        return new int[]{parsedQ0, parsedQ1, parsedQ2, parsedBoost};
    }

    private static int validateSingleMlfqParam(String valStr, String label, String target, int defaultVal, List<ConsoleDiagnostic> diagnostics) {
        if (valStr == null || valStr.isBlank()) {
            diagnostics.add(ConsoleDiagnostic.sidebarError(
                    label + " không hợp lệ",
                    label + " của MLFQ phải là số nguyên dương (> 0).",
                    target
            ));
            return defaultVal;
        }
        String trimmed = valStr.trim();
        if (!DIGITS_PATTERN.matcher(trimmed).matches()) {
            diagnostics.add(ConsoleDiagnostic.sidebarError(
                    label + " không hợp lệ",
                    label + " của MLFQ phải là số nguyên dương (> 0). Nhận: '" + trimmed + "'",
                    target
            ));
            return defaultVal;
        }
        try {
            long val = Long.parseLong(trimmed);
            if (val <= 0 || val > Integer.MAX_VALUE) {
                diagnostics.add(ConsoleDiagnostic.sidebarError(
                        label + " không hợp lệ",
                        label + " của MLFQ phải là số nguyên dương (> 0 và ≤ 2147483647).",
                        target
                ));
                return defaultVal;
            }
            return (int) val;
        } catch (NumberFormatException nfe) {
            diagnostics.add(ConsoleDiagnostic.sidebarError(
                    label + " vượt giới hạn",
                    label + " của MLFQ vượt quá phạm vi số nguyên 32-bit.",
                    target
            ));
            return defaultVal;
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
    private record ProcessRecord(int lineNumber, String canonicalId, Integer arrival, Integer burst, Integer priority) {}
}
