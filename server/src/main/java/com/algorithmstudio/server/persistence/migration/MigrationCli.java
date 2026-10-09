package com.algorithmstudio.server.persistence.migration;

import com.algorithmstudio.server.persistence.config.DatabaseConfig;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.util.List;

/**
 * CLI tool to execute or inspect database migrations.
 * PROTOCOL_V1 §6.2, BE-05 requirements.
 *
 * Invariants:
 * 1. Reads credentials ONLY from local config file; never takes password as CLI argument.
 * 2. Never prints passwords or secrets in logs, reports, or console output.
 * 3. Fails closed if config is missing or unconfigured.
 */
public final class MigrationCli {

    public static void main(String[] args) {
        Path configPath = Paths.get("config/migration.properties");
        String schema = "public";
        String appRole = "algovisual_app";
        String command = "migrate";

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("--config".equals(arg) && i + 1 < args.length) {
                configPath = Paths.get(args[++i]);
            } else if ("--schema".equals(arg) && i + 1 < args.length) {
                schema = args[++i];
            } else if ("--app-role".equals(arg) && i + 1 < args.length) {
                appRole = args[++i];
            } else if ("status".equalsIgnoreCase(arg) || "info".equalsIgnoreCase(arg)) {
                command = "status";
            } else if ("migrate".equalsIgnoreCase(arg)) {
                command = "migrate";
            }
        }

        System.out.println("=== AlgoVisual Database Migration Tool ===");
        System.out.println("Config: " + configPath.toAbsolutePath());
        System.out.println("Target Schema: " + schema);
        System.out.println("App Role: " + appRole);
        System.out.println("Command: " + command);
        System.out.println("===========================================");

        DatabaseConfig config;
        try {
            config = DatabaseConfig.loadMigrationConfig(configPath);
        } catch (Exception e) {
            System.err.println("[FATAL] Không thể tải cấu hình migration: " + e.getMessage());
            System.exit(1);
            return;
        }

        try (Connection conn = config.createConnection()) {

            if ("status".equalsIgnoreCase(command)) {
                List<DatabaseMigrator.MigrationStatus> statuses = DatabaseMigrator.getStatus(conn, schema);
                System.out.printf("%-10s %-20s %-12s %-10s %s%n", "Version", "Description", "Applied", "Checksum", "Installed On");
                System.out.println("--------------------------------------------------------------------------------");
                for (DatabaseMigrator.MigrationStatus s : statuses) {
                    String checksumShort = s.checksum() != null && s.checksum().length() >= 8
                            ? s.checksum().substring(0, 8) + "..."
                            : "N/A";
                    System.out.printf("%-10s %-20s %-12s %-10s %s%n",
                            "V" + s.version(),
                            s.description(),
                            s.applied() ? "YES" : "PENDING",
                            checksumShort,
                            s.installedOn() != null ? s.installedOn().toString() : "-"
                    );
                }
            } else {
                int applied = DatabaseMigrator.migrate(conn, schema, appRole);
                System.out.println("[SUCCESS] Migration hoàn tất thành công! Số lượng script đã áp dụng: " + applied);
            }
        } catch (Exception e) {
            System.err.println("[FATAL] Quá trình migration thất bại: " + e.getMessage());
            System.exit(1);
        }
    }
}
