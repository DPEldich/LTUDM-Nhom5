package com.algorithmstudio.server.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Properties;

/**
 * Server runtime configuration (PROTOCOL_V1 §1, §5.3, §6.1).
 *
 * Invariants:
 * 1. Default bounded admission: max 8 connections.
 * 2. Default compute pool: 4 workers, queue capacity 16.
 * 3. Default timeouts: handshake 5s, request 30s, compute deadline 10s, idle 10m.
 */
public final class ServerConfig {

    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 5050;
    public static final int DEFAULT_MAX_CONNECTIONS = 8;
    public static final int DEFAULT_COMPUTE_WORKERS = 4;
    public static final int DEFAULT_COMPUTE_QUEUE_CAPACITY = 16;
    public static final int DEFAULT_HANDSHAKE_TIMEOUT_MS = 5000;
    public static final int DEFAULT_REQUEST_TIMEOUT_MS = 30000;
    public static final int DEFAULT_COMPUTE_DEADLINE_MS = 10000;
    public static final int DEFAULT_SESSION_IDLE_TIMEOUT_MS = 600000; // 10 minutes

    private final String host;
    private final int port;
    private final int maxConnections;
    private final int computeWorkers;
    private final int computeQueueCapacity;
    private final int handshakeTimeoutMs;
    private final int requestTimeoutMs;
    private final int computeDeadlineMs;
    private final int sessionIdleTimeoutMs;

    public ServerConfig(String host,
                        int port,
                        int maxConnections,
                        int computeWorkers,
                        int computeQueueCapacity,
                        int handshakeTimeoutMs,
                        int requestTimeoutMs,
                        int computeDeadlineMs,
                        int sessionIdleTimeoutMs) {
        this.host = (host != null && !host.isBlank()) ? host.trim() : DEFAULT_HOST;
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("Port không hợp lệ: " + port + " (0..65535)");
        }
        this.port = port;

        if (maxConnections <= 0) throw new IllegalArgumentException("maxConnections phải > 0: " + maxConnections);
        if (computeWorkers <= 0) throw new IllegalArgumentException("computeWorkers phải > 0: " + computeWorkers);
        if (computeQueueCapacity <= 0) throw new IllegalArgumentException("computeQueueCapacity phải > 0: " + computeQueueCapacity);
        if (handshakeTimeoutMs <= 0) throw new IllegalArgumentException("handshakeTimeoutMs phải > 0: " + handshakeTimeoutMs);
        if (requestTimeoutMs <= 0) throw new IllegalArgumentException("requestTimeoutMs phải > 0: " + requestTimeoutMs);
        if (computeDeadlineMs <= 0) throw new IllegalArgumentException("computeDeadlineMs phải > 0: " + computeDeadlineMs);
        if (sessionIdleTimeoutMs <= 0) throw new IllegalArgumentException("sessionIdleTimeoutMs phải > 0: " + sessionIdleTimeoutMs);

        this.maxConnections = maxConnections;
        this.computeWorkers = computeWorkers;
        this.computeQueueCapacity = computeQueueCapacity;
        this.handshakeTimeoutMs = handshakeTimeoutMs;
        this.requestTimeoutMs = requestTimeoutMs;
        this.computeDeadlineMs = computeDeadlineMs;
        this.sessionIdleTimeoutMs = sessionIdleTimeoutMs;
    }

    public static ServerConfig defaultLocal() {
        return new ServerConfig(
                DEFAULT_HOST,
                DEFAULT_PORT,
                DEFAULT_MAX_CONNECTIONS,
                DEFAULT_COMPUTE_WORKERS,
                DEFAULT_COMPUTE_QUEUE_CAPACITY,
                DEFAULT_HANDSHAKE_TIMEOUT_MS,
                DEFAULT_REQUEST_TIMEOUT_MS,
                DEFAULT_COMPUTE_DEADLINE_MS,
                DEFAULT_SESSION_IDLE_TIMEOUT_MS
        );
    }

    public static ServerConfig ofEphemeral(int maxConnections, int workers, int queueCap) {
        return new ServerConfig(
                DEFAULT_HOST,
                0, // ephemeral port
                maxConnections,
                workers,
                queueCap,
                DEFAULT_HANDSHAKE_TIMEOUT_MS,
                DEFAULT_REQUEST_TIMEOUT_MS,
                DEFAULT_COMPUTE_DEADLINE_MS,
                DEFAULT_SESSION_IDLE_TIMEOUT_MS
        );
    }

    public static ServerConfig loadFromProperties(Properties props) {
        Objects.requireNonNull(props, "props cannot be null");
        String host = props.getProperty("server.host", DEFAULT_HOST);
        int port = Integer.parseInt(props.getProperty("server.port", String.valueOf(DEFAULT_PORT)));
        int maxConn = Integer.parseInt(props.getProperty("server.max_connections", String.valueOf(DEFAULT_MAX_CONNECTIONS)));
        int workers = Integer.parseInt(props.getProperty("server.compute_workers", String.valueOf(DEFAULT_COMPUTE_WORKERS)));
        int queueCap = Integer.parseInt(props.getProperty("server.compute_queue_capacity", String.valueOf(DEFAULT_COMPUTE_QUEUE_CAPACITY)));
        int handshakeMs = Integer.parseInt(props.getProperty("server.handshake_timeout_ms", String.valueOf(DEFAULT_HANDSHAKE_TIMEOUT_MS)));
        int requestMs = Integer.parseInt(props.getProperty("server.request_timeout_ms", String.valueOf(DEFAULT_REQUEST_TIMEOUT_MS)));
        int computeDeadlineMs = Integer.parseInt(props.getProperty("server.compute_deadline_ms", String.valueOf(DEFAULT_COMPUTE_DEADLINE_MS)));
        int idleMs = Integer.parseInt(props.getProperty("server.session_idle_timeout_ms", String.valueOf(DEFAULT_SESSION_IDLE_TIMEOUT_MS)));

        return new ServerConfig(host, port, maxConn, workers, queueCap, handshakeMs, requestMs, computeDeadlineMs, idleMs);
    }

    public static ServerConfig loadFromFile(Path path) throws IOException {
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(path)) {
            props.load(in);
        }
        return loadFromProperties(props);
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public int getMaxConnections() {
        return maxConnections;
    }

    public int getComputeWorkers() {
        return computeWorkers;
    }

    public int getComputeQueueCapacity() {
        return computeQueueCapacity;
    }

    public int getHandshakeTimeoutMs() {
        return handshakeTimeoutMs;
    }

    public int getRequestTimeoutMs() {
        return requestTimeoutMs;
    }

    public int getComputeDeadlineMs() {
        return computeDeadlineMs;
    }

    public int getSessionIdleTimeoutMs() {
        return sessionIdleTimeoutMs;
    }

    @Override
    public String toString() {
        return "ServerConfig[host=" + host + ", port=" + port +
                ", maxConnections=" + maxConnections + ", computeWorkers=" + computeWorkers +
                ", computeQueueCapacity=" + computeQueueCapacity + ", handshakeTimeoutMs=" + handshakeTimeoutMs +
                ", computeDeadlineMs=" + computeDeadlineMs + ", sessionIdleTimeoutMs=" + sessionIdleTimeoutMs + "]";
    }
}
