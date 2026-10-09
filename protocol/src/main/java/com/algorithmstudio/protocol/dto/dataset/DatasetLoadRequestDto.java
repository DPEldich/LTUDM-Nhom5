package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for DATASET_LOAD operation.
 * Requires an idempotencyKey to guarantee exactly-once usage counting.
 */
public final class DatasetLoadRequestDto implements Serializable {

    private final String datasetId;
    private final String idempotencyKey;

    public DatasetLoadRequestDto(String datasetId, String idempotencyKey) {
        this.datasetId = Objects.requireNonNull(datasetId, "datasetId không được null.");
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey không được null.");
    }

    public String getDatasetId() {
        return datasetId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DatasetLoadRequestDto that = (DatasetLoadRequestDto) o;
        return datasetId.equals(that.datasetId) && idempotencyKey.equals(that.idempotencyKey);
    }

    @Override
    public int hashCode() {
        return Objects.hash(datasetId, idempotencyKey);
    }

    @Override
    public String toString() {
        return "DatasetLoadRequestDto{datasetId='" + datasetId + "', idempotencyKey='" + idempotencyKey + "'}";
    }
}
