package com.algorithmstudio.util;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.service.input.CpuInputParser;
import com.algorithmstudio.service.input.GraphInputParser;
import com.algorithmstudio.service.input.InputSupport;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class DatasetExportHelperTest {

    private final GraphInputParser graphParser = new GraphInputParser();
    private final CpuInputParser cpuParser = new CpuInputParser();

    private static DatasetDetailDto detail(String type, String title, String canonicalData, Map<String, Object> metadata) {
        return new DatasetDetailDto(
                "ds-1",
                "owner-1",
                "alice",
                true,
                type,
                title,
                "desc",
                "PRIVATE",
                1,
                0L,
                "2026-01-01T00:00:00Z",
                "2026-01-01T00:00:00Z",
                0L,
                false,
                canonicalData,
                metadata
        );
    }

    @Test
    @DisplayName("Graph JSON and XML export preserve isolated nodes, edge precision, config metadata, and special characters")
    void graphJsonAndXmlRoundtripPreservesIsolatedNodesConfigAndSpecialChars() {
        String specialNode = "Đỉnh & <1> \"A\" 'B'";
        String isolatedNode = "Cô lập & <ISO>";
        String canonical = """
                {
                  "nodes": [
                    "Đỉnh & <1> \\"A\\" 'B'",
                    "N2",
                    "N3",
                    "Cô lập & <ISO>"
                  ],
                  "edges": [
                    ["Đỉnh & <1> \\"A\\" 'B'", "N2", 0],
                    ["N2", "Đỉnh & <1> \\"A\\" 'B'", 2147483647],
                    ["N2", "N3", 1e3]
                  ],
                  "source": "Đỉnh & <1> \\"A\\" 'B'",
                  "destination": "N3"
                }
                """;
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("algorithm", "A*");
        metadata.put("mode", "Directed");
        metadata.put("source", specialNode);
        metadata.put("destination", "N3");

        DatasetDetailDto dto = detail("GRAPH", "Graph Special", canonical, metadata);

        // 1. JSON export and reimport
        String exportedJson = DatasetExportHelper.exportDataset(dto, DatasetExportHelper.ExportFormat.JSON);
        JsonObject jsonObj = JsonParser.parseString(exportedJson).getAsJsonObject();
        assertEquals("A*", jsonObj.get("algorithm").getAsString());
        assertEquals("Directed", jsonObj.get("mode").getAsString());
        assertEquals(specialNode, jsonObj.get("source").getAsString());
        assertEquals("N3", jsonObj.get("destination").getAsString());
        assertFalse(exportedJson.contains("2147483647.0"), "Integer weights must not lose precision to float formatting");
        assertFalse(exportedJson.contains("1e3"), "Scientific integer notation must be normalized to plain exact integer");

        GraphRequest parsedFromJson = graphParser.parse(exportedJson, "JSON", "A*", "Directed", specialNode, "N3");
        assertEquals(List.of(specialNode, "N2", "N3", isolatedNode), parsedFromJson.getNodes());
        assertEquals(3, parsedFromJson.getEdges().size());
        assertArrayEquals(new Object[]{specialNode, "N2", 0}, parsedFromJson.getEdges().get(0));
        assertArrayEquals(new Object[]{"N2", specialNode, 2147483647}, parsedFromJson.getEdges().get(1));
        assertArrayEquals(new Object[]{"N2", "N3", 1000}, parsedFromJson.getEdges().get(2));

        // 2. XML export and reimport
        String exportedXml = DatasetExportHelper.exportDataset(dto, DatasetExportHelper.ExportFormat.XML);
        Document doc = InputSupport.xml(exportedXml);
        Element root = doc.getDocumentElement();
        assertEquals("graph", root.getTagName());
        assertEquals("A*", root.getAttribute("algorithm"));
        assertEquals("Directed", root.getAttribute("mode"));
        assertEquals(specialNode, root.getAttribute("source"));
        assertEquals("N3", root.getAttribute("destination"));

        GraphRequest parsedFromXml = graphParser.parse(exportedXml, "XML", "A*", "Directed", specialNode, "N3");
        assertEquals(List.of(specialNode, "N2", "N3", isolatedNode), parsedFromXml.getNodes());
        assertEquals(3, parsedFromXml.getEdges().size());
        assertArrayEquals(new Object[]{specialNode, "N2", 0}, parsedFromXml.getEdges().get(0));
        assertArrayEquals(new Object[]{"N2", specialNode, 2147483647}, parsedFromXml.getEdges().get(1));
        assertArrayEquals(new Object[]{"N2", "N3", 1000}, parsedFromXml.getEdges().get(2));
    }

    @Test
    @DisplayName("CPU JSON and XML export handle both object-wrapped and array canonical shapes and preserve order/fields/special chars")
    void cpuJsonAndXmlRoundtripHandlesBothCanonicalShapesAndPreservesOrderAndSpecialChars() {
        String specialProc = "Tiến trình & <1> \"X\" 'Y'";
        String wrappedCanonical = """
                {
                  "processes": [
                    {"name": "P3", "arrival": 5, "burst": 2147483647, "priority": -2},
                    {"name": "Tiến trình & <1> \\"X\\" 'Y'", "arrival": 0, "burst": 4, "priority": 0},
                    {"name": "P2", "arrival": 2, "burst": 7, "priority": 10},
                    {"name": "P4", "arrival": 1, "burst": 3}
                  ],
                  "algorithm": "MLFQ",
                  "mlfqQ0": 2
                }
                """;
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("algorithm", "MLFQ");
        metadata.put("quantum", 3.0); // Double integral value must format without .0
        metadata.put("priorityMode", "Higher number = higher priority");
        metadata.put("mlfqQ0", 2L);
        metadata.put("mlfqQ1", 4);
        metadata.put("mlfqQ2", 8);
        metadata.put("mlfqBoost", 20);

        DatasetDetailDto dto = detail("CPU", "CPU Wrapped", wrappedCanonical, metadata);

        // 1. JSON export must be top-level JSON array accepted by CpuInputParser
        String exportedJson = DatasetExportHelper.exportDataset(dto, DatasetExportHelper.ExportFormat.JSON);
        JsonElement parsedElem = JsonParser.parseString(exportedJson);
        assertTrue(parsedElem.isJsonArray(), "CPU JSON export must be a top-level array for CpuInputParser");
        JsonArray arr = parsedElem.getAsJsonArray();
        assertEquals(4, arr.size());
        assertFalse(arr.get(3).getAsJsonObject().has("priority"), "Absent priority must not become null");

        CpuRequest fromJson = cpuParser.parse(exportedJson, "JSON", "MLFQ", "3",
                "Higher number = higher priority", "2", "4", "8", "20");
        assertProcessListMatches(fromJson.getProcesses(), specialProc);

        // 2. XML export must escape arbitrary names, format exact ints, and roundtrip cleanly
        String exportedXml = DatasetExportHelper.exportDataset(dto, DatasetExportHelper.ExportFormat.XML);
        Document doc = InputSupport.xml(exportedXml);
        Element root = doc.getDocumentElement();
        assertEquals("cpu", root.getTagName());
        assertEquals("MLFQ", root.getAttribute("algorithm"));
        assertEquals("3", root.getAttribute("quantum"));
        assertEquals("Higher number = higher priority", root.getAttribute("priorityMode"));
        assertEquals("2", root.getAttribute("mlfqQ0"));
        assertEquals("4", root.getAttribute("mlfqQ1"));
        assertEquals("8", root.getAttribute("mlfqQ2"));
        assertEquals("20", root.getAttribute("mlfqBoost"));

        for (String alg : List.of("FCFS", "SJF", "SRTF", "RR", "MLFQ")) {
            CpuRequest fromXml = cpuParser.parse(exportedXml, "XML", alg, "3",
                    "Higher number = higher priority", "2", "4", "8", "20");
            assertProcessListMatches(fromXml.getProcesses(), specialProc);
        }

        // 3. Array canonical shape (from CpuController / seed SQL) also exports cleanly
        String arrayCanonical = """
                [
                  {"name":"P3","arrival":5,"burst":2147483647,"priority":-2},
                  {"name":"Tiến trình & <1> \\"X\\" 'Y'","arrival":0,"burst":4,"priority":0},
                  {"name":"P2","arrival":2,"burst":7,"priority":10},
                  {"name":"P4","arrival":1,"burst":3,"priority":1}
                ]
                """;
        DatasetDetailDto arrayDto = detail("CPU", "CPU Array", arrayCanonical, Map.of("algorithm", "Priority"));
        String xmlForPriority = DatasetExportHelper.exportDataset(arrayDto, DatasetExportHelper.ExportFormat.XML);
        CpuRequest priorityParsed = cpuParser.parse(xmlForPriority, "XML", "Priority", "3",
                "Lower number = higher priority", "2", "4", "8", "20");
        assertProcessListMatches(priorityParsed.getProcesses(), specialProc);
    }

    private static void assertProcessListMatches(List<ProcessTask> tasks, String specialProc) {
        assertEquals(4, tasks.size());
        assertEquals("P3", tasks.get(0).getName());
        assertEquals(5, tasks.get(0).getArrival());
        assertEquals(2147483647, tasks.get(0).getBurst());
        assertEquals(-2, tasks.get(0).getPriority());

        assertEquals(specialProc, tasks.get(1).getName());
        assertEquals(0, tasks.get(1).getArrival());
        assertEquals(4, tasks.get(1).getBurst());
        assertEquals(0, tasks.get(1).getPriority());

        assertEquals("P2", tasks.get(2).getName());
        assertEquals(2, tasks.get(2).getArrival());
        assertEquals(7, tasks.get(2).getBurst());
        assertEquals(10, tasks.get(2).getPriority());

        assertEquals("P4", tasks.get(3).getName());
        assertEquals(1, tasks.get(3).getArrival());
        assertEquals(3, tasks.get(3).getBurst());
        assertEquals(1, tasks.get(3).getPriority());
    }

    @Test
    @DisplayName("XML export preserves tab/newline in valid attributes and rejects illegal XML 1.0 control characters")
    void xmlEscapingHandlesWhitespaceAndRejectsIllegalControlChars() {
        String tabName = "Proc\tOne";
        String canonical = "[{\"name\":\"Proc\\tOne\",\"arrival\":0,\"burst\":5,\"priority\":1}]";
        String xml = DatasetExportHelper.exportDataset(detail("CPU", "Tab", canonical, Map.of()), DatasetExportHelper.ExportFormat.XML);
        assertTrue(xml.contains("&#x9;"), "Tab in XML attribute must be escaped to survive XML attribute normalization");
        CpuRequest parsed = cpuParser.parse(xml, "XML", "FCFS", "3", "Lower number = higher priority");
        assertEquals(tabName, parsed.getProcesses().get(0).getName());

        String illegalControlCanonical = "[{\"name\":\"Bad\\u0007Name\",\"arrival\":0,\"burst\":5,\"priority\":1}]";
        assertThrows(IllegalArgumentException.class, () ->
                DatasetExportHelper.exportDataset(detail("CPU", "Bad", illegalControlCanonical, Map.of()),
                        DatasetExportHelper.ExportFormat.XML));
    }

    @Test
    @DisplayName("Suggested filenames are Windows-safe for illegal characters, reserved names, extensions, and long titles")
    void suggestedFilenameSanitizationHandlesWindowsEdgeCases() {
        assertEquals("Đồ thị A_ Dijkstra_ test_.json",
                DatasetExportHelper.buildSuggestedFileName("Đồ thị A* / Dijkstra: test?", "GRAPH", DatasetExportHelper.ExportFormat.JSON));
        assertEquals("dataset_CON.xml",
                DatasetExportHelper.buildSuggestedFileName("CON", "GRAPH", DatasetExportHelper.ExportFormat.XML));
        assertEquals("dataset_nul.backup.json",
                DatasetExportHelper.buildSuggestedFileName("nul.backup...", "CPU", DatasetExportHelper.ExportFormat.JSON));
        assertEquals("dataset_com1.json",
                DatasetExportHelper.buildSuggestedFileName("com1  ", "CPU", DatasetExportHelper.ExportFormat.JSON));
        assertEquals("graph-dataset.json",
                DatasetExportHelper.buildSuggestedFileName("???***...", "GRAPH", DatasetExportHelper.ExportFormat.JSON));
        assertEquals("cpu-dataset.xml",
                DatasetExportHelper.buildSuggestedFileName("   ", "CPU", DatasetExportHelper.ExportFormat.XML));
        assertEquals("sample-graph.json",
                DatasetExportHelper.buildSuggestedFileName("sample-graph.JSON", "GRAPH", DatasetExportHelper.ExportFormat.JSON));
        assertEquals("sample-graph.xml",
                DatasetExportHelper.buildSuggestedFileName("sample-graph.xml", "GRAPH", DatasetExportHelper.ExportFormat.XML));

        String veryLong = "A".repeat(160);
        String longResult = DatasetExportHelper.buildSuggestedFileName(veryLong, "GRAPH", DatasetExportHelper.ExportFormat.JSON);
        assertTrue(longResult.endsWith(".json"));
        assertTrue(longResult.length() <= 105, "Long filenames should be bounded for Windows path limits");
    }

    @Test
    @DisplayName("Atomic UTF-8 write creates exact file, replaces cleanly, and leaves no temp files on failure")
    void atomicUtf8WriteIsConsistentAndCleansUpOnFailure(@TempDir Path tempDir) throws Exception {
        Path target = tempDir.resolve("đồ-thị-mẫu.json");
        String initial = "{\"nodes\":[\"Đỉnh 1\"],\"edges\":[]}";
        DatasetExportHelper.writeUtf8Atomically(target, initial);
        assertEquals(initial, InputSupport.readFile(target));
        assertEquals(initial, Files.readString(target, StandardCharsets.UTF_8));

        // Overwrite existing target cleanly
        String updated = "{\"nodes\":[\"Đỉnh 1\",\"Đỉnh 2\"],\"edges\":[[\"Đỉnh 1\",\"Đỉnh 2\",5]]}";
        DatasetExportHelper.writeUtf8Atomically(target, updated);
        assertEquals(updated, Files.readString(target, StandardCharsets.UTF_8));

        // Failure case 1: target is an existing directory
        Path dirTarget = tempDir.resolve("existing-dir");
        Files.createDirectory(dirTarget);
        assertThrows(IOException.class, () -> DatasetExportHelper.writeUtf8Atomically(dirTarget, updated));

        // Failure case 2: missing parent directory
        Path missingParent = tempDir.resolve("does-not-exist").resolve("file.xml");
        assertThrows(IOException.class, () -> DatasetExportHelper.writeUtf8Atomically(missingParent, updated));

        // Ensure no leftover .tmp files in tempDir
        try (Stream<Path> listing = Files.list(tempDir)) {
            List<String> tmpFiles = listing.map(p -> p.getFileName().toString())
                    .filter(name -> name.endsWith(".tmp"))
                    .toList();
            assertTrue(tmpFiles.isEmpty(), "No temporary files may remain after writes/failures: " + tmpFiles);
        }
    }
}
