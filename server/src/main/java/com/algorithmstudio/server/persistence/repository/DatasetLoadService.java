package com.algorithmstudio.server.persistence.repository;

import com.algorithmstudio.server.persistence.exception.RepositoryConflictException;
import com.algorithmstudio.server.persistence.exception.RepositoryForbiddenException;
import com.algorithmstudio.server.persistence.exception.RepositoryNotFoundException;
import com.algorithmstudio.server.persistence.model.DatasetRecord;
import com.algorithmstudio.server.persistence.model.IdempotencyRecord;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Service orchestrating DATASET_LOAD and mutation idempotency in atomic PostgreSQL transactions.
 * PROTOCOL_V1 §8.2, §9, OPERATION_SCHEMAS.md.
 *
 * Invariants:
 * 1. Transaction-scoped advisory lock pg_advisory_xact_lock(user, op, key) serializes concurrent claims.
 * 2. 24h TTL enforced on lookup: expired records reject reuse with CONFLICT (new intent required).
 * 3. Event insert + usage increment + idempotency record are executed in a single atomic commit.
 * 4. Cached replay checks current access and existence (denies if deleted or made private by owner).
 * 5. Matching key with different payload/digest or target datasetId raises CONFLICT.
 * 6. User isolation: keys are scoped per (user_id, operation, idempotency_key).
 * 7. Cached JSON corruption fails closed (never falls back to current row).
 * 8. Mandatory timestamps and operation status are strictly bound and verified.
 */
public final class DatasetLoadService {

    public static final String OP_LOAD = "DATASET_LOAD";
    public static final String OP_CREATE = "DATASET_CREATE";
    public static final String OP_UPDATE = "DATASET_UPDATE";
    public static final long DEFAULT_TTL_SECONDS = 86400L; // 24 hours

    private static final Gson GSON = new Gson();

    private final DatabaseConnectionPool pool;
    private final DatasetRepository datasetRepo;
    private final DatasetLoadRepository loadRepo;
    private final IdempotencyRepository idemRepo;

    public DatasetLoadService(
            DatabaseConnectionPool pool,
            DatasetRepository datasetRepo,
            DatasetLoadRepository loadRepo,
            IdempotencyRepository idemRepo
    ) {
        this.pool = Objects.requireNonNull(pool, "pool cannot be null");
        this.datasetRepo = Objects.requireNonNull(datasetRepo, "datasetRepo cannot be null");
        this.loadRepo = Objects.requireNonNull(loadRepo, "loadRepo cannot be null");
        this.idemRepo = Objects.requireNonNull(idemRepo, "idemRepo cannot be null");
    }

