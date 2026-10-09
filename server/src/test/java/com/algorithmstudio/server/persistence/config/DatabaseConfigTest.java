package com.algorithmstudio.server.persistence.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

public class DatabaseConfigTest {

    @Test
    @DisplayName("Load valid database configuration with defaults")
    void testLoadValidConfig() {
        Properties props = new Properties();
        props.setProperty("db.user", "algovisual_app");
        props.setProperty("db.password", "secret_real_password_123");

        DatabaseConfig config = DatabaseConfig.loadFromProperties(props, "db.");
        assertEquals("127.0.0.1", config.getHost());
        assertEquals(5432, config.getPort());
        assertEquals("algovisual", config.getDatabaseName());
        assertEquals("algovisual_app", config.getUser());
        assertEquals(4, config.getMaxPoolSize());
        assertEquals(2, config.getMinIdle());
        assertEquals(5000, config.getConnectionTimeoutMs());
        assertEquals("public", config.getSchema());
    }

    @Test
    @DisplayName("Fail closed on missing password or user")
    void testFailClosedOnMissingCredentials() {
        Properties propsNoPass = new Properties();
        propsNoPass.setProperty("db.user", "algovisual_app");
        assertThrows(IllegalStateException.class, () -> DatabaseConfig.loadFromProperties(propsNoPass, "db."));

        Properties propsNoUser = new Properties();
        propsNoUser.setProperty("db.password", "secret");
        assertThrows(IllegalStateException.class, () -> DatabaseConfig.loadFromProperties(propsNoUser, "db."));
    }

    @Test
    @DisplayName("Fail closed on placeholder password")
    void testFailClosedOnPlaceholderPassword() {
        Properties props = new Properties();
        props.setProperty("db.user", "algovisual_app");
        props.setProperty("db.password", "replace_with_app_role_password");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> DatabaseConfig.loadFromProperties(props, "db."));
        assertTrue(ex.getMessage().contains("placeholder"));
    }

    @Test
    @DisplayName("toString() never exposes the password")
    void testToStringNeverExposesPassword() {
        Properties props = new Properties();
        props.setProperty("db.user", "algovisual_app");
        props.setProperty("db.password", "super_secret_never_leak_this");

        DatabaseConfig config = DatabaseConfig.loadFromProperties(props, "db.");
        String str = config.toString();

        assertFalse(str.contains("super_secret_never_leak_this"), "Password must not be revealed in toString()");
        assertTrue(str.contains("password=******"));
    }
}
