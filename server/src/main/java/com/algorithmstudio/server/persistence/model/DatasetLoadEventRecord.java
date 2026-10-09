package com.algorithmstudio.server.persistence.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Audit record of a DATASET_LOAD execution.
 * PROTOCOL_V1 §9.3.
 */
public final class DatasetLoadEventRecord {

    private final UUID id;
    private final UUID datasetId;
    private final UUID userId;
    private final String idempotencyKey;
    private final Instant loadedAt;

    public DatasetLoadEventRecord(
            UUID id,
            UUID datasetId,
            UUID userId,
            String idempotencyKey,
            Instant loadedAt
    ) {
        this.id = id;
        this.datasetId = Objects.requireNonNull(datasetId, "datasetId cannot be null");
        this.userId = Objects.requireNonNull(userId, "userId cannot be null");
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey cannot be null");
        this.loadedAt = loadedAt != null ? loadedAt : Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getDatasetId() {
        return datasetId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Instant getLoadedAt() {
        return loadedAt;
    }

    @Override
    public String toString() {
        return "DatasetLoadEventRecord[datasetId=" + datasetId +
                ", userId=" + userId + ", idempotencyKey=" + idempotencyKey +
                ", loadedAt=" + loadedAt + "]";
    }
}
