package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Detailed representation of a dataset with normative flat summary fields,
 * canonical JSON data, config metadata, and star counts (DATASET-STAR-01).
 */
public final class DatasetDetailDto implements Serializable {

    private final String id;
    private final String ownerId;
    private final String ownerUsername;
    private final boolean isOwner;
    private final String type;
    private final String title;
    private final String description;
    private final String visibility;
    private final int version;
    private final long usageCount;
    private final String createdAt;
    private final String updatedAt;
    private final long starCount;
    private final boolean starredByMe;
    private final String canonicalData;
    private final Map<String, Object> configMetadata;

    public DatasetDetailDto(
            DatasetSummaryDto summary,
            String canonicalData,
            Map<String, Object> configMetadata
    ) {
        Objects.requireNonNull(summary, "summary không được null.");
        this.id = Objects.requireNonNull(summary.getId(), "id không được null.");
        this.ownerId = summary.getOwnerId();
        this.ownerUsername = summary.getOwnerUsername();
        this.isOwner = summary.isOwner();
        this.type = Objects.requireNonNull(summary.getType(), "type không được null.");
        this.title = Objects.requireNonNull(summary.getTitle(), "title không được null.");
        this.description = summary.getDescription() != null ? summary.getDescription() : "";
        this.visibility = Objects.requireNonNull(summary.getVisibility(), "visibility không được null.");
        this.version = summary.getVersion();
        this.usageCount = summary.getUsageCount();
        this.createdAt = Objects.requireNonNull(summary.getCreatedAt(), "createdAt không được null.");
        this.updatedAt = Objects.requireNonNull(summary.getUpdatedAt(), "updatedAt không được null.");
        this.starCount = summary.getStarCount();
        this.starredByMe = summary.isStarredByMe();
        this.canonicalData = Objects.requireNonNull(canonicalData, "canonicalData không được null.");
        this.configMetadata = configMetadata != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(configMetadata))
                : Collections.emptyMap();
    }

    public DatasetDetailDto(
            String id,
            String ownerId,
            String ownerUsername,
            boolean isOwner,
            String type,
            String title,
            String description,
            String visibility,
            int version,
            long usageCount,
            String createdAt,
            String updatedAt,
            String canonicalData,
            Map<String, Object> configMetadata
    ) {
        this(id, ownerId, ownerUsername, isOwner, type, title, description, visibility, version, usageCount, createdAt, updatedAt, 0L, false, canonicalData, configMetadata);
    }

    public DatasetDetailDto(
            String id,
            String ownerId,
            String ownerUsername,
            boolean isOwner,
            String type,
            String title,
            String description,
            String visibility,
            int version,
            long usageCount,
            String createdAt,
            String updatedAt,
            long starCount,
            boolean starredByMe,
            String canonicalData,
            Map<String, Object> configMetadata
    ) {
        this.id = Objects.requireNonNull(id, "id không được null.");
        this.ownerId = ownerId;
        this.ownerUsername = ownerUsername;
        this.isOwner = isOwner;
        this.type = Objects.requireNonNull(type, "type không được null.");
        this.title = Objects.requireNonNull(title, "title không được null.");
        this.description = description != null ? description : "";
        this.visibility = Objects.requireNonNull(visibility, "visibility không được null.");
        this.version = version;
        this.usageCount = usageCount;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt không được null.");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt không được null.");
        if (starCount < 0) {
            throw new IllegalArgumentException("starCount không được âm: " + starCount);
        }
        this.starCount = starCount;
        this.starredByMe = starredByMe;
        this.canonicalData = Objects.requireNonNull(canonicalData, "canonicalData không được null.");
        this.configMetadata = configMetadata != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(configMetadata))
                : Collections.emptyMap();
    }

    public DatasetSummaryDto getSummary() {
        return new DatasetSummaryDto(id, ownerId, ownerUsername, isOwner, type, title, description, visibility, version, usageCount, createdAt, updatedAt, starCount, starredByMe);
    }

    public String getId() {
        return id;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public String getOwnerUsername() {
        return ownerUsername;
    }

    public boolean isOwner() {
        return isOwner;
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

    public int getVersion() {
        return version;
    }

    public long getUsageCount() {
        return usageCount;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public long getStarCount() {
        return starCount;
    }

    public boolean isStarredByMe() {
        return starredByMe;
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
        DatasetDetailDto that = (DatasetDetailDto) o;
        return isOwner == that.isOwner &&
                version == that.version &&
                usageCount == that.usageCount &&
                starCount == that.starCount &&
                starredByMe == that.starredByMe &&
                Objects.equals(id, that.id) &&
                Objects.equals(ownerId, that.ownerId) &&
                Objects.equals(ownerUsername, that.ownerUsername) &&
                Objects.equals(type, that.type) &&
                Objects.equals(title, that.title) &&
                Objects.equals(description, that.description) &&
                Objects.equals(visibility, that.visibility) &&
                Objects.equals(createdAt, that.createdAt) &&
                Objects.equals(updatedAt, that.updatedAt) &&
                Objects.equals(canonicalData, that.canonicalData) &&
                Objects.equals(configMetadata, that.configMetadata);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, ownerId, ownerUsername, isOwner, type, title, description, visibility, version, usageCount, starCount, starredByMe, createdAt, updatedAt, canonicalData, configMetadata);
    }

    @Override
    public String toString() {
        return "DatasetDetailDto{id='" + id + "', type='" + type + "', title='" + title + "', version=" + version + ", starCount=" + starCount + ", starredByMe=" + starredByMe + "}";
    }
}
