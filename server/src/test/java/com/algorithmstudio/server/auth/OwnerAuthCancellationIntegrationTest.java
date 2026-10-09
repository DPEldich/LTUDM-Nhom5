package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.protocol.dto.auth.*;
import com.algorithmstudio.server.connection.ConnectionContext;
import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.persistence.repository.UserRepository;
import org.junit.jupiter.api.Test;
import java.net.*;
import java.nio.file.Paths;
import java.sql.*;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class OwnerAuthCancellationIntegrationTest {
    @Test void cancellationWhileProfileUpdateIsBlockedRollsBackItsWrite() throws Exception {
        var migration = DatabaseConfig.loadMigrationConfig(Paths.get("config/migration.properties"));
        var app = DatabaseConfig.loadServerConfig(Paths.get("config/server.properties"));
        String schema = "owner_auth_" + UUID.randomUUID().toString().replace("-", "");
        boolean created = false;
        var workers = Executors.newSingleThreadExecutor();
        try (var admin = migration.createConnection()) {
            try {
                try (var statement = admin.createStatement()) {
                    statement.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(schema));
                    created = true;
                }
                DatabaseMigrator.migrate(admin, schema, app.getUser());
                try (var pool = new DatabaseConnectionPool(app.withSchema(schema).withPoolSize(1, 3));
                     var listener = new ServerSocket(0);
                     var peer = new Socket("127.0.0.1", listener.getLocalPort());
                     var socket = listener.accept()) {
                    UUID session = UUID.randomUUID();
                    var channel = EncryptedChannel.forServer(socket, session,
                            new byte[32], new byte[32], new byte[4], new byte[4]);
                    var context = new ConnectionContext(session, channel, socket);
                    try {
                        var auth = new AuthService(pool);
                        auth.register(new RegisterRequestDto("owner_cancel", "FixturePassword123!", "Original Name", "Nam", null), context);
                        auth.login(new LoginRequestDto("owner_cancel", "FixturePassword123!"), context);
                        UUID user = context.getPrincipal().getUserId();
                        admin.setAutoCommit(false);
                        try (var statement = admin.prepareStatement("SELECT id FROM " + DatabaseMigrator.quoteIdentifier(schema) + ".users WHERE id=? FOR UPDATE")) {
                            statement.setObject(1, user);
                            try (var result = statement.executeQuery()) { assertTrue(result.next()); }
                        }
                        var lifecycle = context.tryBeginRpc(UUID.randomUUID().toString(), System.nanoTime() + TimeUnit.SECONDS.toNanos(10));
                        assertNotNull(lifecycle);
                        Future<?> update = workers.submit(() -> auth.updateProfile(
                                new ProfileUpdateRequestDto("Must Roll Back", "Nam", null), context));
                        boolean blocked = false;
                        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                        while (!blocked && System.nanoTime() < deadline) {
                            try (var statement = admin.createStatement()) { statement.execute("SELECT pg_stat_clear_snapshot()"); }
                            try (var statement = admin.prepareStatement("SELECT count(*) FROM pg_locks WHERE NOT granted AND locktype='transactionid' AND transactionid IN (SELECT transactionid FROM pg_locks WHERE pid=pg_backend_pid() AND locktype='transactionid' AND granted AND mode='ExclusiveLock')")) {
                                try (var result = statement.executeQuery()) { result.next(); blocked = result.getInt(1) > 0; }
                            }
                            if (!blocked) Thread.sleep(10);
                        }
                        assertTrue(blocked, "Update must actually be executing and waiting on the isolated user's row lock");
                        lifecycle.cancel();
                        admin.commit(); admin.setAutoCommit(true);
                        var failure = assertThrows(ExecutionException.class, () -> update.get(5, TimeUnit.SECONDS));
                        assertInstanceOf(InterruptedException.class, failure.getCause());
                        try (var connection = pool.getConnection()) {
                            assertEquals("Original Name", new UserRepository().findById(connection, user).orElseThrow().getFullName());
                        }
                    } finally {
                        if (!admin.getAutoCommit()) { admin.rollback(); admin.setAutoCommit(true); }
                        context.closeQuietly();
                        workers.shutdown();
                        if (!workers.awaitTermination(6, TimeUnit.SECONDS)) workers.shutdownNow();
                    }
                }
            } finally {
                if (!admin.getAutoCommit()) { admin.rollback(); admin.setAutoCommit(true); }
                if (created) try (var statement = admin.createStatement()) {
                    statement.execute("DROP SCHEMA " + DatabaseMigrator.quoteIdentifier(schema) + " CASCADE");
                }
            }
        } finally {
            workers.shutdownNow();
        }
    }
}
