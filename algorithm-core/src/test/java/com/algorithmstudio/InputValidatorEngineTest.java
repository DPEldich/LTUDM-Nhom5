package com.algorithmstudio;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.service.input.CpuInputValidator;
import com.algorithmstudio.service.input.GraphInputValidator;
import com.algorithmstudio.service.input.InputDiagnostic;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class InputValidatorEngineTest {

    @Test
    @DisplayName("GraphInputValidator flags graph with fewer than 10 vertices")
    void testGraphValidatorLessThan10Vertices() {
        GraphInputValidator validator = new GraphInputValidator();
        GraphRequest req = new GraphRequest("Dijkstra", "Undirected", "A", "B",
                List.of("A", "B"),
                List.<Object[]>of(new Object[]{"A", "B", 1}));
        List<InputDiagnostic> diagnostics = validator.validate(req);
        assertTrue(diagnostics.stream().anyMatch(d -> d.severity() == InputDiagnostic.Severity.ERROR && d.title().contains("Thiếu đỉnh")));
    }

    @Test
    @DisplayName("CpuInputValidator accepts arrival = 0 and rejects negative arrival")
    void testCpuValidatorArrivalRules() {
        CpuInputValidator validator = new CpuInputValidator();

        // Valid with arrival = 0
        CpuRequest validReq = new CpuRequest("FCFS", 3, "Lower number = higher priority", List.of(
                new ProcessTask("P1", 0, 4, 1),
                new ProcessTask("P2", 1, 3, 2),
                new ProcessTask("P3", 2, 2, 3),
                new ProcessTask("P4", 3, 1, 4)
        ));
        List<InputDiagnostic> validDiags = validator.validate(validReq);
        assertTrue(validDiags.isEmpty(), "Arrival = 0 must be valid");

        // Invalid with negative arrival
        CpuRequest invalidReq = new CpuRequest("FCFS", 3, "Lower number = higher priority", List.of(
                new ProcessTask("P1", -1, 4, 1),
                new ProcessTask("P2", 1, 3, 2),
                new ProcessTask("P3", 2, 2, 3),
                new ProcessTask("P4", 3, 1, 4)
        ));
        List<InputDiagnostic> invalidDiags = validator.validate(invalidReq);
        assertTrue(invalidDiags.stream().anyMatch(d -> d.severity() == InputDiagnostic.Severity.ERROR && d.title().contains("Arrival không hợp lệ")));
    }
}
