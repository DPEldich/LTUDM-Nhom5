package com.algorithmstudio.server.persistence;

import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import static org.junit.jupiter.api.Assertions.*;

class OwnerMigrationTimeoutTest {
    @Test void failedTimeoutSetupStopsMigrationBeforeAnyDdl() {
        SQLException failure = new SQLException("Timeout setup failed", "08006");
        Connection connection = (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getAutoCommit")) return true;
                    if (method.getName().equals("createStatement")) throw failure;
                    throw new AssertionError("Migration continued after timeout setup failure: " + method.getName());
                });
        assertSame(failure, assertThrows(SQLException.class,
                () -> DatabaseMigrator.migrate(connection, "public", null)));
        assertSame(failure, assertThrows(SQLException.class,
                () -> DatabaseMigrator.getStatus(connection, "public")));
    }
}
