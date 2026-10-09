package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for DATASET_DELETE operation.
 */
public final class DatasetDeleteRequestDto implements Serializable {

    private final String datasetId;

    public DatasetDeleteRequestDto(String datasetId) {
        this.datasetId = Objects.requireNonNull(datasetId, "datasetId không được null.");
    }

    public String getDatasetId() {
        return datasetId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DatasetDeleteRequestDto that = (DatasetDeleteRequestDto) o;
        return datasetId.equals(that.datasetId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(datasetId);
    }

    @Override
    public String toString() {
        return "DatasetDeleteRequestDto{datasetId='" + datasetId + "'}";
    }
}
