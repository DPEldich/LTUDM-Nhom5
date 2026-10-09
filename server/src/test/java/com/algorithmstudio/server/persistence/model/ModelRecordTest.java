package com.algorithmstudio.server.persistence.model;

import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class ModelRecordTest {

    @Test
    @DisplayName("UserRecord toPublicProfileDto strips all password secrets")
    void testUserRecordProfileStripping() {
        UUID id = UUID.randomUUID();
        UserRecord user = new UserRecord(
                id,
                "alice_01",
                "PBKDF2WithHmacSHA256",
                600000,
                "random_salt_123",
                "hash_secret_456",
                "Alice Smith",
                "Nữ",
                LocalDate.of(2000, 1, 1),
                Instant.now(),
                Instant.now(),
                Instant.now()
        );

        PublicProfileDto profile = user.toPublicProfileDto();
        assertEquals(id.toString(), profile.getUserId());
        assertEquals("alice_01", profile.getUsername());
        assertEquals("Alice Smith", profile.getFullName());
        assertEquals("Nữ", profile.getGender());
        assertEquals("2000-01-01", profile.getDob());

        assertFalse(user.toString().contains("hash_secret_456"));
    }

    @Test
    @DisplayName("DatasetRecord ownership, system seed, and DTO conversion")
    void testDatasetRecordProperties() {
        UUID ownerId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        UUID datasetId = UUID.randomUUID();

        DatasetRecord record = new DatasetRecord(
                datasetId,
                ownerId,
                "alice_01",
                "GRAPH",
                "Sample Graph",
                "Description",
                "PRIVATE",
                "{\"nodes\":[\"A\",\"B\"]}",
                "{\"algorithm\":\"Dijkstra\"}",
                1,
                5,
                Instant.now(),
                Instant.now()
        );

        assertFalse(record.isSystemSeed());
        assertTrue(record.isOwnedBy(ownerId));
        assertFalse(record.isOwnedBy(otherId));
        assertTrue(record.isVisibleTo(ownerId));
        assertFalse(record.isVisibleTo(otherId)); // private

        DatasetSummaryDto summary = record.toSummaryDto(ownerId);
        assertTrue(summary.isOwner());
        assertEquals("Sample Graph", summary.getTitle());

        DatasetDetailDto detail = record.toDetailDto(ownerId);
        assertEquals("Sample Graph", detail.getTitle());
        assertTrue(detail.getConfigMetadata().containsKey("algorithm"));
    }

    @Test
    @DisplayName("System seed dataset has null owner and is visible to all")
    void testSystemSeedDataset() {
        DatasetRecord seed = new DatasetRecord(
                UUID.randomUUID(),
                null,
                null,
                "CPU",
                "System Default CPU",
                "Built-in",
                "PUBLIC",
                "{\"processes\":[]}",
                "{}",
                1,
                0,
                Instant.now(),
                Instant.now()
        );

        assertTrue(seed.isSystemSeed());
        assertFalse(seed.isOwnedBy(UUID.randomUUID()));
        assertTrue(seed.isVisibleTo(UUID.randomUUID())); // public
        assertTrue(seed.isVisibleTo(null)); // unauthenticated can view public
    }

    @Test
    @DisplayName("DatasetRecord rejects invalid version, usageCount, or null mandatory fields")
    void testDatasetRecordValidation() {
        UUID id = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> new DatasetRecord(
                id, null, null, "GRAPH", "Title", "Desc", "PUBLIC", "{}", "{}", 0, 0, Instant.now(), Instant.now()
        ));
        assertThrows(IllegalArgumentException.class, () -> new DatasetRecord(
                id, null, null, "GRAPH", "Title", "Desc", "PUBLIC", "{}", "{}", -1, 0, Instant.now(), Instant.now()
        ));
        assertThrows(IllegalArgumentException.class, () -> new DatasetRecord(
                id, null, null, "GRAPH", "Title", "Desc", "PUBLIC", "{}", "{}", 1, -1, Instant.now(), Instant.now()
        ));
        assertThrows(NullPointerException.class, () -> new DatasetRecord(
                id, null, null, "GRAPH", "Title", null, "PUBLIC", "{}", "{}", 1, 0, Instant.now(), Instant.now()
        ));
    }
}