    public DatasetRecord loadDataset(
            UUID userId,
            UUID datasetId,
            String idempotencyKey,
            String payloadDigest
    ) throws SQLException {
        Objects.requireNonNull(userId, "userId cannot be null");
        Objects.requireNonNull(datasetId, "datasetId cannot be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey cannot be null");
        Objects.requireNonNull(payloadDigest, "payloadDigest cannot be null");

        long lockId = computeLockKey(userId, OP_LOAD, idempotencyKey);

        return pool.executeInTransaction(conn -> {
            acquireTransactionAdvisoryLock(conn, lockId);

            // 1. Lock and check idempotency record
            Optional<IdempotencyRecord> existingIdem = idemRepo.findForUpdate(conn, userId, OP_LOAD, idempotencyKey);

            if (existingIdem.isPresent()) {
                IdempotencyRecord cached = existingIdem.get();

                // 24h TTL enforcement on lookup
                if (cached.getExpiresAt().isBefore(Instant.now())) {
                    throw new RepositoryConflictException(
                            "Khóa idempotency '" + idempotencyKey + "' đã hết hạn lưu trữ (24h) và không thể tái sử dụng. Vui lòng sinh khóa mới."
                    );
                }

                if (!"OK".equalsIgnoreCase(cached.getStatusCode())) {
                    throw new RepositoryConflictException(
                            "Idempotency record có trạng thái không hợp lệ: " + cached.getStatusCode()
                    );
                }

                // Validate payload digest
                if (!cached.getPayloadDigest().equalsIgnoreCase(payloadDigest)) {
                    throw new RepositoryConflictException(
                            "Xung đột Idempotency: idempotency_key '" + idempotencyKey +
                                    "' đã được sử dụng cho một payload khác."
                    );
                }

                // Deserialize cached snapshot strictly (fail-closed, no fallback)
                DatasetRecord cachedRecord = deserializeCachedDataset(cached.getResponsePayload());

                // Target dataset binding: must match datasetId even if same server digest passed
                if (!cachedRecord.getId().equals(datasetId)) {
                    throw new RepositoryConflictException(
                            "Xung đột Idempotency: idempotency_key '" + idempotencyKey +
                                    "' gắn với dataset ID khác (" + cachedRecord.getId() + " != " + datasetId + ")."
                    );
                }

                // Validate CURRENT access rights before returning cached replay
                Optional<DatasetRecord> currentDatasetOpt = datasetRepo.findById(conn, datasetId);
                if (currentDatasetOpt.isEmpty()) {
                    throw new RepositoryNotFoundException("Dataset đã bị xóa hoặc không còn tồn tại trong hệ thống.");
                }

                DatasetRecord currentDataset = currentDatasetOpt.get();
                if (!currentDataset.isVisibleTo(userId)) {
                    throw new RepositoryForbiddenException(
                            "Dataset hiện đã chuyển sang chế độ riêng tư (PRIVATE) bởi người sở hữu. Từ chối phát lại."
                    );
                }

                // Replay original cached snapshot without incrementing usage count!
                return cachedRecord;
            }

            // 2. First-time load: Validate current access
            Optional<DatasetRecord> datasetOpt = datasetRepo.findById(conn, datasetId);
            if (datasetOpt.isEmpty()) {
                throw new RepositoryNotFoundException("Không tìm thấy dataset ID: " + datasetId);
            }

            DatasetRecord dataset = datasetOpt.get();
            if (!dataset.isVisibleTo(userId)) {
                throw new RepositoryForbiddenException("Bạn không có quyền truy cập dataset riêng tư này.");
            }

            // 3. Check for expired idempotency key that still has load_event constraint
            if (loadRepo.hasLoadEvent(conn, datasetId, userId, idempotencyKey)) {
                throw new RepositoryConflictException(
                        "Khóa idempotency '" + idempotencyKey +
                                "' đã hết hạn lưu trữ (24h) và không thể tái sử dụng. Vui lòng sinh khóa mới."
                );
            }

            // 4. Record event
            loadRepo.recordLoadEvent(conn, datasetId, userId, idempotencyKey);

            // 5. Increment usage count
            long newUsage = datasetRepo.incrementUsageCount(conn, datasetId);

            DatasetRecord snapshot = new DatasetRecord(
                    dataset.getId(),
                    dataset.getOwnerId(),
                    dataset.getOwnerUsername(),
                    dataset.getType(),
                    dataset.getTitle(),
                    dataset.getDescription(),
                    dataset.getVisibility(),
                    dataset.getCanonicalData(),
                    dataset.getConfigMetadata(),
                    dataset.getVersion(),
                    newUsage,
                    dataset.getCreatedAt(),
                    dataset.getUpdatedAt()
            );

            // 6. Record idempotency with 24h retention
            IdempotencyRecord newIdem = IdempotencyRecord.createWithTtl(
                    userId,
                    OP_LOAD,
                    idempotencyKey,
                    payloadDigest,
                    snapshot.toJsonPayload(userId),
                    "OK",
                    DEFAULT_TTL_SECONDS
            );
            idemRepo.record(conn, newIdem);

            return snapshot;
        });
    }

