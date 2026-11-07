package com.algorithmstudio.server;

import com.algorithmstudio.server.auth.DemoUserSeedService;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.security.ServerKeyManager;
import com.algorithmstudio.server.security.ServerSecurityConfig;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;

/**
 * Production headless entrypoint for AlgoVisual Server (PROTOCOL_V1 §1, §6.1).
 *
 * Invariants:
 * 1. Runs strictly in headless Java 17 mode without initializing JavaFX Toolkit.
 * 2. Loads persistent RSA-3072 key from config via ServerSecurityConfig; NEVER regenerates key on startup.
 * 3. Fails clear if keystore or password is missing; no password logging.
 * 4. Production main runs until stopped; JVM shutdown hook releases listener, connections, and pools.
 * 5. Accepts --smoke-test flag to execute smoke check without blocking caller.
 */
public final class ServerApp {

    static {
        System.setProperty("java.awt.headless", "true");
    }

    private static volatile AlgoVisualServer activeServer = null;
    private static volatile DatabaseConnectionPool activeDbPool = null;

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");

        // Handle smoke-test or help flags without blocking
        for (String arg : args) {
            if ("--smoke-test".equals(arg) || "-t".equals(arg)) {
                System.out.println("=== AlgoVisual Server (Headless Smoke Test) ===");
                System.out.println("Java Runtime: " + System.getProperty("java.version"));
                System.out.println("Headless Mode: " + isHeadless());
                System.out.println("Status: READY");
                return;
            }
        }

        System.out.println("=== AlgoVisual Server (Headless Production Entrypoint) ===");
        System.out.println("Java Runtime: " + System.getProperty("java.version"));
        System.out.println("Headless Mode: " + isHeadless());

        Path configFile = Paths.get("config/server.properties");
        Integer portOverride = null;

        for (int i = 0; i < args.length; i++) {
            if ("--config".equals(args[i]) && i + 1 < args.length) {
                configFile = Paths.get(args[++i]);
            } else if ("--port".equals(args[i]) && i + 1 < args.length) {
                portOverride = Integer.parseInt(args[++i]);
            }
        }

        if (!Files.exists(configFile)) {
            System.err.println("[FATAL] Không tìm thấy tệp cấu hình server: " + configFile.toAbsolutePath() +
                    ". Vui lòng tạo tệp cấu hình hoặc sao chép từ 'config/server.properties.example'.");
            System.exit(1);
        }

        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(configFile)) {
            props.load(in);
        } catch (IOException e) {
            System.err.println("[FATAL] Lỗi đọc tệp cấu hình server: " + e.getMessage());
            System.exit(1);
        }

        if (portOverride != null) {
            props.setProperty("server.port", String.valueOf(portOverride));
        }

        ServerConfig serverConfig = ServerConfig.loadFromProperties(props);
        ServerSecurityConfig secConfig = ServerSecurityConfig.loadFromProperties(props);

        DatabaseConnectionPool dbPool = null;
        boolean hasDbConfig = props.containsKey("db.user") || props.containsKey("db.host");
        if (hasDbConfig) {
            try {
                DatabaseConfig dbConfig = DatabaseConfig.loadFromProperties(props, "db.");
                dbPool = new DatabaseConnectionPool(dbConfig);
                try (var conn = dbPool.getConnection(); var st = conn.createStatement()) {
                    st.execute("SELECT 1");
                }
                activeDbPool = dbPool;
                System.out.println("Cơ sở dữ liệu PostgreSQL đã kết nối: " + dbConfig.toJdbcUrl() + " [Schema: " + dbConfig.getSchema() + "]");
            } catch (Exception e) {
                System.err.println("[FATAL] Cấu hình cơ sở dữ liệu PostgreSQL hiện diện nhưng không hợp lệ hoặc không thể kết nối: " + e.getMessage());
                System.exit(1);
            }
        }

        if (dbPool != null) {
            DemoUserSeedService.seedIfEnabled(props, dbPool);
        }

        AlgoVisualServer server;
        try {
            server = createServer(serverConfig, secConfig, dbPool, props);
            activeServer = server;
            server.start();
        } catch (Exception e) {
            if (dbPool != null) {
                dbPool.close();
            }
            System.err.println("[FATAL] Khởi động AlgoVisualServer thất bại: " + e.getMessage());
            System.exit(1);
            return;
        }

        System.out.println("=============================================================");
        System.out.println("AlgoVisual Server đã khởi động thành công!");
        System.out.println("Lắng nghe tại: " + serverConfig.getHost() + ":" + server.getPort());
        System.out.println("Mã PIN khóa công khai (SHA-256): " + server.getKeyManager().getPublicKeyPin());
        System.out.println("Sức chứa kết nối tối đa: " + serverConfig.getMaxConnections());
        System.out.println("Số luồng tính toán (Compute Workers): " + serverConfig.getComputeWorkers());
        System.out.println("=============================================================");

        // Register shutdown hook
        final DatabaseConnectionPool finalDbPool = dbPool;
        CountDownLatch shutdownLatch = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\nĐang tắt AlgoVisual Server theo tín hiệu shutdown hook...");
            if (finalDbPool != null) {
                finalDbPool.close();
            }
            server.close();
            shutdownLatch.countDown();
            System.out.println("AlgoVisual Server đã dừng hoàn tất.");
        }, "algovisual-shutdown-hook"));

        // Run until stopped
        try {
            shutdownLatch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (finalDbPool != null) {
                finalDbPool.close();
            }
            server.close();
        }
    }

    /**
     * Factory to instantiate AlgoVisualServer from configuration without starting.
     */
    public static AlgoVisualServer createServer(ServerConfig serverConfig, ServerSecurityConfig secConfig)
            throws GeneralSecurityException, IOException {
        return createServer(serverConfig, secConfig, null);
    }

    public static AlgoVisualServer createServer(ServerConfig serverConfig,
                                                ServerSecurityConfig secConfig,
                                                DatabaseConnectionPool dbPool)
            throws GeneralSecurityException, IOException {
        return createServer(serverConfig, secConfig, dbPool, null);
    }

    public static AlgoVisualServer createServer(ServerConfig serverConfig,
                                                ServerSecurityConfig secConfig,
                                                DatabaseConnectionPool dbPool,
                                                Properties props)
            throws GeneralSecurityException, IOException {
        char[] ksPass = secConfig.resolveKeystorePassword();
        char[] kPass = secConfig.resolveKeyPassword();
        ServerKeyManager keyManager;
        try {
            keyManager = ServerKeyManager.loadFromKeystore(
                    secConfig.getKeystorePath(),
                    ksPass,
                    secConfig.getKeyAlias(),
                    kPass
            );
        } finally {
            // Best-effort zeroization of in-memory password arrays
            Arrays.fill(ksPass, '\0');
            Arrays.fill(kPass, '\0');
        }

        com.algorithmstudio.server.email.SmtpEmailConfig emailConfig =
                com.algorithmstudio.server.email.SmtpEmailConfig.fromEnvironmentAndProperties(props);
        com.algorithmstudio.server.email.SmtpEmailSender emailSender =
                new com.algorithmstudio.server.email.SmtpEmailSender(emailConfig);

        return new AlgoVisualServer(serverConfig, keyManager, new com.algorithmstudio.server.dispatcher.OperationDispatcher(),
                dbPool, null, null, emailSender);
    }

    public static AlgoVisualServer getActiveServer() {
        return activeServer;
    }

    public static DatabaseConnectionPool getActiveDbPool() {
        return activeDbPool;
    }

    public static boolean isHeadless() {
        return GraphicsEnvironment.isHeadless();
    }
}
