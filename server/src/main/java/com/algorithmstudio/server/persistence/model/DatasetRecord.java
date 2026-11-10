package com.algorithmstudio.server.persistence.model;

import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.ToNumberPolicy;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.time.Instant;
import java.util.*;

/**
 * Plain server record representing a persisted dataset in PostgreSQL.
 * PROTOCOL_V1 §9.2, OPERATION_SCHEMAS.md, DATASET-STAR-01.
 *
 * Invariants:
 * 1. Type is immutable (GRAPH or CPU).
 * 2. System seed datasets have owner_id == null and are readonly.
 * 3. Optimistic concurrency control via version > 0.
 * 4. Usage count non-negative; only incremented on successful DATASET_LOAD.
 * 5. Star count non-negative; star status relative to requester.
 */
public final class DatasetRecord {

    private static final Gson GSON = new GsonBuilder()
            .setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE)
            .create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {}.getType();

    private final UUID id;
    private final UUID ownerId;
    private final String ownerUsername;
    private final String type;
    private final String title;
    private final String description;
    private final String visibility;
    private final String canonicalData;
    private final String configMetadata;
    private final int version;
    private final long usageCount;
    private final Instant createdAt;
    private final Instant updatedAt;
    private final long starCount;
    private final boolean starredByMe;

    public DatasetRecord(
            UUID id,
            UUID ownerId,
            String ownerUsername,
            String type,
            String title,
            String description,
            String visibility,
            String canonicalData,
            String configMetadata,
            int version,
            long usageCount,
            Instant createdAt,
            Instant updatedAt
    ) {
        this(id, ownerId, ownerUsername, type, title, description, visibility, canonicalData, configMetadata, version, usageCount, createdAt, updatedAt, 0L, false);
    }

    public DatasetRecord(
            UUID id,
            UUID ownerId,
            String ownerUsername,
            String type,
            String title,
            String description,
            String visibility,
            String canonicalData,
            String configMetadata,
            int version,
            long usageCount,
            Instant createdAt,
            Instant updatedAt,
            long starCount,
            boolean starredByMe
    ) {
        this.id = Objects.requireNonNull(id, "id cannot be null");
        this.ownerId = ownerId; // null for system seed
        this.ownerUsername = ownerUsername;
        this.type = Objects.requireNonNull(type, "type cannot be null");
        if (!"GRAPH".equals(type) && !"CPU".equals(type)) {
            throw new IllegalArgumentException("Type không hợp lệ: " + type + " (chỉ chấp nhận 'GRAPH' hoặc 'CPU')");
        }
        this.title = Objects.requireNonNull(title, "title cannot be null");
        this.description = Objects.requireNonNull(description, "description cannot be null");
        this.visibility = Objects.requireNonNull(visibility, "visibility cannot be null");
        if (!"PRIVATE".equals(visibility) && !"PUBLIC".equals(visibility)) {
            throw new IllegalArgumentException("Visibility không hợp lệ: " + visibility + " (chỉ chấp nhận 'PRIVATE' hoặc 'PUBLIC')");
        }
        this.canonicalData = Objects.requireNonNull(canonicalData, "canonicalData cannot be null");
        this.configMetadata = Objects.requireNonNull(configMetadata, "configMetadata cannot be null");
        if (version <= 0) {
            throw new IllegalArgumentException("Version phải > 0: " + version);
        }
        this.version = version;
        if (usageCount < 0) {
            throw new IllegalArgumentException("UsageCount không được âm: " + usageCount);
        }
        this.usageCount = usageCount;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt cannot be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt cannot be null");
        if (starCount < 0) {
            throw new IllegalArgumentException("starCount không được âm: " + starCount);
        }
        this.starCount = starCount;
        this.starredByMe = starredByMe;
    }

    public boolean isSystemSeed() {
        return ownerId == null;
    }

    public boolean isOwnedBy(UUID userId) {
        return ownerId != null && ownerId.equals(userId);
    }

    public boolean isVisibleTo(UUID requesterId) {
        return "PUBLIC".equalsIgnoreCase(visibility) || (requesterId != null && isOwnedBy(requesterId));
    }

    public DatasetSummaryDto toSummaryDto(UUID requesterId) {
        boolean isOwner = requesterId != null && isOwnedBy(requesterId);
        return new DatasetSummaryDto(
                id.toString(),
                ownerId != null ? ownerId.toString() : null,
                ownerUsername,
                isOwner,
                type,
                title,
                description,
                visibility,
                version,
                usageCount,
                createdAt.toString(),
                updatedAt.toString(),
                starCount,
                starredByMe
        );
    }

    public DatasetDetailDto toDetailDto(UUID requesterId) {
        Map<String, Object> metadataMap;
        try {
            metadataMap = GSON.fromJson(configMetadata, MAP_TYPE);
            if (metadataMap == null) {
                metadataMap = Collections.emptyMap();
            }
        } catch (Exception e) {
            metadataMap = Collections.emptyMap();
        }

        return new DatasetDetailDto(
                toSummaryDto(requesterId),
                canonicalData,
                metadataMap
        );
    }

    public String toJsonPayload(UUID requesterId) {
        DatasetDetailDto dto = toDetailDto(requesterId);
        return GSON.toJson(dto);
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getOwnerUsername() {
        return ownerUsername;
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

    public String getConfigMetadata() {
        return configMetadata;
    }

    public int getVersion() {
        return version;
    }

    public long getUsageCount() {
        return usageCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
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
        DatasetRecord that = (DatasetRecord) o;
        return Objects.equals(id, that.id) && version == that.version;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, version);
    }

    @Override
    public String toString() {
        return "DatasetRecord{" +
                "id=" + id +
                ", ownerId=" + ownerId +
                ", ownerUsername='" + ownerUsername + '\'' +
                ", type='" + type + '\'' +
                ", title='" + title + '\'' +
                ", visibility='" + visibility + '\'' +
                ", version=" + version +
                ", usageCount=" + usageCount +
                ", starCount=" + starCount +
                ", starredByMe=" + starredByMe +
                ", createdAt=" + createdAt +
                ", updatedAt=" + updatedAt +
                '}';
    }
}