    public DatasetRecord createDatasetIdempotent(
            UUID userId,
            String idempotencyKey,
            String payloadDigest,
            String type,
            String title,
            String description,
            String visibility,
            String canonicalData,
            String configMetadata
    ) throws SQLException {
        Objects.requireNonNull(userId, "userId cannot be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey cannot be null");
        Objects.requireNonNull(payloadDigest, "payloadDigest cannot be null");

        long lockId = computeLockKey(userId, OP_CREATE, idempotencyKey);

        return pool.executeInTransaction(conn -> {
            acquireTransactionAdvisoryLock(conn, lockId);

            Optional<IdempotencyRecord> existingIdem = idemRepo.findForUpdate(conn, userId, OP_CREATE, idempotencyKey);
            if (existingIdem.isPresent()) {
                IdempotencyRecord cached = existingIdem.get();

                if (cached.getExpiresAt().isBefore(Instant.now())) {
                    throw new RepositoryConflictException(
                            "Khóa idempotency '" + idempotencyKey + "' đã hết hạn lưu trữ (24h). Vui lòng cung cấp khóa mới."
                    );
                }
                if (!"OK".equalsIgnoreCase(cached.getStatusCode())) {
                    throw new RepositoryConflictException(
                            "Idempotency record có trạng thái không hợp lệ: " + cached.getStatusCode()
                    );
                }
                if (!cached.getPayloadDigest().equalsIgnoreCase(payloadDigest)) {
                    throw new RepositoryConflictException(
                            "Xung đột Idempotency: idempotency_key '" + idempotencyKey + "' đã được sử dụng với payload khác."
                    );
                }

                DatasetRecord cachedRecord = deserializeCachedDataset(cached.getResponsePayload());
                // Re-check current existence & access
                Optional<DatasetRecord> currentDatasetOpt = datasetRepo.findById(conn, cachedRecord.getId());
                if (currentDatasetOpt.isEmpty()) {
                    throw new RepositoryNotFoundException("Dataset đã tạo trước đó đã bị xóa. Không thể phát lại từ cache.");
                }
                DatasetRecord current = currentDatasetOpt.get();
                if (!current.isVisibleTo(userId)) {
                    throw new RepositoryForbiddenException("Dataset đã tạo không còn quyền truy cập.");
                }
                return cachedRecord;
            }

            DatasetRecord created = datasetRepo.create(
                    conn,
                    userId,
                    type,
                    title,
                    description,
                    visibility,
                    canonicalData,
                    configMetadata
            );

            IdempotencyRecord newIdem = IdempotencyRecord.createWithTtl(
                    userId,
                    OP_CREATE,
                    idempotencyKey,
                    payloadDigest,
                    created.toJsonPayload(userId),
                    "OK",
                    DEFAULT_TTL_SECONDS
            );
            idemRepo.record(conn, newIdem);

            return created;
        });
    }

    public DatasetRecord updateDatasetIdempotent(
            UUID userId,
            String idempotencyKey,
            String payloadDigest,
            UUID datasetId,
            int expectedVersion,
            String title,
            String description,
            String visibility,
            String canonicalData,
            String configMetadata
    ) throws SQLException {
        Objects.requireNonNull(userId, "userId cannot be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey cannot be null");
        Objects.requireNonNull(payloadDigest, "payloadDigest cannot be null");
        Objects.requireNonNull(datasetId, "datasetId cannot be null");

        long lockId = computeLockKey(userId, OP_UPDATE, idempotencyKey);

        return pool.executeInTransaction(conn -> {
            acquireTransactionAdvisoryLock(conn, lockId);

            Optional<IdempotencyRecord> existingIdem = idemRepo.findForUpdate(conn, userId, OP_UPDATE, idempotencyKey);
            if (existingIdem.isPresent()) {
                IdempotencyRecord cached = existingIdem.get();

                if (cached.getExpiresAt().isBefore(Instant.now())) {
                    throw new RepositoryConflictException(
                            "Khóa idempotency '" + idempotencyKey + "' đã hết hạn lưu trữ (24h). Vui lòng cung cấp khóa mới."
                    );
                }
                if (!"OK".equalsIgnoreCase(cached.getStatusCode())) {
                    throw new RepositoryConflictException(
                            "Idempotency record có trạng thái không hợp lệ: " + cached.getStatusCode()
                    );
                }
                if (!cached.getPayloadDigest().equalsIgnoreCase(payloadDigest)) {
                    throw new RepositoryConflictException(
                            "Xung đột Idempotency: idempotency_key '" + idempotencyKey + "' đã được sử dụng với payload khác."
                    );
                }

                DatasetRecord cachedRecord = deserializeCachedDataset(cached.getResponsePayload());
                // Verify target datasetId binding
                if (!cachedRecord.getId().equals(datasetId)) {
                    throw new RepositoryConflictException(
                            "Xung đột Idempotency: idempotency_key gắn với dataset ID khác (" + cachedRecord.getId() + " != " + datasetId + ")."
                    );
                }
                // Verify owner still authorized and dataset not deleted
                Optional<DatasetRecord> currentDatasetOpt = datasetRepo.findById(conn, datasetId);
                if (currentDatasetOpt.isEmpty()) {
                    throw new RepositoryNotFoundException("Dataset đã cập nhật trước đó đã bị xóa. Không thể phát lại từ cache.");
                }
                DatasetRecord current = currentDatasetOpt.get();
                if (!current.isOwnedBy(userId)) {
                    throw new RepositoryForbiddenException("Bạn không còn quyền sở hữu đối với dataset này.");
                }
                return cachedRecord;
            }

            DatasetRecord updated = datasetRepo.update(
                    conn,
                    userId,
                    datasetId,
                    expectedVersion,
                    title,
                    description,
                    visibility,
                    canonicalData,
                    configMetadata
            );

            IdempotencyRecord newIdem = IdempotencyRecord.createWithTtl(
                    userId,
                    OP_UPDATE,
                    idempotencyKey,
                    payloadDigest,
                    updated.toJsonPayload(userId),
                    "OK",
                    DEFAULT_TTL_SECONDS
            );
            idemRepo.record(conn, newIdem);

            return updated;
        });
    }

