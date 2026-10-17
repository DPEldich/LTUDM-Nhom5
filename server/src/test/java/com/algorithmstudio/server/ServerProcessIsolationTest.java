package com.algorithmstudio.server;

import com.algorithmstudio.protocol.transport.PingClientCli;
import com.algorithmstudio.server.security.ServerKeyBootstrap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.BindException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class ServerProcessIsolationTest {

    @TempDir
    Path tempDir;

    private static String getJavaExecutable() {
        String javaHome = System.getProperty("java.home");
        String exeName = System.getProperty("os.name").toLowerCase().contains("win") ? "java.exe" : "java";
        Path exePath = Paths.get(javaHome, "bin", exeName);
        if (Files.exists(exePath)) {
            return exePath.toAbsolutePath().toString();
        }
        return "java";
    }

    private static Path findRootDir() {
        Path current = Paths.get(".").toAbsolutePath().normalize();
        if (Files.exists(current.resolve("pom.xml")) && Files.isDirectory(current.resolve("protocol"))) {
            return current;
        }
        if (current.getParent() != null && Files.exists(current.getParent().resolve("pom.xml")) && Files.isDirectory(current.getParent().resolve("protocol"))) {
            return current.getParent();
        }
        return current;
    }

    private static String buildClasspath(Path rootDir) {
        List<String> entries = new ArrayList<>();
        entries.add(rootDir.resolve("server/target/classes").toAbsolutePath().toString());
        entries.add(rootDir.resolve("protocol/target/classes").toAbsolutePath().toString());
        entries.add(rootDir.resolve("algorithm-core/target/classes").toAbsolutePath().toString());

        // Add dependencies copied to server/target/dependency by maven-dependency-plugin
        Path depDir = rootDir.resolve("server/target/dependency");
        if (Files.isDirectory(depDir)) {
            try (var stream = Files.list(depDir)) {
                stream.filter(p -> p.toString().endsWith(".jar"))
                      .forEach(p -> entries.add(p.toAbsolutePath().toString()));
            } catch (IOException ignored) {}
        }

        // Add current JVM classpath provided by Maven Surefire build environment
        String systemClasspath = System.getProperty("java.class.path");
        if (systemClasspath != null && !systemClasspath.isBlank()) {
            entries.add(systemClasspath);
        }

        return String.join(File.pathSeparator, entries);
    }

    @Test
    @DisplayName("Separate JVM server startup with isolated fixture, real PING client across JVMs, and clean termination with port cleanup")
    void testSeparateJvmServerAndClientPing() throws Exception {
        Path rootDir = findRootDir();

        // 1. Generate OWN isolated temporary keystore/password fixture in @TempDir (never read user secrets or production keys)
        Path testKeystore = tempDir.resolve("test_server_keystore.p12");
        Path testPasswordFile = tempDir.resolve("test_server_keystore.password");
        String testAlias = "algovisual_test_server";

        String expectedPin = ServerKeyBootstrap.bootstrapKeyStore(testKeystore, testPasswordFile, testAlias, 3072);
        String generatedPassword = Files.readString(testPasswordFile).trim();

        // 2. Prepare temporary server config with ephemeral port 0 (no passwords on command line)
        Path testConfigFile = tempDir.resolve("server.properties");
        String configContent = String.join("\n",
                "server.host=127.0.0.1",
                "server.port=0",
                "server.max_connections=8",
                "server.compute_workers=2",
                "server.compute_queue_capacity=8",
                "security.keystore_path=" + testKeystore.toAbsolutePath().toString().replace("\\", "/"),
                "security.keystore_password=" + generatedPassword,
                "security.key_alias=" + testAlias,
                "security.key_password=" + generatedPassword
        );
        Files.writeString(testConfigFile, configContent);

        String javaBin = getJavaExecutable();
        String classpath = buildClasspath(rootDir);

        // 3. Launch Server in a separate JVM process
        ProcessBuilder serverPb = new ProcessBuilder(
                javaBin,
                "-Dfile.encoding=UTF-8",
                "-Djava.awt.headless=true",
                "-cp", classpath,
                "com.algorithmstudio.server.ServerApp",
                "--config", testConfigFile.toAbsolutePath().toString()
        );
        serverPb.directory(rootDir.toFile());
        serverPb.redirectErrorStream(true);
        Process serverProcess = serverPb.start();

        int serverPort = -1;
        String serverPin = null;

        BufferedReader reader = new BufferedReader(new InputStreamReader(serverProcess.getInputStream(), java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder processOutput = new StringBuilder();
        Thread outputThread = new Thread(() -> {
            try {
                String l;
                while ((l = reader.readLine()) != null) {
                    synchronized (processOutput) {
                        processOutput.append(l).append("\n");
                    }
                }
            } catch (IOException ignored) {}
        }, "server-output-collector");
        outputThread.setDaemon(true);
        outputThread.start();

        long deadline = System.currentTimeMillis() + 10000;
        while (System.currentTimeMillis() < deadline) {
            String current;
            synchronized (processOutput) {
                current = processOutput.toString();
            }
            if (current.contains("127.0.0.1:") && current.contains("(SHA-256):")) {
                for (String l : current.split("\n")) {
                    if (l.contains("127.0.0.1:")) {
                        serverPort = Integer.parseInt(l.substring(l.lastIndexOf(':') + 1).trim());
                    }
                    if (l.contains("(SHA-256):")) {
                        serverPin = l.substring(l.indexOf("(SHA-256):") + "(SHA-256):".length()).trim();
                    }
                }
                if (serverPort > 0 && serverPin != null && serverPin.length() == 64) {
                    break;
                }
            }
            if (!serverProcess.isAlive()) {
                break;
            }
            Thread.sleep(100);
        }

        assertTrue(serverProcess.isAlive(), "Server JVM process must remain running. Output: " + processOutput);
        assertTrue(serverPort > 0, "Server must bind to a valid ephemeral port. Output: " + processOutput);
        assertNotNull(serverPin, "Server must expose its public key pin. Output: " + processOutput);
        assertEquals(64, serverPin.length(), "Public key pin must be exactly 64 hex characters");
        assertEquals(expectedPin, serverPin, "Server public key pin must match bootstrapped fixture pin");

        try {
            // 4. Launch PingClientCli in a SEPARATE client JVM process
            ProcessBuilder clientPb = new ProcessBuilder(
                    javaBin,
                    "-Dfile.encoding=UTF-8",
                    "-cp", classpath,
                    "com.algorithmstudio.protocol.transport.PingClientCli",
                    "--host", "127.0.0.1",
                    "--port", String.valueOf(serverPort),
                    "--pin", serverPin
            );
            clientPb.directory(rootDir.toFile());
            clientPb.redirectErrorStream(true);
            Process clientProcess = clientPb.start();

            boolean finished = clientProcess.waitFor(10, TimeUnit.SECONDS);
            String clientOutput = new String(clientProcess.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(finished, "Client JVM process must complete within 10 seconds. Output: " + clientOutput);
            assertEquals(0, clientProcess.exitValue(), "Client JVM process must exit with code 0 (SUCCESS). Output: " + clientOutput);

            // 5. Also test running PingClientCli directly in this test JVM
            int cliResult = PingClientCli.run(new String[]{
                    "--host", "127.0.0.1",
                    "--port", String.valueOf(serverPort),
                    "--pin", serverPin
            });
            assertEquals(0, cliResult, "PingClientCli must succeed and return exit code 0");

        } finally {
            // 6. Terminate server process and verify clean exit and port cleanup
            serverProcess.destroy();
            boolean serverExited = serverProcess.waitFor(5, TimeUnit.SECONDS);
            if (!serverExited) {
                serverProcess.destroyForcibly();
                serverProcess.waitFor(3, TimeUnit.SECONDS);
            }

            try {
                reader.close();
            } catch (Exception ignored) {}

            assertFalse(serverProcess.isAlive(), "Server JVM must terminate before port cleanup verification");

            // Verify that the port is freed and can be bound by a new ServerSocket
            // Under Windows, TIME_WAIT or kernel socket teardown can require brief settling time before rebind
            if (serverPort > 0) {
                boolean rebound = false;
                long rebindDeadline = System.currentTimeMillis() + 5000;
                BindException lastBindException = null;
                while (System.currentTimeMillis() < rebindDeadline) {
                    try (ServerSocket probe = new ServerSocket()) {
                        probe.setReuseAddress(false);
                        probe.bind(new InetSocketAddress(serverPort));
                        assertTrue(probe.isBound());
                        assertEquals(serverPort, probe.getLocalPort());
                        rebound = true;
                        break;
                    } catch (BindException be) {
                        lastBindException = be;
                        try {
                            Thread.sleep(100);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
                if (!rebound) {
                    if (lastBindException != null) {
                        throw lastBindException;
                    }
                    fail("Server port " + serverPort + " was not freed within 5 seconds after server process termination");
                }
            }
        }
    }
}
