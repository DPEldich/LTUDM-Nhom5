package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.Objects;

/**
 * Authoritative response payload for DATASET_SET_STAR operation (DATASET-STAR-01).
 * Returns confirmed dataset ID, user star status, and current total star count.
 */
public final class DatasetSetStarResponseDto implements Serializable {

    private final String datasetId;
    private final boolean starred;
    private final long starCount;

    public DatasetSetStarResponseDto(String datasetId, boolean starred, long starCount) {
        this.datasetId = Objects.requireNonNull(datasetId, "datasetId không được null.");
        this.starred = starred;
        if (starCount < 0) {
            throw new IllegalArgumentException("starCount không được âm: " + starCount);
        }
        this.starCount = starCount;
    }

    public String getDatasetId() {
        return datasetId;
    }

    public boolean isStarred() {
        return starred;
    }

    public long getStarCount() {
        return starCount;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DatasetSetStarResponseDto that = (DatasetSetStarResponseDto) o;
        return starred == that.starred && starCount == that.starCount && datasetId.equals(that.datasetId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(datasetId, starred, starCount);
    }

    @Override
    public String toString() {
        return "DatasetSetStarResponseDto{datasetId='" + datasetId + "', starred=" + starred + ", starCount=" + starCount + '}';
    }
}
