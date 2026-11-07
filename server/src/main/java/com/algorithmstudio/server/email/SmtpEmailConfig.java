package com.algorithmstudio.server.email;

import java.util.Properties;

/**
 * Configuration for SMTP email delivery.
 * TLS required with hostname validation and bounded timeouts.
 */
public final class SmtpEmailConfig {

    private final String host;
    private final int port;
    private final String username;
    private final String password;
    private final String from;
    private final int connectionTimeoutMs;
    private final int timeoutMs;
    private final int writeTimeoutMs;

    public SmtpEmailConfig(
            String host,
            int port,
            String username,
            String password,
            String from,
            int connectionTimeoutMs,
            int timeoutMs,
            int writeTimeoutMs
    ) {
        this.host = host != null ? host.trim() : "";
        this.port = port > 0 ? port : 587;
        this.username = username != null ? username.trim() : "";
        this.password = password != null ? password : "";
        this.from = from != null ? from.trim() : "";
        this.connectionTimeoutMs = connectionTimeoutMs > 0 ? connectionTimeoutMs : 5000;
        this.timeoutMs = timeoutMs > 0 ? timeoutMs : 5000;
        this.writeTimeoutMs = writeTimeoutMs > 0 ? writeTimeoutMs : 5000;
    }

    public static SmtpEmailConfig fromEnvironmentAndProperties(Properties props) {
        String host = getVal(props, "smtp.host", "SMTP_HOST", "smtp.gmail.com");
        int port = Integer.parseInt(getVal(props, "smtp.port", "SMTP_PORT", "587"));
        String username = getVal(props, "smtp.username", "SMTP_USERNAME", "");
        String password = getVal(props, "smtp.password", "SMTP_PASSWORD", "");
        String from = getVal(props, "smtp.from", "SMTP_FROM", username);
        int connTimeout = Integer.parseInt(getVal(props, "smtp.connection_timeout_ms", "SMTP_CONNECTION_TIMEOUT_MS", "5000"));
        int timeout = Integer.parseInt(getVal(props, "smtp.timeout_ms", "SMTP_TIMEOUT_MS", "5000"));
        int writeTimeout = Integer.parseInt(getVal(props, "smtp.write_timeout_ms", "SMTP_WRITE_TIMEOUT_MS", "5000"));

        return new SmtpEmailConfig(host, port, username, password, from, connTimeout, timeout, writeTimeout);
    }

    private static String getVal(Properties props, String propKey, String envKey, String defaultVal) {
        String envVal = System.getenv(envKey);
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }
        if (props != null) {
            String propVal = props.getProperty(propKey);
            if (propVal != null && !propVal.isBlank()) {
                return propVal.trim();
            }
        }
        return defaultVal;
    }

    public boolean isConfigured() {
        if (host.isBlank() || username.isBlank() || password.isBlank() || from.isBlank()) {
            return false;
        }
        if (username.startsWith("replace_with") || password.startsWith("replace_with") || from.startsWith("replace_with")) {
            return false;
        }
        return true;
    }

    public String getHost() { return host; }
    public int getPort() { return port; }
    public String getUsername() { return username; }
    public String getPassword() { return password; }
    public String getFrom() { return from; }
    public int getConnectionTimeoutMs() { return connectionTimeoutMs; }
    public int getTimeoutMs() { return timeoutMs; }
    public int getWriteTimeoutMs() { return writeTimeoutMs; }
}
