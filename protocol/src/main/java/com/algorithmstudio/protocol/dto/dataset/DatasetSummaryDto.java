package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.Objects;

/**
 * Summary view of a dataset (PROTOCOL_V1 §9.2, OPERATION_SCHEMAS, DATASET-STAR-01).
 * Includes total starCount and user-relative starredByMe status.
 */
public final class DatasetSummaryDto implements Serializable {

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

    public DatasetSummaryDto(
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
            String updatedAt
    ) {
        this(id, ownerId, ownerUsername, isOwner, type, title, description, visibility, version, usageCount, createdAt, updatedAt, 0L, false);
    }

    public DatasetSummaryDto(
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
            boolean starredByMe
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

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DatasetSummaryDto that = (DatasetSummaryDto) o;
        return isOwner == that.isOwner && version == that.version && usageCount == that.usageCount
                && starCount == that.starCount && starredByMe == that.starredByMe
                && id.equals(that.id) && Objects.equals(ownerId, that.ownerId)
                && Objects.equals(ownerUsername, that.ownerUsername) && type.equals(that.type)
                && title.equals(that.title) && description.equals(that.description)
                && visibility.equals(that.visibility) && createdAt.equals(that.createdAt)
                && updatedAt.equals(that.updatedAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, ownerId, ownerUsername, isOwner, type, title, description, visibility, version, usageCount, createdAt, updatedAt, starCount, starredByMe);
    }

    @Override
    public String toString() {
        return "DatasetSummaryDto{id='" + id + "', type='" + type + "', title='" + title + "', visibility='" + visibility + "', version=" + version + ", starCount=" + starCount + ", starredByMe=" + starredByMe + '}';
    }
}
