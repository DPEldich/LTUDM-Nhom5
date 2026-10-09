package com.algorithmstudio;

import com.algorithmstudio.model.CpuComparisonResult;
import com.algorithmstudio.service.cpu.CpuComparisonSnapshot;
import com.algorithmstudio.service.cpu.DefaultCpuComparisonService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class CpuComparisonEngineTest {

    @Test
    @DisplayName("DefaultCpuComparisonService runs all 6 algorithms on snapshot")
    void testComparisonAllAlgorithms() throws Exception {
        String data = """
            [{"name":"P1","arrival":0,"burst":5,"priority":2},
             {"name":"P2","arrival":1,"burst":3,"priority":1},
             {"name":"P3","arrival":2,"burst":6,"priority":4},
             {"name":"P4","arrival":3,"burst":2,"priority":3},
             {"name":"P5","arrival":5,"burst":4,"priority":2},
             {"name":"P6","arrival":6,"burst":5,"priority":1}]
            """;
        CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.capture(data, "3", "Lower number = higher priority", "2", "4", "8", "20");
        DefaultCpuComparisonService service = new DefaultCpuComparisonService();
        CpuComparisonResult result = service.compare(snapshot);

        assertNotNull(result);
        assertEquals(6, result.getChartEntries().size());
        assertEquals(6, result.getRankedEntries().size());
    }

    @Test
    @DisplayName("CpuComparisonOwnerValidationRunner passes with independent hand calculations")
    void testOwnerComparisonRunnerPasses() {
        assertDoesNotThrow(() -> CpuComparisonOwnerValidationRunner.main(new String[0]));
    }
}
