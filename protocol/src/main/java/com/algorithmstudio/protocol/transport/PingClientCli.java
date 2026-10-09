package com.algorithmstudio.protocol.transport;

import com.algorithmstudio.protocol.dto.auth.PingResponseDto;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/**
 * Portable command-line client CLI for performing standalone PING requests
 * against an AlgoVisual TCP server over an encrypted channel.
 *
 * Runs without JavaFX or GUI dependencies.
 */
public final class PingClientCli {

    public static void main(String[] args) {
        int exitCode = run(args);
        System.exit(exitCode);
    }

    public static int run(String[] args) {
        String host = null;
        Integer port = null;
        String pin = null;
        Path configPath = Paths.get("config/client.properties");

        for (int i = 0; i < args.length; i++) {
            if ("--host".equals(args[i]) && i + 1 < args.length) {
                host = args[++i];
            } else if ("--port".equals(args[i]) && i + 1 < args.length) {
                port = Integer.parseInt(args[++i]);
            } else if ("--pin".equals(args[i]) && i + 1 < args.length) {
                pin = args[++i];
            } else if ("--config".equals(args[i]) && i + 1 < args.length) {
                configPath = Paths.get(args[++i]);
            }
        }

        // Load configuration defaults if file exists
        if (Files.exists(configPath)) {
            try {
                Properties props = new Properties();
                try (var in = Files.newInputStream(configPath)) {
                    props.load(in);
                }
                if (host == null) host = props.getProperty("server.host");
                if (port == null && props.getProperty("server.port") != null) {
                    port = Integer.parseInt(props.getProperty("server.port"));
                }
                if (pin == null) pin = props.getProperty("server.public_key_pin");
            } catch (Exception e) {
                System.err.println("[WARN] Không thể đọc file cấu hình: " + configPath + " (" + e.getMessage() + ")");
            }
        }

        if (host == null || host.isBlank()) host = "127.0.0.1";
        if (port == null) port = 5050;

        if (pin == null || pin.isBlank()) {
            System.err.println("[ERROR] Thiếu mã PIN khóa công khai của server. " +
                    "Vui lòng cấu hình qua --pin <64-hex> hoặc trong file 'config/client.properties'.");
            return 1;
        }

        System.out.println("=== AlgoVisual PING Client CLI ===");
        System.out.println("Kết nối tới: " + host + ":" + port);
        System.out.println("Mã PIN (prefix): " + pin.substring(0, Math.min(8, pin.length())) + "...");

        try {
            ClientTransportConfig config = ClientTransportConfig.of(host, port, pin);
            try (ClientAsyncTransport transport = new ClientAsyncTransport(config)) {
                ResponseEnvelope<PingResponseDto> response = transport.ping().get(10, TimeUnit.SECONDS);

                if (response.isOk() && response.getData() != null) {
                    PingResponseDto data = response.getData();
                    System.out.println("[SUCCESS] Nhận phản hồi PING từ máy chủ:");
                    System.out.println("  Status: " + data.getStatus());
                    System.out.println("  Server Time: " + data.getServerTime());
                    System.out.println("  Protocol Version: " + data.getProtocolVersion());
                    System.out.println("  Request ID: " + response.getRequestId());
                    return 0;
                } else {
                    System.err.println("[FAILED] Phản hồi lỗi từ máy chủ: " +
                            (response.getError() != null ? response.getError().getMessage() : "unknown"));
                    return 1;
                }
            }
        } catch (Exception e) {
            System.err.println("[ERROR] Lỗi thực thi PING: " + e.getMessage());
            return 1;
        }
    }
}
