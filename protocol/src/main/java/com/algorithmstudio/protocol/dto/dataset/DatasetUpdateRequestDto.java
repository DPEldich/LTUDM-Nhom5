package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Payload for DATASET_UPDATE operation.
 */
public final class DatasetUpdateRequestDto implements Serializable {

    private final String idempotencyKey;
    private final String datasetId;
    private final int version;
    private final String title;
    private final String description;
    private final String visibility;
    private final String canonicalData;
    private final Map<String, Object> configMetadata;

    public DatasetUpdateRequestDto(
            String idempotencyKey,
            String datasetId,
            int version,
            String title,
            String description,
            String visibility,
            String canonicalData,
            Map<String, Object> configMetadata
    ) {
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey không được null.");
        this.datasetId = Objects.requireNonNull(datasetId, "datasetId không được null.");
        this.version = version;
        this.title = Objects.requireNonNull(title, "title không được null.");
        this.description = description != null ? description : "";
        this.visibility = Objects.requireNonNull(visibility, "visibility không được null.");
        this.canonicalData = Objects.requireNonNull(canonicalData, "canonicalData không được null.");
        this.configMetadata = configMetadata != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(configMetadata))
                : Collections.emptyMap();
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getDatasetId() {
        return datasetId;
    }

    public int getVersion() {
        return version;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getVisibility() {
        return visibility;
    }

    public String getCanonicalData() {
        return canonicalData;
    }

    public Map<String, Object> getConfigMetadata() {
        return configMetadata;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DatasetUpdateRequestDto that = (DatasetUpdateRequestDto) o;
        return version == that.version && idempotencyKey.equals(that.idempotencyKey)
                && datasetId.equals(that.datasetId) && title.equals(that.title)
                && description.equals(that.description) && visibility.equals(that.visibility)
                && canonicalData.equals(that.canonicalData) && configMetadata.equals(that.configMetadata);
    }

    @Override
    public int hashCode() {
        return Objects.hash(idempotencyKey, datasetId, version, title, description, visibility, canonicalData, configMetadata);
    }

    @Override
    public String toString() {
        return "DatasetUpdateRequestDto{datasetId='" + datasetId + "', version=" + version + ", title='" + title + "'}";
    }
}
