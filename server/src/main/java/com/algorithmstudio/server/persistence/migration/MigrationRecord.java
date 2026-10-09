package com.algorithmstudio.server.persistence.migration;

import java.time.Instant;

/**
 * Record of an applied migration from the migration_history table.
 */
public record MigrationRecord(
        int installedRank,
        String version,
        String description,
        String type,
        String script,
        String checksum,
        String installedBy,
        Instant installedOn,
        int executionTimeMs,
        boolean success
) {}
