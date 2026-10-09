package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for DATASET_GET operation.
 */
public final class DatasetGetRequestDto implements Serializable {

    private final String datasetId;

    public DatasetGetRequestDto(String datasetId) {
        this.datasetId = Objects.requireNonNull(datasetId, "datasetId không được null.");
    }

    public String getDatasetId() {
        return datasetId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DatasetGetRequestDto that = (DatasetGetRequestDto) o;
        return datasetId.equals(that.datasetId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(datasetId);
    }

    @Override
    public String toString() {
        return "DatasetGetRequestDto{datasetId='" + datasetId + "'}";
    }
}
