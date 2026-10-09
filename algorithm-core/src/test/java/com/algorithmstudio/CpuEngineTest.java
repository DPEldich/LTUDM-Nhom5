package com.algorithmstudio;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.service.cpu.CpuSchedulingEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class CpuEngineTest {

    @Test
    @DisplayName("FCFS schedules 4 processes deterministically and allows arrival = 0")
    void testFcfsScheduleWithArrivalZero() throws Exception {
        CpuSchedulingEngine engine = new CpuSchedulingEngine();
        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 8, 2),
                new ProcessTask("P2", 1, 4, 1),
                new ProcessTask("P3", 2, 2, 4),
                new ProcessTask("P4", 3, 1, 3)
        );
        CpuRequest req = new CpuRequest("FCFS", 3, "Lower number = higher priority", tasks);
        CpuResponse res = engine.schedule(req);

        assertEquals(4, res.getSegments().size());
        assertEquals("P1", res.getSegments().get(0).getName());
        assertEquals(0, res.getSegments().get(0).getStart());
        assertEquals(8, res.getSegments().get(0).getEnd());
        assertEquals(15, res.getMakespan());
    }

    @Test
    @DisplayName("CpuSrtfMlfqValidationRunner suite passes")
    void testSrtfMlfqRunnerSuite() {
        assertDoesNotThrow(() -> CpuSrtfMlfqValidationRunner.main(new String[0]));
    }
}
