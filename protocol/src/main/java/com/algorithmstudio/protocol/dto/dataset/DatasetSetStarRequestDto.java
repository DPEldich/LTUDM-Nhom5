package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.Objects;

/**
 * Request payload for DATASET_SET_STAR operation (DATASET-STAR-01).
 * Idempotent SET operation for user star preference on a visible dataset.
 */
public final class DatasetSetStarRequestDto implements Serializable {

    private final String datasetId;
    private final boolean starred;

    public DatasetSetStarRequestDto(String datasetId, boolean starred) {
        this.datasetId = Objects.requireNonNull(datasetId, "datasetId không được null.");
        this.starred = starred;
    }

    public String getDatasetId() {
        return datasetId;
    }

    public boolean isStarred() {
        return starred;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DatasetSetStarRequestDto that = (DatasetSetStarRequestDto) o;
        return starred == that.starred && datasetId.equals(that.datasetId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(datasetId, starred);
    }

    @Override
    public String toString() {
        return "DatasetSetStarRequestDto{datasetId='" + datasetId + "', starred=" + starred + '}';
    }
}
