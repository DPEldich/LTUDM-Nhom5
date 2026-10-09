package com.algorithmstudio;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.*;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.service.graph.*;
import com.algorithmstudio.service.input.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ProtocolModelTest {

    @Test
    @DisplayName("GraphRequest and GraphResponse retain wire fields and solveResult")
    void testGraphModels() {
        GraphRequest req = new GraphRequest("Dijkstra", "Undirected", "A", "L",
                List.of("A", "B", "L"),
                List.of(new Object[]{"A", "B", 2}, new Object[]{"B", "L", 3}));
        assertEquals("Dijkstra", req.getAlgorithm());
        assertEquals("Undirected", req.getMode());
        assertEquals("A", req.getSource());
        assertEquals("L", req.getDestination());
        assertEquals(3, req.getNodes().size());
        assertEquals(2, req.getEdges().size());

        GraphSolveResult solveResult = new GraphSolveResult(
                GraphSolveStatus.FOUND,
                "Dijkstra",
                "Undirected",
                "A",
                "L",
                List.of("A", "B", "L"),
                List.of(new GraphEdge(0, "A", "B", 2), new GraphEdge(1, "B", "L", 3)),
                List.of("A", "B", "L"),
                List.of(0, 1),
                5L,
                1L,
                "OK"
        );
        GraphResponse resp = GraphResponse.fromSolveResult(solveResult);
        assertNotNull(resp);
        assertEquals(5, resp.getTotalCost());
        assertEquals(List.of("A", "B", "L"), resp.getPath());
        assertEquals(List.of(0, 1), resp.getPathEdgeIds());
        assertEquals(solveResult, resp.getSolveResult());
    }

    @Test
    @DisplayName("CpuRequest and CpuResponse retain process tasks and metrics")
    void testCpuModels() {
        ProcessTask p1 = new ProcessTask("P1", 0, 5, 1);
        ProcessTask p2 = new ProcessTask("P2", 2, 3, 2);
        CpuRequest req = new CpuRequest("FCFS", 3, "Lower number = higher priority", List.of(p1, p2));
        assertEquals("FCFS", req.getAlgorithm());
        assertEquals(2, req.getProcesses().size());
        assertEquals(0, req.getProcesses().get(0).getArrival());

        GanttSegment seg = new GanttSegment("P1", 0, 5);
        ProcessMetric m = new ProcessMetric("P1", 0, 5, 1, 5, 0, 0, 5, 0);
        CpuResponse resp = new CpuResponse("FCFS", 3, List.of(seg), List.of(m), 0.0, 5.0, 0.4, 5);
        assertEquals(1, resp.getSegments().size());
        assertEquals(1, resp.getMetrics().size());
        assertEquals(5, resp.getMakespan());
    }

    @Test
    @DisplayName("User profile model formatting and initials")
    void testUserModel() {
        User user = new User("nhan", "secret", "Phan Thanh Nhan", "Nam", "2002-05-15");
        assertEquals("nhan", user.getUsername());
        assertEquals("PN", user.getInitials());
        assertEquals("15/05/2002", user.getFormattedDob());
    }

    @Test
    @DisplayName("Unavailable transport implementations fail clearly with IllegalStateException")
    void testUnavailableTransports() {
        AlgorithmClient client = new UnavailableAlgorithmClient();
        assertThrows(IllegalStateException.class, () -> client.solveShortestPath(new GraphRequest()));
        assertThrows(IllegalStateException.class, () -> client.scheduleCpu(new CpuRequest()));

        CpuComparisonService compService = new UnavailableCpuComparisonService();
        assertThrows(IllegalStateException.class, () -> compService.compare(null, () -> false));

        GraphValidationService gVal = new UnavailableGraphValidationService();
        assertThrows(IllegalStateException.class, () -> gVal.validate(new GraphRequest()));

        CpuValidationService cVal = new UnavailableCpuValidationService();
        assertThrows(IllegalStateException.class, () -> cVal.validate(new CpuRequest()));
    }
}
