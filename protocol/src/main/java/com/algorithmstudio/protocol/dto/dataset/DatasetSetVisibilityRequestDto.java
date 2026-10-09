package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for DATASET_SET_VISIBILITY operation.
 */
public final class DatasetSetVisibilityRequestDto implements Serializable {

    private final String datasetId;
    private final int version;
    private final String visibility;

    public DatasetSetVisibilityRequestDto(String datasetId, int version, String visibility) {
        this.datasetId = Objects.requireNonNull(datasetId, "datasetId không được null.");
        this.version = version;
        this.visibility = Objects.requireNonNull(visibility, "visibility không được null.");
    }

    public String getDatasetId() {
        return datasetId;
    }

    public int getVersion() {
        return version;
    }

    public String getVisibility() {
        return visibility;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DatasetSetVisibilityRequestDto that = (DatasetSetVisibilityRequestDto) o;
        return version == that.version && datasetId.equals(that.datasetId) && visibility.equals(that.visibility);
    }

    @Override
    public int hashCode() {
        return Objects.hash(datasetId, version, visibility);
    }

    @Override
    public String toString() {
        return "DatasetSetVisibilityRequestDto{datasetId='" + datasetId + "', version=" + version + ", visibility='" + visibility + "'}";
    }
}
