package com.algorithmstudio.server.persistence.pool;

import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bounded database connection pool backed by HikariCP.
 * PROTOCOL_V1 §6.2, BE-05 requirements.
 *
 * Invariants:
 * 1. Bounded acquire timeout and pool size (max 4 connections in production).
 * 2. Idempotent AutoCloseable shutdown.
 * 3. executeInTransaction rolls back on any failure and restores autoCommit before return.
 */
public final class DatabaseConnectionPool implements AutoCloseable {

    private final DatabaseConfig config;
    private final HikariDataSource dataSource;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public DatabaseConnectionPool(DatabaseConfig config) {
        this.config = Objects.requireNonNull(config, "DatabaseConfig cannot be null");

        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(config.toJdbcUrl());
        hikariConfig.setUsername(config.getUser());

        char[] pass = config.getPassword();
        try {
            hikariConfig.setPassword(new String(pass));
        } finally {
            Arrays.fill(pass, '\0');
        }

        hikariConfig.setMaximumPoolSize(config.getMaxPoolSize());
        hikariConfig.setMinimumIdle(config.getMinIdle());
        hikariConfig.setConnectionTimeout(config.getConnectionTimeoutMs());
        hikariConfig.setIdleTimeout(config.getIdleTimeoutMs());
        hikariConfig.setMaxLifetime(config.getMaxLifetimeMs());
        hikariConfig.setPoolName("AlgoVisual-Pool-" + config.getUser());
        hikariConfig.setSchema(config.getSchema());

        // Performance & safety settings for PostgreSQL JDBC
        hikariConfig.addDataSourceProperty("ApplicationName", "AlgoVisual-" + config.getUser());
        hikariConfig.addDataSourceProperty("reWriteBatchedInserts", "true");

        // Finite backend timeout settings
        hikariConfig.addDataSourceProperty("connectTimeout", String.valueOf(config.getConnectTimeoutSeconds()));
        hikariConfig.addDataSourceProperty("socketTimeout", String.valueOf(config.getSocketTimeoutSeconds()));
        hikariConfig.addDataSourceProperty("options",
                "-c statement_timeout=" + config.getStatementTimeoutMs() +
                " -c lock_timeout=" + config.getLockTimeoutMs());

        this.dataSource = new HikariDataSource(hikariConfig);
    }

    public Connection getConnection() throws SQLException {
        if (closed.get()) {
            throw new SQLException("DatabaseConnectionPool đã bị đóng.");
        }
        Connection conn = dataSource.getConnection();
        try {
            if (config.getSchema() != null && !config.getSchema().isBlank()) {
                conn.setSchema(config.getSchema());
            }
            return conn;
        } catch (SQLException e) {
            try {
                conn.close();
            } catch (SQLException closeEx) {
                e.addSuppressed(closeEx);
            }
            throw e;
        }
    }

    public <T> T executeInTransaction(TransactionCallback<T> callback) throws SQLException {
        Objects.requireNonNull(callback, "callback cannot be null");
        try (Connection conn = getConnection()) {
            boolean origAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            boolean rollbackFailed = false;
            try {
                T result = callback.doInTransaction(conn);
                conn.commit();
                return result;
            } catch (Throwable t) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    rollbackFailed = true;
                    t.addSuppressed(rollbackEx);
                    try {
                        dataSource.evictConnection(conn);
                    } catch (Throwable evictEx) {
                        t.addSuppressed(evictEx);
                    }
                }
                if (t instanceof SQLException sqle) {
                    throw sqle;
                }
                if (t instanceof RuntimeException re) {
                    throw re;
                }
                if (t instanceof Error err) {
                    throw err;
                }
                throw new SQLException("Lỗi thực thi transaction: " + t.getMessage(), t);
            } finally {
                if (!rollbackFailed) {
                    try {
                        conn.setAutoCommit(origAutoCommit);
                    } catch (SQLException autoCommitEx) {
                        try {
                            dataSource.evictConnection(conn);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        }
    }

    public boolean isClosed() {
        return closed.get();
    }

    public DatabaseConfig getConfig() {
        return config;
    }

    public int getActiveConnections() {
        return dataSource.getHikariPoolMXBean() != null
                ? dataSource.getHikariPoolMXBean().getActiveConnections()
                : -1;
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            try {
                dataSource.close();
            } catch (Exception ignored) {
            }
        }
    }
}
