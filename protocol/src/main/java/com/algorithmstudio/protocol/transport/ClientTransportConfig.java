package com.algorithmstudio.protocol.transport;

import com.algorithmstudio.protocol.crypto.CryptoException;
import com.algorithmstudio.protocol.crypto.PinValidator;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Properties;

/**
 * Configuration for reusable plain Java client transport (PROTOCOL_V1 §4, §5.3).
 *
 * Invariants:
 * 1. Pin validation occurs BEFORE any socket is opened (fail-fast closed).
 * 2. Connect (3s), handshake (5s), and RPC request (30s) timeouts are separate.
 * 3. Client background queue capacity defaults to 8 in-flight/pending items.
 */
public final class ClientTransportConfig {

    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 5050;
    public static final int DEFAULT_CONNECT_TIMEOUT_MS = 3000;
    public static final int DEFAULT_HANDSHAKE_TIMEOUT_MS = 5000;
    public static final int DEFAULT_REQUEST_TIMEOUT_MS = 30000;
    public static final int DEFAULT_QUEUE_CAPACITY = 8;

    private final String host;
    private final int port;
    private final String serverPublicKeyPin;
    private final int connectTimeoutMs;
    private final int handshakeTimeoutMs;
    private final int requestTimeoutMs;
    private final int queueCapacity;

    public ClientTransportConfig(String host,
                                 int port,
                                 String serverPublicKeyPin,
                                 int connectTimeoutMs,
                                 int handshakeTimeoutMs,
                                 int requestTimeoutMs,
                                 int queueCapacity) {
        this.host = (host != null && !host.isBlank()) ? host.trim() : DEFAULT_HOST;
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("Cổng port không hợp lệ: " + port + " (yêu cầu từ 0 đến 65535).");
        }
        this.port = port;

        // FAIL-FAST PIN VALIDATION: Must validate format before any network interaction
        try {
            PinValidator.validatePinFormat(serverPublicKeyPin);
        } catch (CryptoException e) {
            throw new IllegalArgumentException("Mã PIN khóa công khai máy chủ không hợp lệ: " + e.getMessage(), e);
        }
        this.serverPublicKeyPin = serverPublicKeyPin.trim();

        if (connectTimeoutMs <= 0) throw new IllegalArgumentException("connectTimeoutMs phải > 0: " + connectTimeoutMs);
        if (handshakeTimeoutMs <= 0) throw new IllegalArgumentException("handshakeTimeoutMs phải > 0: " + handshakeTimeoutMs);
        if (requestTimeoutMs <= 0) throw new IllegalArgumentException("requestTimeoutMs phải > 0: " + requestTimeoutMs);
        if (queueCapacity <= 0) throw new IllegalArgumentException("queueCapacity phải > 0: " + queueCapacity);

        this.connectTimeoutMs = connectTimeoutMs;
        this.handshakeTimeoutMs = handshakeTimeoutMs;
        this.requestTimeoutMs = requestTimeoutMs;
        this.queueCapacity = queueCapacity;
    }

    public static ClientTransportConfig of(String host, int port, String pin) {
        return new ClientTransportConfig(
                host,
                port,
                pin,
                DEFAULT_CONNECT_TIMEOUT_MS,
                DEFAULT_HANDSHAKE_TIMEOUT_MS,
                DEFAULT_REQUEST_TIMEOUT_MS,
                DEFAULT_QUEUE_CAPACITY
        );
    }

    public static ClientTransportConfig loadFromProperties(Properties props) {
        Objects.requireNonNull(props, "props cannot be null");
        String host = props.getProperty("server.host", DEFAULT_HOST);
        int port = Integer.parseInt(props.getProperty("server.port", String.valueOf(DEFAULT_PORT)));
        String pin = props.getProperty("server.public_key_pin");
        int connectMs = Integer.parseInt(props.getProperty("network.connect_timeout_ms", String.valueOf(DEFAULT_CONNECT_TIMEOUT_MS)));
        int handshakeMs = Integer.parseInt(props.getProperty("network.handshake_timeout_ms", String.valueOf(DEFAULT_HANDSHAKE_TIMEOUT_MS)));
        int requestMs = Integer.parseInt(props.getProperty("network.request_timeout_ms", String.valueOf(DEFAULT_REQUEST_TIMEOUT_MS)));
        int queueCap = Integer.parseInt(props.getProperty("network.client_queue_capacity", String.valueOf(DEFAULT_QUEUE_CAPACITY)));

        return new ClientTransportConfig(host, port, pin, connectMs, handshakeMs, requestMs, queueCap);
    }

    public static ClientTransportConfig loadFromFile(Path path) throws IOException {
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

    public String getServerPublicKeyPin() {
        return serverPublicKeyPin;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public int getHandshakeTimeoutMs() {
        return handshakeTimeoutMs;
    }

    public int getRequestTimeoutMs() {
        return requestTimeoutMs;
    }

    public int getQueueCapacity() {
        return queueCapacity;
    }

    @Override
    public String toString() {
        // Safe string representation without sensitive internal state
        return "ClientTransportConfig[host=" + host + ", port=" + port +
                ", pinPrefix=" + (serverPublicKeyPin != null && serverPublicKeyPin.length() >= 8 ? serverPublicKeyPin.substring(0, 8) + "..." : "none") +
                ", connectTimeoutMs=" + connectTimeoutMs + ", handshakeTimeoutMs=" + handshakeTimeoutMs +
                ", requestTimeoutMs=" + requestTimeoutMs + ", queueCapacity=" + queueCapacity + "]";
    }
}
