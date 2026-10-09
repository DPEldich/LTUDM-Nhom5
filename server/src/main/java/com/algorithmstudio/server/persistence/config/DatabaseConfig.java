package com.algorithmstudio.server.persistence.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Objects;
import java.util.Properties;

/**
 * Configuration for PostgreSQL database connectivity and bounded pool.
 * PROTOCOL_V1 §6.2, BE-05 requirements.
 *
 * Invariants:
 * 1. Passwords are never logged or exposed in toString().
 * 2. Missing or placeholder credentials fail clearly without fake DB fallback.
 * 3. Connection pools are bounded (default max 4, acquire timeout 5s).
 * 4. Finite socket, statement, lock, and connect timeouts configured by default.
 */
public final class DatabaseConfig {

    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 5432;
    public static final String DEFAULT_DB_NAME = "algovisual";
    public static final String DEFAULT_SCHEMA = "public";
    public static final int DEFAULT_MIN_IDLE = 2;
    public static final int DEFAULT_MAX_POOL_SIZE = 4;
    public static final int DEFAULT_CONNECTION_TIMEOUT_MS = 5000;
    public static final int DEFAULT_IDLE_TIMEOUT_MS = 600000;
    public static final int DEFAULT_MAX_LIFETIME_MS = 1800000;

    public static final int DEFAULT_CONNECT_TIMEOUT_S = 5;
    public static final int DEFAULT_SOCKET_TIMEOUT_S = 30;
    public static final int DEFAULT_STATEMENT_TIMEOUT_MS = 10000;
    public static final int DEFAULT_LOCK_TIMEOUT_MS = 5000;

    private final String host;
    private final int port;
    private final String databaseName;
    private final String user;
    private final char[] password;
    private final String schema;
    private final int minIdle;
    private final int maxPoolSize;
    private final int connectionTimeoutMs;
    private final int idleTimeoutMs;
    private final int maxLifetimeMs;

    private final int connectTimeoutSeconds;
    private final int socketTimeoutSeconds;
    private final int statementTimeoutMs;
    private final int lockTimeoutMs;

    public DatabaseConfig(
            String host,
            int port,
            String databaseName,
            String user,
            char[] password,
            String schema,
            int minIdle,
            int maxPoolSize,
            int connectionTimeoutMs,
            int idleTimeoutMs,
            int maxLifetimeMs
    ) {
        this(host, port, databaseName, user, password, schema, minIdle, maxPoolSize,
                connectionTimeoutMs, idleTimeoutMs, maxLifetimeMs,
                DEFAULT_CONNECT_TIMEOUT_S, DEFAULT_SOCKET_TIMEOUT_S,
                DEFAULT_STATEMENT_TIMEOUT_MS, DEFAULT_LOCK_TIMEOUT_MS);
    }

    public DatabaseConfig(
            String host,
            int port,
            String databaseName,
            String user,
            char[] password,
            String schema,
            int minIdle,
            int maxPoolSize,
            int connectionTimeoutMs,
            int idleTimeoutMs,
            int maxLifetimeMs,
            int connectTimeoutSeconds,
            int socketTimeoutSeconds,
            int statementTimeoutMs,
            int lockTimeoutMs
    ) {
        this.host = (host != null && !host.isBlank()) ? host.trim() : DEFAULT_HOST;
        if (port <= 0 || port > 65535) {
            throw new IllegalArgumentException("Port CSDL không hợp lệ: " + port + " (1..65535)");
        }
        this.port = port;
        this.databaseName = (databaseName != null && !databaseName.isBlank()) ? databaseName.trim() : DEFAULT_DB_NAME;
        this.user = Objects.requireNonNull(user, "db.user không được null").trim();
        if (this.user.isEmpty()) {
            throw new IllegalArgumentException("db.user không được để trống");
        }
        Objects.requireNonNull(password, "db.password không được null");
        if (password.length == 0) {
            throw new IllegalArgumentException("db.password không được để trống");
        }
        this.password = Arrays.copyOf(password, password.length);
        this.schema = (schema != null && !schema.isBlank()) ? schema.trim() : DEFAULT_SCHEMA;

        if (maxPoolSize <= 0) {
            throw new IllegalArgumentException("maxPoolSize phải > 0: " + maxPoolSize);
        }
        this.maxPoolSize = maxPoolSize;
        this.minIdle = Math.min(Math.max(0, minIdle), maxPoolSize);
        if (connectionTimeoutMs <= 0) {
            throw new IllegalArgumentException("connectionTimeoutMs phải > 0: " + connectionTimeoutMs);
        }
        this.connectionTimeoutMs = connectionTimeoutMs;
        this.idleTimeoutMs = Math.max(1000, idleTimeoutMs);
        this.maxLifetimeMs = Math.max(2000, maxLifetimeMs);

        this.connectTimeoutSeconds = Math.max(1, connectTimeoutSeconds);
        this.socketTimeoutSeconds = Math.max(1, socketTimeoutSeconds);
        this.statementTimeoutMs = Math.max(100, statementTimeoutMs);
        this.lockTimeoutMs = Math.max(100, lockTimeoutMs);
    }

