package com.algorithmstudio;

import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.service.input.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class GraphConsoleParserTest {

    private final GraphConsoleParser parser = new GraphConsoleParser();
    private final GraphInputParser generalParser = new GraphInputParser();

    @Test
    @DisplayName("Valid Console parse with comments, blank lines, tabs and preserves 1..n numeric IDs")
    void testValidConsoleParse() {
        String raw = """
                # This is a sample graph input
                   
                # Comments and blank lines should be ignored
                10 5
                   # Edge list starts here
                1\t2\t10
                2 3 5
                
                # Another comment
                3 4 8
                4 5 12
                5 10 3
                """;

        GraphRequest request = parser.parse(raw, "Dijkstra", "Undirected", "1", "10");
        assertNotNull(request);
        assertEquals("Dijkstra", request.getAlgorithm());
        assertEquals("Undirected", request.getMode());
        assertEquals("1", request.getSource());
        assertEquals("10", request.getDestination());

        // Check generated 10 nodes: "1" .. "10"
        assertEquals(10, request.getNodes().size());
        for (int i = 1; i <= 10; i++) {
            assertEquals(String.valueOf(i), request.getNodes().get(i - 1));
        }

        // Check 5 edges
        assertEquals(5, request.getEdges().size());
        assertArrayEquals(new Object[]{"1", "2", 10}, request.getEdges().get(0));
        assertArrayEquals(new Object[]{"2", "3", 5}, request.getEdges().get(1));
        assertArrayEquals(new Object[]{"3", "4", 8}, request.getEdges().get(2));
        assertArrayEquals(new Object[]{"4", "5", 12}, request.getEdges().get(3));
        assertArrayEquals(new Object[]{"5", "10", 3}, request.getEdges().get(4));
    }

    @Test
    @DisplayName("Equal source and destination allowed in Console mode")
    void testEqualSourceAndDestinationAllowed() {
        String raw = """
                10 1
                1 2 5
                """;
        GraphRequest request = parser.parse(raw, "Dijkstra", "Undirected", "5", "5");
        assertEquals("5", request.getSource());
        assertEquals("5", request.getDestination());
    }

    @Test
    @DisplayName("Header arity and non-integer errors")
    void testHeaderErrors() {
        // Arity != 2
        var res1 = parser.diagnose("10", "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(res1.hasErrors());
        assertTrue(res1.diagnostics().stream().anyMatch(d -> d.title().contains("header")));

        var res2 = parser.diagnose("10 5 3", "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(res2.hasErrors());

        // Non integers
        var res3 = parser.diagnose("abc 5", "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(res3.hasErrors());
        assertTrue(res3.diagnostics().stream().anyMatch(d -> d.title().contains("Số đỉnh n không phải số nguyên")));

        var res4 = parser.diagnose("10 xyz", "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(res4.hasErrors());
        assertTrue(res4.diagnostics().stream().anyMatch(d -> d.title().contains("Số cạnh m không phải số nguyên")));
    }

    @Test
    @DisplayName("Header nonpositive n and negative m rejected")
    void testHeaderNonpositiveNAndNegativeM() {
        var res1 = parser.diagnose("0 5\n1 2 3", "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(res1.hasErrors());
        assertTrue(res1.diagnostics().stream().anyMatch(d -> d.title().contains("Số đỉnh n không dương")));

        var res2 = parser.diagnose("-4 5\n1 2 3", "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(res2.hasErrors());

        var res3 = parser.diagnose("10 -1", "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(res3.hasErrors());
        assertTrue(res3.diagnostics().stream().anyMatch(d -> d.title().contains("Số cạnh m âm")));
    }

    @Test
    @DisplayName("Header defensive size caps prevent OOM")
    void testDefensiveSizeCaps() {
        var res1 = parser.diagnose("100000 5", "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(res1.hasErrors());
        assertTrue(res1.diagnostics().stream().anyMatch(d -> d.title().contains("Số đỉnh n vượt giới hạn")));

        var res2 = parser.diagnose("10 100000", "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(res2.hasErrors());
        assertTrue(res2.diagnostics().stream().anyMatch(d -> d.title().contains("Số cạnh m vượt giới hạn")));
    }

    @Test
    @DisplayName("Impossible edge count for Undirected vs Directed")
    void testImpossibleEdgeCount() {
        // n=4, undirected max = 4*3/2 = 6 edges
        var resUndirected = parser.diagnose("4 7", "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(resUndirected.hasErrors());
        assertTrue(resUndirected.diagnostics().stream().anyMatch(d -> d.title().contains("bất khả thi")));

        // n=4, directed max = 4*3 = 12 edges, so m=7 is valid in Directed!
        var resDirected = parser.diagnose("4 7", "Dijkstra", "Directed", "1", "2", -1, false);
        assertFalse(resDirected.diagnostics().stream().anyMatch(d -> d.title().contains("bất khả thi")));

        // n=4, directed m=13 is impossible
        var resDirectedTooBig = parser.diagnose("4 13", "Dijkstra", "Directed", "1", "2", -1, false);
        assertTrue(resDirectedTooBig.hasErrors());
        assertTrue(resDirectedTooBig.diagnostics().stream().anyMatch(d -> d.title().contains("bất khả thi")));
    }

    @Test
    @DisplayName("Edge line arity and out-of-range endpoints")
    void testEdgeLineErrors() {
        String raw = """
                10 3
                1 2
                0 3 5
                2 11 8
                """;
        var res = parser.diagnose(raw, "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(res.hasErrors());
        // line 2: arity error
        assertTrue(res.diagnostics().stream().anyMatch(d -> d.lineNumber() == 2 && d.title().contains("Cú pháp")));
        // line 3: u=0 out of range
        assertTrue(res.diagnostics().stream().anyMatch(d -> d.lineNumber() == 3 && d.title().contains("ngoài phạm vi")));
        // line 4: v=11 out of range
        assertTrue(res.diagnostics().stream().anyMatch(d -> d.lineNumber() == 4 && d.title().contains("ngoài phạm vi")));
    }

    @Test
    @DisplayName("Self loops u=v strictly rejected")
    void testSelfLoopStrictlyRejected() {
        String raw = """
                10 1
                3 3 5
                """;
        var res = parser.diagnose(raw, "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(res.hasErrors());
        assertTrue(res.diagnostics().stream().anyMatch(d -> d.title().contains("Cạnh khuyên")));
    }

    @Test
    @DisplayName("Weights: reject floats, scientific, zero, negatives, and > 2147483647; accept valid max int")
    void testWeightValidationRules() {
        String rawFloats = "10 1\n1 2 2.0";
        assertTrue(parser.diagnose(rawFloats, "Dijkstra", "Undirected", "1", "2", -1, false).hasErrors());

        String rawScientific = "10 1\n1 2 1e3";
        assertTrue(parser.diagnose(rawScientific, "Dijkstra", "Undirected", "1", "2", -1, false).hasErrors());

        String rawZero = "10 1\n1 2 0";
        var resZero = parser.diagnose(rawZero, "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(resZero.hasErrors());
        assertTrue(resZero.diagnostics().stream().anyMatch(d -> d.title().contains("Trọng số phải dương")));

        String rawNeg = "10 1\n1 2 -5";
        var resNeg = parser.diagnose(rawNeg, "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(resNeg.hasErrors());
        assertTrue(resNeg.diagnostics().stream().anyMatch(d -> d.title().contains("Trọng số không được âm")));

        String rawOverflow = "10 1\n1 2 3000000000";
        var resOverflow = parser.diagnose(rawOverflow, "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(resOverflow.hasErrors());
        assertTrue(resOverflow.diagnostics().stream().anyMatch(d -> d.title().contains("32-bit")));

        // Valid max int: 2147483647
        String rawMaxInt = "10 1\n1 2 2147483647";
        var resMaxInt = parser.diagnose(rawMaxInt, "Dijkstra", "Undirected", "1", "2", -1, false);
        assertFalse(resMaxInt.hasErrors());
        assertEquals(Integer.MAX_VALUE, resMaxInt.request().getEdges().get(0)[2]);
    }

    @Test
    @DisplayName("Duplicate edge detection: Undirected rejects reversed duplicate; Directed allows reversed duplicate")
    void testDuplicateEdgeDetection() {
        // Undirected: 1 2 and 2 1 are duplicates
        String rawUndirected = """
                10 2
                1 2 5
                2 1 10
                """;
        var resUndirected = parser.diagnose(rawUndirected, "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(resUndirected.hasErrors());
        var dupDiag = resUndirected.diagnostics().stream()
                .filter(d -> d.title().contains("Cạnh trùng lặp"))
                .findFirst().orElse(null);
        assertNotNull(dupDiag);
        assertEquals(3, dupDiag.lineNumber());
        assertEquals(2, dupDiag.relatedLineNumber());

        // Directed: 1 2 and 2 1 are allowed (two distinct directed edges)
        String rawDirected = """
                10 2
                1 2 5
                2 1 10
                """;
        var resDirected = parser.diagnose(rawDirected, "Dijkstra", "Directed", "1", "2", -1, false);
        assertFalse(resDirected.hasErrors(), "Reversed edge is allowed in Directed mode");

        // Directed: exact duplicate 1 2 and 1 2 is rejected
        String rawDirectedDup = """
                10 2
                1 2 5
                1 2 10
                """;
        var resDirectedDup = parser.diagnose(rawDirectedDup, "Dijkstra", "Directed", "1", "2", -1, false);
        assertTrue(resDirectedDup.hasErrors());
    }

    @Test
    @DisplayName("Insufficient and excess edge rows detection")
    void testEdgeRowCounts() {
        // Declared 3, gave 2 -> Insufficient
        String rawInsufficient = """
                10 3
                1 2 5
                2 3 7
                """;
        var resIns = parser.diagnose(rawInsufficient, "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(resIns.hasErrors());
        assertTrue(resIns.diagnostics().stream().anyMatch(d -> d.title().contains("Thiếu dữ liệu cạnh")));
        assertEquals(3, resIns.declaredEdges());
        assertEquals(2, resIns.enteredEdges());

        // Declared 2, gave 3 -> Excess
        String rawExcess = """
                10 2
                1 2 5
                2 3 7
                3 4 9
                """;
        var resExcess = parser.diagnose(rawExcess, "Dijkstra", "Undirected", "1", "2", -1, false);
        assertTrue(resExcess.hasErrors());
        assertTrue(resExcess.diagnostics().stream().anyMatch(d -> d.title().contains("Dòng cạnh thừa")));
    }

    @Test
    @DisplayName("Sidebar source and destination validation and canonicalization")
    void testSidebarEndpoints() {
        String raw = "10 1\n1 2 5";

        // Source = 0 (out of range)
        var res1 = parser.diagnose(raw, "Dijkstra", "Undirected", "0", "2", -1, false);
        assertTrue(res1.hasErrors());
        assertTrue(res1.diagnostics().stream().anyMatch(d -> "source".equals(d.fieldTarget())));

        // Destination = 11 (out of range)
        var res2 = parser.diagnose(raw, "Dijkstra", "Undirected", "1", "11", -1, false);
        assertTrue(res2.hasErrors());
        assertTrue(res2.diagnostics().stream().anyMatch(d -> "destination".equals(d.fieldTarget())));

        // Non integer source
        var res3 = parser.diagnose(raw, "Dijkstra", "Undirected", "abc", "2", -1, false);
        assertTrue(res3.hasErrors());
        assertTrue(res3.diagnostics().stream().anyMatch(d -> "source".equals(d.fieldTarget())));

        // Leading zeros canonicalization (e.g. "001" and "010" canonicalize to "1" and "10")
        var res4 = parser.diagnose(raw, "Dijkstra", "Undirected", "001", "010", -1, false);
        assertFalse(res4.hasErrors());
        assertNotNull(res4.request());
        assertEquals("1", res4.request().getSource());
        assertEquals("10", res4.request().getDestination());
    }

    @Test
    @DisplayName("Exact token spans: bad weight and endpoints pinpoint exact token character offsets")
    void testExactTokenSpans() {
        String raw = "  10   2\n   1   99   abc\n";
        var res = parser.diagnose(raw, "Dijkstra", "Undirected", "1", "10", -1, false);
        assertTrue(res.hasErrors());

        // Line 2 has endpoint 99 (start=16, end=18 in raw) and weight abc (start=21, end=24)
        var diagEndpoint = res.diagnostics().stream()
                .filter(d -> d.title().contains("ngoài phạm vi"))
                .findFirst().orElse(null);
        assertNotNull(diagEndpoint);
        assertEquals("99", raw.substring(diagEndpoint.startChar(), diagEndpoint.endChar()));

        var diagWeight = res.diagnostics().stream()
                .filter(d -> d.title().contains("Trọng số không hợp lệ"))
                .findFirst().orElse(null);
        assertNotNull(diagWeight);
        assertEquals("abc", raw.substring(diagWeight.startChar(), diagWeight.endChar()));
    }

    @Test
    @DisplayName("Missing-edge error points specifically to header m token and is suppressed during live typing")
    void testMissingEdgeHeaderTokenSpanAndSuppression() {
        String raw = "10 5\n1 2 4\n";
        // Explicit validation: missing edges reported, pointing to '5' in "10 5"
        var resExplicit = parser.diagnose(raw, "Dijkstra", "Undirected", "1", "10", -1, false);
        assertTrue(resExplicit.hasErrors());
        var missingDiag = resExplicit.diagnostics().stream()
                .filter(d -> d.title().contains("Thiếu dữ liệu cạnh"))
                .findFirst().orElse(null);
        assertNotNull(missingDiag);
        assertEquals("5", raw.substring(missingDiag.startChar(), missingDiag.endChar()));

        // Live typing with incomplete line: missing-edge red error is suppressed
        String rawTyping = "10 5\n1 2 4\n2 3";
        var resTyping = parser.diagnose(rawTyping, "Dijkstra", "Undirected", "1", "10", 3, true);
        assertFalse(resTyping.diagnostics().stream().anyMatch(d -> d.title().contains("Thiếu dữ liệu cạnh")));
    }

    @Test
    @DisplayName("Incomplete current caret line is treated as INCOMPLETE during live debounced check")
    void testIncompleteCaretLine() {
        String raw = """
                10 2
                1 2 5
                2 3
                """;
        // Caret is on line 3 (line index 3), lenientIncomplete = true
        var resLive = parser.diagnose(raw, "Dijkstra", "Undirected", "1", "2", 3, true);
        assertFalse(resLive.diagnostics().stream().anyMatch(d -> d.severity() == ConsoleDiagnostic.Severity.ERROR && d.lineNumber() == 3));
        assertTrue(resLive.diagnostics().stream().anyMatch(d -> d.severity() == ConsoleDiagnostic.Severity.INCOMPLETE && d.lineNumber() == 3));

        // When leaving line or explicit validation (lenientIncomplete = false)
        var resStrict = parser.diagnose(raw, "Dijkstra", "Undirected", "1", "2", 3, false);
        assertTrue(resStrict.diagnostics().stream().anyMatch(d -> d.severity() == ConsoleDiagnostic.Severity.ERROR && d.lineNumber() == 3));
    }

    @Test
    @DisplayName("Serializers roundtrip: valid Console converts to JSON, Plaintext, XML and re-parses cleanly")
    void testOneWaySerializersRoundtrip() {
        String raw = """
                10 3
                1 2 5
                2 3 7
                3 10 12
                """;
        GraphRequest request = parser.parse(raw, "Dijkstra", "Undirected", "1", "10");
        assertNotNull(request);

        // 1. JSON
        String json = GraphConsoleSerializers.toJson(request);
        GraphRequest jsonParsed = generalParser.parse(json, "JSON", "Dijkstra", "Undirected", "1", "10");
        assertEquals(request.getNodes(), jsonParsed.getNodes());
        assertEquals(request.getEdges().size(), jsonParsed.getEdges().size());
        assertEquals("1", jsonParsed.getSource());
        assertEquals("10", jsonParsed.getDestination());

        // 2. Plaintext
        String plaintext = GraphConsoleSerializers.toPlaintext(request);
        assertTrue(plaintext.startsWith("nodes: 1 2 3 4 5 6 7 8 9 10"));
        GraphRequest ptParsed = generalParser.parse(plaintext, "Plaintext", "Dijkstra", "Undirected", "1", "10");
        assertEquals(request.getNodes(), ptParsed.getNodes());
        assertEquals(request.getEdges().size(), ptParsed.getEdges().size());

        // 3. XML
        String xml = GraphConsoleSerializers.toXml(request);
        assertTrue(xml.contains("<graph>"));
        GraphRequest xmlParsed = generalParser.parse(xml, "XML", "Dijkstra", "Undirected", "1", "10");
        assertEquals(request.getNodes(), xmlParsed.getNodes());
        assertEquals(request.getEdges().size(), xmlParsed.getEdges().size());

        // 4. GraphInputParser with format="Console"
        GraphRequest directConsole = generalParser.parse(raw, "Console", "Dijkstra", "Undirected", "1", "10");
        assertEquals(request.getNodes(), directConsole.getNodes());
        assertEquals(request.getEdges().size(), directConsole.getEdges().size());
    }
}
