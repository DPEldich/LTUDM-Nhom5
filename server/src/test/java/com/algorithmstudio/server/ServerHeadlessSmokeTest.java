package com.algorithmstudio.server;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ServerHeadlessSmokeTest {

    @Test
    @DisplayName("Server entrypoint executes headlessly without error")
    void testServerStartsHeadless() {
        assertDoesNotThrow(() -> ServerApp.main(new String[]{"--smoke-test"}));
        assertTrue(ServerApp.isHeadless(), "Server runtime should support headless execution");
    }

    @Test
    @DisplayName("Server production environment does not contain JavaFX classes")
    void testServerDoesNotDependOnJavaFx() {
        boolean hasPlatform = false;
        try {
            Class.forName("javafx.application.Platform");
            hasPlatform = true;
        } catch (ClassNotFoundException ignored) {
            // Expected: JavaFX not on server classpath
        }
        assertFalse(hasPlatform, "Server must not have JavaFX on its classpath");
    }
}