    public static Path resolveConfigPath(Path configPath, String defaultRelative) {
        if (configPath != null && Files.exists(configPath)) {
            return configPath;
        }
        Path candidate = configPath != null ? configPath : Paths.get(defaultRelative);
        if (Files.exists(candidate)) {
            return candidate;
        }
        Path parentCandidate = Paths.get("..").resolve(candidate);
        if (Files.exists(parentCandidate)) {
            return parentCandidate;
        }
        return candidate;
    }

    public static DatabaseConfig loadServerConfig(Path configPath) throws IOException {
        Path resolved = resolveConfigPath(configPath, "config/server.properties");
        if (!Files.exists(resolved)) {
            throw new IOException("Không tìm thấy tệp cấu hình server: " + resolved.toAbsolutePath());
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(resolved)) {
            props.load(in);
        }
        return loadFromProperties(props, "db.");
    }

    public static DatabaseConfig loadMigrationConfig(Path configPath) throws IOException {
        Path resolved = resolveConfigPath(configPath, "config/migration.properties");
        if (!Files.exists(resolved)) {
            throw new IOException("Không tìm thấy tệp cấu hình migration: " + resolved.toAbsolutePath());
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(resolved)) {
            props.load(in);
        }
        // Migration tools have higher timeouts: e.g. 60s statement, 10s lock
        return loadFromProperties(props, "db.", DEFAULT_CONNECT_TIMEOUT_S, 60, 60000, 10000);
    }

    public static DatabaseConfig loadFromProperties(Properties props, String prefix) {
        return loadFromProperties(props, prefix, DEFAULT_CONNECT_TIMEOUT_S, DEFAULT_SOCKET_TIMEOUT_S,
                DEFAULT_STATEMENT_TIMEOUT_MS, DEFAULT_LOCK_TIMEOUT_MS);
    }

    public static DatabaseConfig loadFromProperties(
            Properties props,
            String prefix,
            int defaultConnectTimeoutS,
            int defaultSocketTimeoutS,
            int defaultStatementTimeoutMs,
            int defaultLockTimeoutMs
    ) {
        Objects.requireNonNull(props, "props cannot be null");
        String p = prefix != null ? prefix : "";

        String host = props.getProperty(p + "host", DEFAULT_HOST);
        int port = Integer.parseInt(props.getProperty(p + "port", String.valueOf(DEFAULT_PORT)));
        String dbName = props.getProperty(p + "name", DEFAULT_DB_NAME);
        String user = props.getProperty(p + "user");
        if (user == null || user.isBlank()) {
            throw new IllegalStateException("Cấu hình thiếu người dùng CSDL ('" + p + "user').");
        }

        String rawPass = props.getProperty(p + "password");
        if (rawPass == null || rawPass.isBlank()) {
            throw new IllegalStateException("Cấu hình thiếu mật khẩu CSDL ('" + p + "password').");
        }
        if (rawPass.startsWith("replace_with_")) {
            throw new IllegalStateException("Mật khẩu CSDL là placeholder chưa được cấu hình ('" + p + "password').");
        }
        char[] password = rawPass.toCharArray();

        String schema = props.getProperty(p + "schema", DEFAULT_SCHEMA);
        int minIdle = Integer.parseInt(props.getProperty(p + "pool.min_idle", String.valueOf(DEFAULT_MIN_IDLE)));
        int maxPool = Integer.parseInt(props.getProperty(p + "pool.max_size", String.valueOf(DEFAULT_MAX_POOL_SIZE)));
        int connTimeout = Integer.parseInt(props.getProperty(p + "pool.connection_timeout_ms", String.valueOf(DEFAULT_CONNECTION_TIMEOUT_MS)));
        int idleTimeout = Integer.parseInt(props.getProperty(p + "pool.idle_timeout_ms", String.valueOf(DEFAULT_IDLE_TIMEOUT_MS)));
        int maxLifetime = Integer.parseInt(props.getProperty(p + "pool.max_lifetime_ms", String.valueOf(DEFAULT_MAX_LIFETIME_MS)));

        int connectTimeoutS = Integer.parseInt(props.getProperty(p + "connect_timeout_s", String.valueOf(defaultConnectTimeoutS)));
        int socketTimeoutS = Integer.parseInt(props.getProperty(p + "socket_timeout_s", String.valueOf(defaultSocketTimeoutS)));
        int statementTimeoutMs = Integer.parseInt(props.getProperty(p + "statement_timeout_ms", String.valueOf(defaultStatementTimeoutMs)));
        int lockTimeoutMs = Integer.parseInt(props.getProperty(p + "lock_timeout_ms", String.valueOf(defaultLockTimeoutMs)));

        return new DatabaseConfig(host, port, dbName, user, password, schema, minIdle, maxPool, connTimeout, idleTimeout, maxLifetime,
                connectTimeoutS, socketTimeoutS, statementTimeoutMs, lockTimeoutMs);
    }

