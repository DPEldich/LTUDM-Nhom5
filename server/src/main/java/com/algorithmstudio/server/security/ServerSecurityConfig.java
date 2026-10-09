package com.algorithmstudio.server.security;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;
import java.util.Properties;

/**
 * Server security configuration loader.
 * Safe resolution of keystore paths and passwords without credential leakage.
 */
public final class ServerSecurityConfig {

    public static final String DEFAULT_KEYSTORE_PATH = "keys/server_keystore.p12";
    public static final String DEFAULT_PASSWORD_FILE_PATH = "keys/keystore_password.txt";
    public static final String DEFAULT_KEY_ALIAS = "algovisual_server";

    private final Path keystorePath;
    private final Path passwordFilePath;
    private final String keyAlias;
    private final String configuredKeystorePassword;
    private final String configuredKeyPassword;

    public ServerSecurityConfig(Path keystorePath,
                                Path passwordFilePath,
                                String keyAlias,
                                String configuredKeystorePassword,
                                String configuredKeyPassword) {
        this.keystorePath = Objects.requireNonNull(keystorePath, "keystorePath cannot be null");
        this.passwordFilePath = passwordFilePath != null ? passwordFilePath : Paths.get(DEFAULT_PASSWORD_FILE_PATH);
        this.keyAlias = (keyAlias != null && !keyAlias.isBlank()) ? keyAlias : DEFAULT_KEY_ALIAS;
        this.configuredKeystorePassword = configuredKeystorePassword;
        this.configuredKeyPassword = configuredKeyPassword;
    }

    /**
     * Loads security configuration from an existing server.properties file.
     */
    public static ServerSecurityConfig loadFromProperties(Properties props) {
        String ksPathStr = props.getProperty("security.keystore_path", DEFAULT_KEYSTORE_PATH);
        String alias = props.getProperty("security.key_alias", DEFAULT_KEY_ALIAS);
        String ksPass = props.getProperty("security.keystore_password");
        String kPass = props.getProperty("security.key_password");

        return new ServerSecurityConfig(
                Paths.get(ksPathStr),
                Paths.get(DEFAULT_PASSWORD_FILE_PATH),
                alias,
                ksPass,
                kPass
        );
    }

    /**
     * Resolves the keystore password safely:
     * 1. If configured password is present and NOT a placeholder, use it.
     * 2. Else check local ignored password file (e.g. keys/keystore_password.txt).
     * 3. Else check environment variable ALGOVISUAL_KEYSTORE_PASSWORD.
     *
     * @return keystore password character array
     * @throws IllegalStateException if password cannot be resolved
     */
    public char[] resolveKeystorePassword() {
        if (configuredKeystorePassword != null && !configuredKeystorePassword.isBlank()
                && !isPlaceholder(configuredKeystorePassword)) {
            return configuredKeystorePassword.toCharArray();
        }

        // Try reading local password file
        if (Files.exists(passwordFilePath)) {
            try {
                String pass = Files.readString(passwordFilePath).trim();
                if (!pass.isEmpty()) {
                    return pass.toCharArray();
                }
            } catch (IOException ignored) {}
        }

        // Try environment variable
        String envPass = System.getenv("ALGOVISUAL_KEYSTORE_PASSWORD");
        if (envPass != null && !envPass.isBlank()) {
            return envPass.trim().toCharArray();
        }

        throw new IllegalStateException("Không thể xác định mật khẩu Keystore. " +
                "Vui lòng thiết lập cấu hình 'security.keystore_password', tạo file '" + passwordFilePath +
                "', hoặc biến môi trường ALGOVISUAL_KEYSTORE_PASSWORD.");
    }

    /**
     * Resolves key password. Falls back to keystore password if not specified.
     */
    public char[] resolveKeyPassword() {
        if (configuredKeyPassword != null && !configuredKeyPassword.isBlank()
                && !isPlaceholder(configuredKeyPassword)) {
            return configuredKeyPassword.toCharArray();
        }
        return resolveKeystorePassword();
    }

    private static boolean isPlaceholder(String s) {
        String lower = s.toLowerCase();
        return lower.contains("replace") || lower.contains("placeholder") || lower.contains("todo");
    }

    public Path getKeystorePath() {
        return keystorePath;
    }

    public Path getPasswordFilePath() {
        return passwordFilePath;
    }

    public String getKeyAlias() {
        return keyAlias;
    }

    @Override
    public String toString() {
        // SECURITY: Never print passwords or secrets
        return "ServerSecurityConfig[keystorePath=" + keystorePath + ", alias=" + keyAlias + "]";
    }
}
