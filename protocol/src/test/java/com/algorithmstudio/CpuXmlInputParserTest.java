package com.algorithmstudio;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.service.input.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CpuXmlInputParserTest {
    private final CpuInputParser parser = new CpuInputParser();
    private static final String XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <cpu><processes>
              <process name="P2" arrival="1" burst="4" priority="2" />
              <process name="P1" arrival="0" burst="8" priority="3" />
              <process name="Tiến trình &amp; 3" arrival="2" burst="5" priority="1" />
              <process name="P4" arrival="3" burst="2" priority="4" />
            </processes></cpu>
            """;

    private CpuRequest parse(String xml, String algorithm) {
        return parser.parse(xml, "XML", algorithm, "3", "Lower number = higher priority", "1", "3", "5", "10");
    }

    @Test
    void readsXmlForAllAlgorithmsAndPreservesOrderAndParameters() {
        for (String algorithm : List.of("FCFS", "SJF", "SRTF", "Priority", "RR", "MLFQ")) {
            var request = parse(XML, algorithm);
            assertEquals(4, request.getProcesses().size());
            var first = request.getProcesses().get(0);
            assertEquals("P2", first.getName());
            assertEquals(1, first.getArrival());
            assertEquals(4, first.getBurst());
            assertEquals(2, first.getPriority());
            assertEquals("Tiến trình & 3", request.getProcesses().get(2).getName());
            assertEquals(algorithm, request.getAlgorithm());
            assertEquals(3, request.getQuantum());
            assertEquals(1, request.getMlfqQ0());
            assertEquals(3, request.getMlfqQ1());
            assertEquals(5, request.getMlfqQ2());
            assertEquals(10, request.getMlfqBoost());
            String json = parser.canonical(request);
            assertEquals(json, parser.canonical(parser.parse(json, "JSON", algorithm, "3", request.getPriorityMode())));
        }
    }

    @Test
    void missingPriorityDefaultsExceptForPriorityAlgorithm() {
        String xml = XML.replace(" priority=\"2\"", "");
        for (String algorithm : List.of("FCFS", "SJF", "SRTF", "RR", "MLFQ")) {
            assertEquals(1, parse(xml, algorithm).getProcesses().get(0).getPriority());
        }
        assertThrows(InputValidationException.class, () -> parse(xml, "Priority"));
    }

    @Test
    void rejectsMissingFieldsAndInvalidIntegers() {
        for (String attribute : List.of("name=\"P2\"", "arrival=\"1\"", "burst=\"4\"")) {
            assertThrows(InputValidationException.class, () -> parse(XML.replace(attribute, ""), "FCFS"));
        }
        for (String value : List.of("1.5", "2147483648", "abc", "")) {
            for (String attribute : List.of("arrival=\"1\"", "burst=\"4\"", "priority=\"2\"")) {
                String replacement = attribute.substring(0, attribute.indexOf('=') + 1) + "\"" + value + "\"";
                assertThrows(InputValidationException.class, () -> parse(XML.replace(attribute, replacement), "FCFS"));
            }
        }
    }

    @Test
    void rejectsWrongRootMalformedXmlAndExternalEntities() {
        assertThrows(InputValidationException.class, () -> parse("<graph />", "FCFS"));
        assertThrows(IllegalArgumentException.class, () -> parse("<cpu><processes></cpu>", "FCFS"));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                <!DOCTYPE cpu [<!ENTITY x SYSTEM "file:///C:/Windows/win.ini">]>
                <cpu><process name="&x;" arrival="0" burst="1" /></cpu>
                """, "FCFS"));
    }
}