    public DatabaseConfig withSchema(String newSchema) {
        return new DatabaseConfig(
                this.host,
                this.port,
                this.databaseName,
                this.user,
                this.password,
                newSchema,
                this.minIdle,
                this.maxPoolSize,
                this.connectionTimeoutMs,
                this.idleTimeoutMs,
                this.maxLifetimeMs,
                this.connectTimeoutSeconds,
                this.socketTimeoutSeconds,
                this.statementTimeoutMs,
                this.lockTimeoutMs
        );
    }

    public DatabaseConfig withPoolSize(int newMinIdle, int newMaxPoolSize) {
        return new DatabaseConfig(
                this.host,
                this.port,
                this.databaseName,
                this.user,
                this.password,
                this.schema,
                newMinIdle,
                newMaxPoolSize,
                this.connectionTimeoutMs,
                this.idleTimeoutMs,
                this.maxLifetimeMs,
                this.connectTimeoutSeconds,
                this.socketTimeoutSeconds,
                this.statementTimeoutMs,
                this.lockTimeoutMs
        );
    }

    public DatabaseConfig withPort(int newPort) {
        return new DatabaseConfig(
                this.host,
                newPort,
                this.databaseName,
                this.user,
                this.password,
                this.schema,
                this.minIdle,
                this.maxPoolSize,
                this.connectionTimeoutMs,
                this.idleTimeoutMs,
                this.maxLifetimeMs,
                this.connectTimeoutSeconds,
                this.socketTimeoutSeconds,
                this.statementTimeoutMs,
                this.lockTimeoutMs
        );
    }

    public DatabaseConfig withConnectionTimeoutMs(int newTimeoutMs) {
        return new DatabaseConfig(
                this.host,
                this.port,
                this.databaseName,
                this.user,
                this.password,
                this.schema,
                this.minIdle,
                this.maxPoolSize,
                newTimeoutMs,
                this.idleTimeoutMs,
                this.maxLifetimeMs,
                this.connectTimeoutSeconds,
                this.socketTimeoutSeconds,
                this.statementTimeoutMs,
                this.lockTimeoutMs
        );
    }

    public DatabaseConfig withTimeouts(
            int connectTimeoutSeconds,
            int socketTimeoutSeconds,
            int statementTimeoutMs,
            int lockTimeoutMs
    ) {
        return new DatabaseConfig(
                this.host,
                this.port,
                this.databaseName,
                this.user,
                this.password,
                this.schema,
                this.minIdle,
                this.maxPoolSize,
                this.connectionTimeoutMs,
                this.idleTimeoutMs,
                this.maxLifetimeMs,
                connectTimeoutSeconds,
                socketTimeoutSeconds,
                statementTimeoutMs,
                lockTimeoutMs
        );
    }

    public Connection createConnection() throws SQLException {
        return createConnection(this);
    }

    public static Connection createConnection(DatabaseConfig config) throws SQLException {
        Objects.requireNonNull(config, "DatabaseConfig cannot be null");
        Properties props = new Properties();
        props.setProperty("user", config.getUser());
        char[] pass = config.getPassword();
        try {
            props.setProperty("password", new String(pass));
            props.setProperty("connectTimeout", String.valueOf(config.getConnectTimeoutSeconds()));
            props.setProperty("socketTimeout", String.valueOf(config.getSocketTimeoutSeconds()));
            props.setProperty("options", "-c statement_timeout=" + config.getStatementTimeoutMs() +
                    " -c lock_timeout=" + config.getLockTimeoutMs());
            props.setProperty("ApplicationName", "AlgoVisual-" + config.getUser());
            return DriverManager.getConnection(config.toJdbcUrl(), props);
        } finally {
            Arrays.fill(pass, '\0');
            props.remove("password");
        }
    }

    public String toJdbcUrl() {
        return "jdbc:postgresql://" + host + ":" + port + "/" + databaseName;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getDatabaseName() {
        return databaseName;
    }

    public String getUser() {
        return user;
    }

    public char[] getPassword() {
        return Arrays.copyOf(password, password.length);
    }

    public String getSchema() {
        return schema;
    }

    public int getMinIdle() {
        return minIdle;
    }

    public int getMaxPoolSize() {
        return maxPoolSize;
    }

    public int getConnectionTimeoutMs() {
        return connectionTimeoutMs;
    }

    public int getIdleTimeoutMs() {
        return idleTimeoutMs;
    }

    public int getMaxLifetimeMs() {
        return maxLifetimeMs;
    }

    public int getConnectTimeoutSeconds() {
        return connectTimeoutSeconds;
    }

    public int getSocketTimeoutSeconds() {
        return socketTimeoutSeconds;
    }

    public int getStatementTimeoutMs() {
        return statementTimeoutMs;
    }

    public int getLockTimeoutMs() {
        return lockTimeoutMs;
    }

    @Override
    public String toString() {
        return "DatabaseConfig[host=" + host + ", port=" + port +
                ", database=" + databaseName + ", user=" + user +
                ", schema=" + schema + ", minIdle=" + minIdle +
                ", maxPoolSize=" + maxPoolSize + ", password=******]";
    }
}
