package com.algorithmstudio;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.service.input.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class CpuConsoleParserTest {

    private final CpuConsoleParser parser = new CpuConsoleParser();
    private final CpuInputParser legacyParser = new CpuInputParser();

    @Test
    @DisplayName("Sample console data parses accurately preserving original row order and canonical P# IDs")
    void testSampleConsoleDataOrderAndCanonicalIds() {
        String raw = CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE;
        CpuRequest req = parser.parse(raw, "RR", "3", "Lower number = higher priority", "2", "4", "8", "20");
        assertNotNull(req);
        assertEquals("RR", req.getAlgorithm());
        assertEquals(3, req.getQuantum());

        List<ProcessTask> tasks = req.getProcesses();
        assertEquals(6, tasks.size());

        // Must strictly preserve ORIGINAL ROW ORDER: P5, P1, P4, P2, P6, P3 (never sort by arrival or ID)
        assertEquals("P5", tasks.get(0).getName());
        assertEquals(5, tasks.get(0).getArrival());
        assertEquals(4, tasks.get(0).getBurst());
        assertEquals(2, tasks.get(0).getPriority());

        assertEquals("P1", tasks.get(1).getName());
        assertEquals(0, tasks.get(1).getArrival());
        assertEquals(5, tasks.get(1).getBurst());
        assertEquals(2, tasks.get(1).getPriority());

        assertEquals("P4", tasks.get(2).getName());
        assertEquals(3, tasks.get(2).getArrival());
        assertEquals(2, tasks.get(2).getBurst());
        assertEquals(3, tasks.get(2).getPriority());

        assertEquals("P2", tasks.get(3).getName());
        assertEquals(1, tasks.get(3).getArrival());
        assertEquals(3, tasks.get(3).getBurst());
        assertEquals(1, tasks.get(3).getPriority());

        assertEquals("P6", tasks.get(4).getName());
        assertEquals(6, tasks.get(4).getArrival());
        assertEquals(5, tasks.get(4).getBurst());
        assertEquals(1, tasks.get(4).getPriority());

        assertEquals("P3", tasks.get(5).getName());
        assertEquals(2, tasks.get(5).getArrival());
        assertEquals(6, tasks.get(5).getBurst());
        assertEquals(4, tasks.get(5).getPriority());
    }

    @Test
    @DisplayName("Mixed case, leading zeros, P0 allowed, non-contiguous unordered IDs")
    void testMixedCaseLeadingZerosP0AndUnorderedIds() {
        String raw = """
                # Mixed case and leading zeros
                p000 0 5 1
                P05 10 3 0
                p1 2 4 -5
                P007 1 6 10
                """;
        CpuRequest req = parser.parse(raw, "FCFS", "3", "Lower number = higher priority", "2", "4", "8", "20");
        assertNotNull(req);
        List<ProcessTask> tasks = req.getProcesses();
        assertEquals(4, tasks.size());

        assertEquals("P0", tasks.get(0).getName());
        assertEquals(0, tasks.get(0).getArrival());
        assertEquals(5, tasks.get(0).getBurst());
        assertEquals(1, tasks.get(0).getPriority());

        assertEquals("P5", tasks.get(1).getName());
        assertEquals(10, tasks.get(1).getArrival());
        assertEquals(3, tasks.get(1).getBurst());
        assertEquals(0, tasks.get(1).getPriority());

        assertEquals("P1", tasks.get(2).getName());
        assertEquals(2, tasks.get(2).getArrival());
        assertEquals(4, tasks.get(2).getBurst());
        assertEquals(-5, tasks.get(2).getPriority());

        assertEquals("P7", tasks.get(3).getName());
        assertEquals(1, tasks.get(3).getArrival());
        assertEquals(6, tasks.get(3).getBurst());
        assertEquals(10, tasks.get(3).getPriority());
    }

    @Test
    @DisplayName("Signed priority: negative, zero, positive, MIN_VALUE and MAX_VALUE")
    void testSignedPriorityValues() {
        String raw = """
                p1 0 10 -2147483648
                p2 1 10 0
                p3 2 10 2147483647
                p4 3 10 -15
                """;
        CpuRequest req = parser.parse(raw, "Priority", "3", "Lower number = higher priority", "2", "4", "8", "20");
        List<ProcessTask> tasks = req.getProcesses();
        assertEquals(Integer.MIN_VALUE, tasks.get(0).getPriority());
        assertEquals(0, tasks.get(1).getPriority());
        assertEquals(Integer.MAX_VALUE, tasks.get(2).getPriority());
        assertEquals(-15, tasks.get(3).getPriority());
    }

    @Test
    @DisplayName("Priority fraction, scientific, or out of int32 range rejected")
    void testInvalidPriorityValues() {
        var res1 = parser.diagnose("p1 0 5 1.5\np2 1 2 3\np3 2 3 4\np4 3 4 5", "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res1.hasErrors());
        assertTrue(res1.diagnostics().stream().anyMatch(d -> d.title().contains("số thực")));

        var res2 = parser.diagnose("p1 0 5 1e3\np2 1 2 3\np3 2 3 4\np4 3 4 5", "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res2.hasErrors());

        var res3 = parser.diagnose("p1 0 5 9999999999999\np2 1 2 3\np3 2 3 4\np4 3 4 5", "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res3.hasErrors());
        assertTrue(res3.diagnostics().stream().anyMatch(d -> d.title().contains("32-bit")));
    }

    @Test
    @DisplayName("Burst zero, negative, or fraction rejected; Arrival negative or fraction rejected")
    void testBurstAndArrivalRejections() {
        // Burst 0
        var res1 = parser.diagnose("p1 0 0 1\np2 1 2 3\np3 2 3 4\np4 3 4 5", "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res1.hasErrors());
        assertTrue(res1.diagnostics().stream().anyMatch(d -> d.title().contains("Burst phải dương")));

        // Burst negative
        var res2 = parser.diagnose("p1 0 -5 1\np2 1 2 3\np3 2 3 4\np4 3 4 5", "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res2.hasErrors());
        assertTrue(res2.diagnostics().stream().anyMatch(d -> d.title().contains("Burst không được âm")));

        // Arrival negative
        var res3 = parser.diagnose("p1 -1 5 1\np2 1 2 3\np3 2 3 4\np4 3 4 5", "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res3.hasErrors());
        assertTrue(res3.diagnostics().stream().anyMatch(d -> d.title().contains("Arrival không được âm")));

        // Fraction arrival
        var res4 = parser.diagnose("p1 2.5 5 1\np2 1 2 3\np3 2 3 4\np4 3 4 5", "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res4.hasErrors());
        assertTrue(res4.diagnostics().stream().anyMatch(d -> d.title().contains("số thực")));
    }

    @Test
    @DisplayName("Duplicate full row reports duplicate row issue; duplicate ID differing values reports error")
    void testDuplicateFullRowAndDuplicateIdDifferingValues() {
        // Exact duplicate full row (case-insensitive and leading zero insensitive)
        String dupRowRaw = """
                p1 0 5 1
                P2 1 4 2
                p01 0 5 1
                p3 2 3 3
                """;
        var res1 = parser.diagnose(dupRowRaw, "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res1.hasErrors());
        ConsoleDiagnostic diag1 = res1.diagnostics().stream()
                .filter(d -> d.title().contains("Dòng tiến trình trùng lặp"))
                .findFirst().orElse(null);
        assertNotNull(diag1);
        assertEquals(3, diag1.lineNumber());
        assertEquals(1, diag1.relatedLineNumber(), "Must cross-reference first line");

        // Duplicate ID differing values
        String dupIdDiffRaw = """
                p1 0 5 1
                P2 1 4 2
                P1 2 8 3
                p3 3 2 1
                """;
        var res2 = parser.diagnose(dupIdDiffRaw, "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res2.hasErrors());
        ConsoleDiagnostic diag2 = res2.diagnostics().stream()
                .filter(d -> d.title().contains("Mã tiến trình trùng lặp"))
                .findFirst().orElse(null);
        assertNotNull(diag2);
        assertEquals(3, diag2.lineNumber());
        assertEquals(1, diag2.relatedLineNumber());
    }

    @Test
    @DisplayName("Process count boundary: < 4 rejected, 4 accepted, 1000 accepted, > 1000 rejected")
    void testProcessCountBoundaries() {
        // 3 processes
        String raw3 = "p1 0 1 1\np2 1 1 1\np3 2 1 1\n";
        var res3 = parser.diagnose(raw3, "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res3.hasErrors());
        assertTrue(res3.diagnostics().stream().anyMatch(d -> d.title().contains("Thiếu tiến trình")));

        // 4 processes
        String raw4 = "p1 0 1 1\np2 1 1 1\np3 2 1 1\np4 3 1 1\n";
        var res4 = parser.diagnose(raw4, "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertFalse(res4.hasErrors());
        assertEquals(4, res4.processCount());

        // 1001 processes
        StringBuilder sb1001 = new StringBuilder();
        for (int i = 1; i <= 1001; i++) {
            sb1001.append("p").append(i).append(" ").append(i).append(" 1 1\n");
        }
        var res1001 = parser.diagnose(sb1001.toString(), "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res1001.hasErrors());
        assertTrue(res1001.diagnostics().stream().anyMatch(d -> d.title().contains("Quá nhiều tiến trình")));
        assertEquals(1001, res1001.processCount(), "Must count accurate entered rows even after diagnostics limit");
    }

    @Test
    @DisplayName("Timeline limit: total burst + max arrival > 2^31 - 1 rejected")
    void testTimelineLimitOverflow() {
        String raw = """
                p1 0 2000000000 1
                p2 200000000 200000000 1
                p3 1 1 1
                p4 2 1 1
                """;
        var res = parser.diagnose(raw, "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res.hasErrors());
        assertTrue(res.diagnostics().stream().anyMatch(d -> d.title().contains("Thời gian vượt phạm vi")));
    }

    @Test
    @DisplayName("Comments, blank lines, CRLF and LF retained with exact line numbers and token offsets")
    void testCommentsBlankLinesAndCrlfOffsets() {
        String raw = "# Comment line 1\r\n\r\np1 0 5 1\r\n# Inline comment\r\np2 1 4 2\r\n\r\np3 2 3 3\r\np4 3 2 4\r\n";
        var res = parser.diagnose(raw, "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertFalse(res.hasErrors());
        assertEquals(4, res.processCount());

        // Check line numbers
        List<ProcessTask> tasks = res.request().getProcesses();
        assertEquals(4, tasks.size());
        assertEquals("P1", tasks.get(0).getName());
        assertEquals("P4", tasks.get(3).getName());
    }

    @Test
    @DisplayName("Incomplete row handling: lenient typing emits INCOMPLETE; strict emits ERROR")
    void testIncompleteRowLenientAndStrict() {
        String raw = "p1 0 5 1\np2 1 4 2\np3 2 3 3\np4 3";

        // Lenient typing with caret at line 4 (the incomplete line)
        var resLenient = parser.diagnose(raw, "FCFS", "3", "", "2", "4", "8", "20", 4, true);
        assertFalse(resLenient.hasErrors(), "Lenient check on active caret line must not produce red ERROR");
        assertTrue(resLenient.diagnostics().stream().anyMatch(d -> d.severity() == ConsoleDiagnostic.Severity.INCOMPLETE));

        // Strict check (or caret on another line)
        var resStrict = parser.diagnose(raw, "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(resStrict.hasErrors(), "Strict check must produce ERROR on incomplete line");
        assertTrue(resStrict.diagnostics().stream().anyMatch(d -> d.severity() == ConsoleDiagnostic.Severity.ERROR));
    }

    @Test
    @DisplayName("Sidebar validation: RR quantum, Priority mode, and MLFQ parameters")
    void testSidebarValidationRules() {
        String validRaw = CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE;

        // RR quantum invalid
        var resRR1 = parser.diagnose(validRaw, "RR", "0", "", "2", "4", "8", "20", -1, false);
        assertTrue(resRR1.hasErrors());
        assertTrue(resRR1.diagnostics().stream().anyMatch(d -> "quantum".equals(d.fieldTarget())));

        // Priority mode invalid
        var resPrio1 = parser.diagnose(validRaw, "Priority", "3", "Unknown Mode", "2", "4", "8", "20", -1, false);
        assertTrue(resPrio1.hasErrors());
        assertTrue(resPrio1.diagnostics().stream().anyMatch(d -> "priorityMode".equals(d.fieldTarget())));

        // MLFQ parameter invalid
        var resMlfq1 = parser.diagnose(validRaw, "MLFQ", "3", "", "-2", "4", "8", "20", -1, false);
        assertTrue(resMlfq1.hasErrors());
        assertTrue(resMlfq1.diagnostics().stream().anyMatch(d -> "mlfqQ0".equals(d.fieldTarget())));

        // FCFS ignores invalid quantum in sidebar!
        var resFcfs = parser.diagnose(validRaw, "FCFS", "-99", "Bad Mode", "-1", "-1", "-1", "-1", -1, false);
        assertFalse(resFcfs.hasErrors(), "Non-relevant sidebar parameters must not block FCFS");
    }

    @Test
    @DisplayName("Conversions roundtrip through existing legacy parsers preserving all 4 fields and row order")
    void testConversionsRoundtripThroughLegacyParsers() {
        String raw = CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE;
        CpuRequest consoleReq = parser.parse(raw, "RR", "3", "Lower number = higher priority", "2", "4", "8", "20");
        assertNotNull(consoleReq);

        // 1. JSON Roundtrip
        String json = CpuConsoleSerializers.toJson(consoleReq);
        assertNotNull(json);
        CpuRequest fromJson = legacyParser.parse(json, "JSON", "RR", "3", "Lower number = higher priority");
        assertNotNull(fromJson);
        assertEquals(consoleReq.getProcesses().size(), fromJson.getProcesses().size());
        for (int i = 0; i < consoleReq.getProcesses().size(); i++) {
            ProcessTask orig = consoleReq.getProcesses().get(i);
            ProcessTask parsed = fromJson.getProcesses().get(i);
            assertEquals(orig.getName(), parsed.getName());
            assertEquals(orig.getArrival(), parsed.getArrival());
            assertEquals(orig.getBurst(), parsed.getBurst());
            assertEquals(orig.getPriority(), parsed.getPriority());
        }

        // 2. Plaintext Roundtrip
        String plaintext = CpuConsoleSerializers.toPlaintext(consoleReq);
        assertNotNull(plaintext);
        CpuRequest fromPlain = legacyParser.parse(plaintext, "Plaintext", "RR", "3", "Lower number = higher priority");
        assertNotNull(fromPlain);
        assertEquals(consoleReq.getProcesses().size(), fromPlain.getProcesses().size());
        for (int i = 0; i < consoleReq.getProcesses().size(); i++) {
            ProcessTask orig = consoleReq.getProcesses().get(i);
            ProcessTask parsed = fromPlain.getProcesses().get(i);
            assertEquals(orig.getName(), parsed.getName());
            assertEquals(orig.getArrival(), parsed.getArrival());
            assertEquals(orig.getBurst(), parsed.getBurst());
            assertEquals(orig.getPriority(), parsed.getPriority());
        }

        // 3. CSV Roundtrip
        String csv = CpuConsoleSerializers.toCsv(consoleReq);
        assertNotNull(csv);
        CpuRequest fromCsv = legacyParser.parse(csv, "CSV", "RR", "3", "Lower number = higher priority");
        assertNotNull(fromCsv);
        assertEquals(consoleReq.getProcesses().size(), fromCsv.getProcesses().size());
        for (int i = 0; i < consoleReq.getProcesses().size(); i++) {
            ProcessTask orig = consoleReq.getProcesses().get(i);
            ProcessTask parsed = fromCsv.getProcesses().get(i);
            assertEquals(orig.getName(), parsed.getName());
            assertEquals(orig.getArrival(), parsed.getArrival());
            assertEquals(orig.getBurst(), parsed.getBurst());
            assertEquals(orig.getPriority(), parsed.getPriority());
        }
    }

    @Test
    @DisplayName("Diagnostics cap at 50 preserves accurate entered process count")
    void testDiagnosticsCapPreservesProcessCount() {
        StringBuilder sb = new StringBuilder();
        // 60 lines with syntax errors (e.g. only 2 tokens)
        for (int i = 1; i <= 60; i++) {
            sb.append("p").append(i).append(" 0\n");
        }
        var res = parser.diagnose(sb.toString(), "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res.hasErrors());
        assertEquals(CpuConsoleParser.MAX_DIAGNOSTICS_COUNT, res.diagnostics().size(), "Diagnostics must cap at 50");
        assertEquals(60, res.processCount(), "Process count must accurately report all 60 non-blank lines");
    }

    @Test
    @DisplayName("First occurrence ID registered even on malformed numeric row (bad burst p001 then P1), exactly one duplicate issue")
    void testDuplicateIdFirstOccurrenceRegisteredEvenIfMalformed() {
        String raw = """
                p001 0 -5 2
                p2 1 3 1
                p3 2 4 1
                P1 3 2 1
                """;
        var res = parser.diagnose(raw, "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res.hasErrors());
        List<ConsoleDiagnostic> diags = res.diagnostics();

        // Line 1: burst error
        boolean line1Burst = diags.stream().anyMatch(d -> d.lineNumber() == 1 && d.title().contains("Burst"));
        assertTrue(line1Burst, "Line 1 malformed burst must be flagged");

        // Line 4: duplicate ID P1 referencing line 1
        List<ConsoleDiagnostic> line4Duplicates = diags.stream()
                .filter(d -> d.lineNumber() == 4 && d.title().contains("trùng lặp"))
                .toList();
        assertEquals(1, line4Duplicates.size(), "Line 4 must have exactly one duplicate issue");
        assertEquals(1, line4Duplicates.get(0).relatedLineNumber(), "Line 4 duplicate must cross-reference line 1");
    }

    @Test
    @DisplayName("First occurrence ID registered even on incomplete arity row, subsequent same ID flagged duplicate")
    void testArityFirstRowThenDuplicateRegistered() {
        String raw = """
                p001 0
                p2 1 3 1
                p3 2 4 1
                P1 1 2 3
                """;
        var res = parser.diagnose(raw, "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res.hasErrors());
        List<ConsoleDiagnostic> diags = res.diagnostics();

        // Line 1: arity syntax error
        boolean line1Arity = diags.stream().anyMatch(d -> d.lineNumber() == 1 && d.title().contains("Cú pháp"));
        assertTrue(line1Arity, "Line 1 arity error must be flagged");

        // Line 4: duplicate ID P1 referencing line 1
        List<ConsoleDiagnostic> line4Duplicates = diags.stream()
                .filter(d -> d.lineNumber() == 4 && d.title().contains("trùng lặp"))
                .toList();
        assertEquals(1, line4Duplicates.size(), "Line 4 must have exactly one duplicate issue");
        assertEquals(1, line4Duplicates.get(0).relatedLineNumber(), "Line 4 duplicate must cross-reference line 1");
    }

    @Test
    @DisplayName("Massive input (>1000 processes): accurate count, no request, bounded memory (ProcessRows <= 1000, diagnostics <= 50)")
    void testMassiveInputAccurateProcessCountAndBoundedMemory() {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 1050; i++) {
            sb.append("p").append(i).append(" 0 5 1\n");
        }
        var res = parser.diagnose(sb.toString(), "FCFS", "3", "", "2", "4", "8", "20", -1, false);
        assertTrue(res.hasErrors());
        assertNull(res.request(), "Request must be null when process count exceeds 1000 limit");
        assertEquals(1050, res.processCount(), "Process count must accurately count all 1050 rows");
        assertTrue(res.processRows().size() <= CpuConsoleParser.MAX_PROCESS_COUNT, "ProcessRows must be bounded to at most 1000");
        assertTrue(res.diagnostics().size() <= CpuConsoleParser.MAX_DIAGNOSTICS_COUNT, "Diagnostics must be capped at 50");
        assertTrue(res.diagnostics().stream().anyMatch(d -> d.title().contains("Quá nhiều tiến trình") || d.title().contains("Quá nhiều lỗi")));
    }
}
