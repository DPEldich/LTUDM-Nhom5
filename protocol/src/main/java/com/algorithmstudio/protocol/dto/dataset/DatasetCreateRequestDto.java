package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Payload for DATASET_CREATE operation.
 */
public final class DatasetCreateRequestDto implements Serializable {

    private final String idempotencyKey;
    private final String type;
    private final String title;
    private final String description;
    private final String visibility;
    private final String canonicalData;
    private final Map<String, Object> configMetadata;

    public DatasetCreateRequestDto(
            String idempotencyKey,
            String type,
            String title,
            String description,
            String visibility,
            String canonicalData,
            Map<String, Object> configMetadata
    ) {
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey không được null.");
        this.type = Objects.requireNonNull(type, "type không được null.");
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

    public String getType() {
        return type;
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
        DatasetCreateRequestDto that = (DatasetCreateRequestDto) o;
        return idempotencyKey.equals(that.idempotencyKey) && type.equals(that.type) && title.equals(that.title)
                && description.equals(that.description) && visibility.equals(that.visibility)
                && canonicalData.equals(that.canonicalData) && configMetadata.equals(that.configMetadata);
    }

    @Override
    public int hashCode() {
        return Objects.hash(idempotencyKey, type, title, description, visibility, canonicalData, configMetadata);
    }

    @Override
    public String toString() {
        return "DatasetCreateRequestDto{title='" + title + "', type='" + type + "', visibility='" + visibility + "'}";
    }
}
