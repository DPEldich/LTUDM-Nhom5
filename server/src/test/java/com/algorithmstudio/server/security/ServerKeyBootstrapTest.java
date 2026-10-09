package com.algorithmstudio.server.security;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ServerKeyBootstrapTest {

    @Test
    @DisplayName("ServerKeyBootstrap creates PKCS12 keystore safely and operates idempotently without overwriting")
    void testBootstrapKeystoreIdempotent(@TempDir Path tempDir) throws Exception {
        Path keystorePath = tempDir.resolve("server_keystore.p12");
        Path passwordPath = tempDir.resolve("keystore_password.txt");
        String alias = "algovisual_server";

        // First run: generation
        String pin1 = ServerKeyBootstrap.bootstrapKeyStore(
                keystorePath, passwordPath, alias, CryptoConstants.RSA_KEY_SIZE_BITS);

        assertNotNull(pin1);
        assertEquals(64, pin1.length());
        assertTrue(Files.exists(keystorePath));
        assertTrue(Files.exists(passwordPath));

        String savedPassword1 = Files.readString(passwordPath).trim();
        assertFalse(savedPassword1.isEmpty());

        // Second run: idempotent validation without re-generating or overwriting
        String pin2 = ServerKeyBootstrap.bootstrapKeyStore(
                keystorePath, passwordPath, alias, CryptoConstants.RSA_KEY_SIZE_BITS);

        assertEquals(pin1, pin2);
        String savedPassword2 = Files.readString(passwordPath).trim();
        assertEquals(savedPassword1, savedPassword2, "Password must not be changed on subsequent runs");
    }

    @Test
    @DisplayName("syncLocalConfigsIfAbsent generates local config only when absent and never overwrites")
    void testSyncLocalConfigsIfAbsent(@TempDir Path tempDir) throws Exception {
        Path configDir = tempDir.resolve("config");
        Files.createDirectories(configDir);

        Path clientExample = configDir.resolve("client.properties.example");
        Path serverExample = configDir.resolve("server.properties.example");

        Files.writeString(clientExample, "server.public_key_pin=REPLACE_WITH_SERVER_PUBLIC_KEY_SHA256_HEX_PIN_64_CHARS\nserver.port=5050");
        Files.writeString(serverExample, "server.port=5050\nsecurity.keystore_path=keys/server_keystore.p12");

        String pin = "11223344556677889900aabbccddeeff11223344556677889900aabbccddeeff";

        // First run: files do not exist -> creates them
        ServerKeyBootstrap.syncLocalConfigsIfAbsent(pin, configDir);

        Path clientProps = configDir.resolve("client.properties");
        Path serverProps = configDir.resolve("server.properties");

        assertTrue(Files.exists(clientProps));
        assertTrue(Files.exists(serverProps));

        String clientContent = Files.readString(clientProps);
        assertTrue(clientContent.contains("server.public_key_pin=" + pin));
        assertFalse(clientContent.contains("REPLACE_WITH_SERVER_PUBLIC_KEY_SHA256_HEX_PIN_64_CHARS"));

        // User edits client.properties
        Files.writeString(clientProps, "custom.user.setting=true");

        // Second run: must NOT overwrite existing file
        ServerKeyBootstrap.syncLocalConfigsIfAbsent("different_pin_9999", configDir);

        String reloadedClient = Files.readString(clientProps);
        assertEquals("custom.user.setting=true", reloadedClient);
    }

    @Test
    @DisplayName("Concurrent bootstrap execution safely results in valid keystore and all successful pins match retained key")
    void testConcurrentBootstrapExecutionSafe(@TempDir Path tempDir) throws Exception {
        Path keystorePath = tempDir.resolve("concurrent_keystore.p12");
        Path passwordPath = tempDir.resolve("concurrent_password.txt");
        String alias = "algovisual_server";

        int threads = 3;
        java.util.concurrent.ExecutorService exec = java.util.concurrent.Executors.newFixedThreadPool(threads);
        java.util.List<java.util.concurrent.Future<String>> futures = new java.util.ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(exec.submit(() -> {
                try {
                    return ServerKeyBootstrap.bootstrapKeyStore(
                            keystorePath, passwordPath, alias, CryptoConstants.RSA_KEY_SIZE_BITS);
                } catch (Exception e) {
                    // Safe failure allowed during race
                    return null;
                }
            }));
        }

        exec.shutdown();
        assertTrue(exec.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS));

        // All racing successful threads must match the retained key's PIN
        String retainedPin = null;
        for (var f : futures) {
            String res = f.get();
            if (res != null) {
                if (retainedPin == null) {
                    retainedPin = res;
                } else {
                    assertEquals(retainedPin, res, "All successful racing threads must return the identical retained PIN");
                }
            }
        }
        assertNotNull(retainedPin, "At least one bootstrap thread must succeed");

        // The final keystore and password on disk must be valid and immediately readable
        assertTrue(Files.exists(keystorePath));
        assertTrue(Files.exists(passwordPath));

        char[] pass = Files.readString(passwordPath).trim().toCharArray();
        ServerKeyManager manager = ServerKeyManager.loadFromKeystore(keystorePath, pass, alias, pass);
        assertEquals(retainedPin, manager.getPublicKeyPin());
    }

    @Test
    @DisplayName("publishFileNoOverwrite preserves preexisting target bytes unchanged and returns false")
    void testPublishFileNoOverwritePreservesPreexistingTarget(@TempDir Path tempDir) throws Exception {
        Path target = tempDir.resolve("target.p12");
        byte[] sentinelBytes = "sentinel-preexisting-content-bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(target, sentinelBytes);

        Path tempFile = tempDir.resolve("temp.p12");
        byte[] tempBytes = "new-content-bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(tempFile, tempBytes);

        // Attempt publication over existing target
        boolean published = ServerKeyBootstrap.publishFileNoOverwrite(target, tempFile);
        assertFalse(published, "Must return false when target already exists");

        // Preexisting target bytes must remain 100% unchanged
        assertArrayEquals(sentinelBytes, Files.readAllBytes(target));

        // Temp file is untouched by the helper (caller is responsible for deleting temp)
        assertTrue(Files.exists(tempFile));
        Files.delete(tempFile);
    }

    @Test
    @DisplayName("publishFileNoOverwrite creates complete link immediately readable")
    void testPublishFileNoOverwriteCreatesCompleteLink(@TempDir Path tempDir) throws Exception {
        Path target = tempDir.resolve("new_target.p12");
        Path tempFile = tempDir.resolve("temp.p12");
        byte[] tempBytes = "valid-keystore-data-mock".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(tempFile, tempBytes);

        boolean published = ServerKeyBootstrap.publishFileNoOverwrite(target, tempFile);
        assertTrue(published, "Must return true on successful new publication");
        assertTrue(Files.exists(target));
        assertArrayEquals(tempBytes, Files.readAllBytes(target), "Target must be immediately complete");

        // Deleting temp does not affect target
        Files.delete(tempFile);
        assertTrue(Files.exists(target));
        assertArrayEquals(tempBytes, Files.readAllBytes(target));
    }

    @Test
    @DisplayName("bootstrapKeyStore fails safely and preserves preexisting target sentinel file")
    void testBootstrapPreservesPreexistingCorruptTarget(@TempDir Path tempDir) throws Exception {
        Path target = tempDir.resolve("server.p12");
        byte[] sentinel = "corrupted-or-sentinel-data".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(target, sentinel);

        Path passPath = tempDir.resolve("password.txt");
        assertThrows(Exception.class, () ->
                ServerKeyBootstrap.bootstrapKeyStore(target, passPath, "algovisual_server", CryptoConstants.RSA_KEY_SIZE_BITS));

        // Target must still exist and be completely intact
        assertTrue(Files.exists(target));
        assertArrayEquals(sentinel, Files.readAllBytes(target), "Sentinel bytes must never be altered or deleted");
    }

    @Test
    @DisplayName("applyRestrictedPermissions runs safely on files and directories")
    void testApplyRestrictedPermissions(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("secret.txt");
        Files.writeString(file, "confidential");
        assertDoesNotThrow(() -> ServerKeyBootstrap.applyRestrictedPermissions(file));
        assertDoesNotThrow(() -> ServerKeyBootstrap.applyRestrictedPermissions(tempDir));
    }
}
