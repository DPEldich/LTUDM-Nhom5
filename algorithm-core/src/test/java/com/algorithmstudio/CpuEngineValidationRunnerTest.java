package com.algorithmstudio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

public class CpuEngineValidationRunnerTest {

    @Test
    @DisplayName("CpuEngineValidationRunner full validation suite passes including fixed graph fixture")
    void testCpuEngineValidationRunnerPasses() {
        assertDoesNotThrow(() -> CpuEngineValidationRunner.main(new String[0]));
    }
}