    private static long computeLockKey(UUID userId, String operation, String idempotencyKey) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String raw = userId.toString() + ":" + operation + ":" + idempotencyKey;
            byte[] hash = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(hash).getLong();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 không khả dụng", e);
        }
    }

    private static void acquireTransactionAdvisoryLock(Connection conn, long lockId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT pg_advisory_xact_lock(?)")) {
            ps.setLong(1, lockId);
            ps.execute();
        }
    }

    private DatasetRecord deserializeCachedDataset(String responsePayload) {
        Objects.requireNonNull(responsePayload, "responsePayload cannot be null");
        try {
            JsonObject obj = JsonParser.parseString(responsePayload).getAsJsonObject();

            // 1. Required id (UUID)
            if (!obj.has("id") || !obj.get("id").isJsonPrimitive() || !obj.get("id").getAsJsonPrimitive().isString()) {
                throw new IllegalStateException("Cached JSON thiếu trường bắt buộc 'id' hoặc không phải chuỗi");
            }
            UUID id = UUID.fromString(obj.get("id").getAsString());

            // 2. Nullable ownerId / ownerUsername (legitimately null for seeds)
            UUID ownerId = null;
            if (obj.has("ownerId") && !obj.get("ownerId").isJsonNull()) {
                if (!obj.get("ownerId").isJsonPrimitive() || !obj.get("ownerId").getAsJsonPrimitive().isString()) {
                    throw new IllegalStateException("Cached JSON trường 'ownerId' không phải chuỗi UUID hợp lệ");
                }
                ownerId = UUID.fromString(obj.get("ownerId").getAsString());
            }

            String ownerUsername = null;
            if (obj.has("ownerUsername") && !obj.get("ownerUsername").isJsonNull()) {
                if (!obj.get("ownerUsername").isJsonPrimitive() || !obj.get("ownerUsername").getAsJsonPrimitive().isString()) {
                    throw new IllegalStateException("Cached JSON trường 'ownerUsername' không phải chuỗi hợp lệ");
                }
                ownerUsername = obj.get("ownerUsername").getAsString();
            }

            // 3. Required type ("GRAPH" or "CPU")
            if (!obj.has("type") || !obj.get("type").isJsonPrimitive() || !obj.get("type").getAsJsonPrimitive().isString()) {
                throw new IllegalStateException("Cached JSON thiếu trường bắt buộc 'type'");
            }
            String type = obj.get("type").getAsString();
            if (!"GRAPH".equals(type) && !"CPU".equals(type)) {
                throw new IllegalStateException("Cached JSON trường 'type' không hợp lệ: " + type);
            }

            // 4. Required title
            if (!obj.has("title") || !obj.get("title").isJsonPrimitive() || !obj.get("title").getAsJsonPrimitive().isString()) {
                throw new IllegalStateException("Cached JSON thiếu trường bắt buộc 'title'");
            }
            String title = obj.get("title").getAsString();

            // 5. Required description (string, no defaulting)
            if (!obj.has("description") || !obj.get("description").isJsonPrimitive() || !obj.get("description").getAsJsonPrimitive().isString()) {
                throw new IllegalStateException("Cached JSON thiếu trường bắt buộc 'description'");
            }
            String description = obj.get("description").getAsString();

            // 6. Required visibility ("PUBLIC" or "PRIVATE")
            if (!obj.has("visibility") || !obj.get("visibility").isJsonPrimitive() || !obj.get("visibility").getAsJsonPrimitive().isString()) {
                throw new IllegalStateException("Cached JSON thiếu trường bắt buộc 'visibility'");
            }
            String visibility = obj.get("visibility").getAsString();
            if (!"PRIVATE".equals(visibility) && !"PUBLIC".equals(visibility)) {
                throw new IllegalStateException("Cached JSON trường 'visibility' không hợp lệ: " + visibility);
            }

            // 7. Required canonicalData (string)
            if (!obj.has("canonicalData") || !obj.get("canonicalData").isJsonPrimitive() || !obj.get("canonicalData").getAsJsonPrimitive().isString()) {
                throw new IllegalStateException("Cached JSON thiếu trường bắt buộc 'canonicalData'");
            }
            String canonicalData = obj.get("canonicalData").getAsString();

            // 8. Required configMetadata (must be JSON object, no defaulting, no lossy coercion)
            if (!obj.has("configMetadata") || !obj.get("configMetadata").isJsonObject()) {
                throw new IllegalStateException("Cached JSON thiếu trường bắt buộc 'configMetadata' hoặc không phải là JSON object");
            }
            String configMetadata = GSON.toJson(obj.get("configMetadata").getAsJsonObject());

            // 9. Required version (int > 0)
            if (!obj.has("version") || !obj.get("version").isJsonPrimitive() || !obj.get("version").getAsJsonPrimitive().isNumber()) {
                throw new IllegalStateException("Cached JSON thiếu trường bắt buộc 'version' hoặc không phải số");
            }
            int version = obj.get("version").getAsBigDecimal().intValueExact();
            if (version <= 0) {
                throw new IllegalStateException("Cached JSON trường 'version' ngoài phạm vi hợp lệ: " + version);
            }

            // 10. Required usageCount (long >= 0)
            if (!obj.has("usageCount") || !obj.get("usageCount").isJsonPrimitive() || !obj.get("usageCount").getAsJsonPrimitive().isNumber()) {
                throw new IllegalStateException("Cached JSON thiếu trường bắt buộc 'usageCount' hoặc không phải số");
            }
            long usageCount = obj.get("usageCount").getAsBigDecimal().longValueExact();
            if (usageCount < 0) {
                throw new IllegalStateException("Cached JSON trường 'usageCount' không được âm: " + usageCount);
            }

            // 11. Required timestamps (createdAt, updatedAt)
            if (!obj.has("createdAt") || !obj.get("createdAt").isJsonPrimitive() || !obj.get("createdAt").getAsJsonPrimitive().isString() ||
                !obj.has("updatedAt") || !obj.get("updatedAt").isJsonPrimitive() || !obj.get("updatedAt").getAsJsonPrimitive().isString()) {
                throw new IllegalStateException("Cached JSON thiếu timestamps bắt buộc ('createdAt' hoặc 'updatedAt')");
            }

            Instant createdAt = Instant.parse(obj.get("createdAt").getAsString());
            Instant updatedAt = Instant.parse(obj.get("updatedAt").getAsString());

            return new DatasetRecord(
                    id,
                    ownerId,
                    ownerUsername,
                    type,
                    title,
                    description,
                    visibility,
                    canonicalData,
                    configMetadata,
                    version,
                    usageCount,
                    createdAt,
                    updatedAt
            );
        } catch (Exception e) {
            throw new IllegalStateException("Dữ liệu cache JSON bị hỏng hoặc không hợp lệ: " + e.getMessage(), e);
        }
    }
}
