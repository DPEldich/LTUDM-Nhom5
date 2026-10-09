package com.algorithmstudio.server.persistence.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Cached idempotency record stored in PostgreSQL.
 * PROTOCOL_V1 §8.2, §9.4.
 *
 * Invariants:
 * 1. user_id + operation + idempotency_key is globally unique.
 * 2. payload_digest (SHA-256 lowercase hex) detects same-key conflicting requests.
 * 3. response_payload is JSON string (JSONB), NOT Java Object serialization.
 * 4. Never stores raw passwords or authentication secrets.
 */
public final class IdempotencyRecord {

    private final UUID id;
    private final UUID userId;
    private final String operation;
    private final String idempotencyKey;
    private final String payloadDigest;
    private final String responsePayload;
    private final String statusCode;
    private final Instant createdAt;
    private final Instant expiresAt;

    public IdempotencyRecord(
            UUID id,
            UUID userId,
            String operation,
            String idempotencyKey,
            String payloadDigest,
            String responsePayload,
            String statusCode,
            Instant createdAt,
            Instant expiresAt
    ) {
        this.id = id;
        this.userId = Objects.requireNonNull(userId, "userId cannot be null");
        this.operation = Objects.requireNonNull(operation, "operation cannot be null");
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey cannot be null");
        this.payloadDigest = Objects.requireNonNull(payloadDigest, "payloadDigest cannot be null");
        this.responsePayload = Objects.requireNonNull(responsePayload, "responsePayload cannot be null");
        this.statusCode = (statusCode != null && !statusCode.isBlank()) ? statusCode : "OK";
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt cannot be null");
    }

    public static IdempotencyRecord createWithTtl(
            UUID userId,
            String operation,
            String idempotencyKey,
            String payloadDigest,
            String responsePayload,
            String statusCode,
            long ttlSeconds
    ) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(ttlSeconds > 0 ? ttlSeconds : 86400L); // default 24h
        return new IdempotencyRecord(
                null,
                userId,
                operation,
                idempotencyKey,
                payloadDigest,
                responsePayload,
                statusCode,
                now,
                expiry
        );
    }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getOperation() {
        return operation;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getPayloadDigest() {
        return payloadDigest;
    }

    public String getResponsePayload() {
        return responsePayload;
    }

    public String getStatusCode() {
        return statusCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    @Override
    public String toString() {
        return "IdempotencyRecord[userId=" + userId + ", operation=" + operation +
                ", key=" + idempotencyKey + ", digest=" + payloadDigest +
                ", expiresAt=" + expiresAt + "]";
    }
}
