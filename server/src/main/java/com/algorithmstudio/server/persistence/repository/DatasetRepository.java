package com.algorithmstudio.server.persistence.repository;

import com.algorithmstudio.server.persistence.exception.RepositoryConflictException;
import com.algorithmstudio.server.persistence.exception.RepositoryForbiddenException;
import com.algorithmstudio.server.persistence.exception.RepositoryNotFoundException;
import com.algorithmstudio.server.persistence.model.DatasetRecord;
import com.algorithmstudio.server.persistence.model.PagedResult;

import java.sql.*;
import java.util.*;

/**
 * Repository for datasets in PostgreSQL.
 * PROTOCOL_V1 §9.2, OPERATION_SCHEMAS.md.
 *
 * Invariants:
 * 1. Owner argument is always provided by server principal, never from client payload.
 * 2. System seed datasets (owner_id == null) are strictly readonly (no update/delete).
 * 3. Type is immutable once created.
 * 4. Optimistic locking via version; distinguishes NOT_FOUND, FORBIDDEN, and CONFLICT.
 * 5. GET preview never increments usage_count.
 * 6. Search queries escape SQL LIKE wildcards; no SQL injection.
 */
public final class DatasetRepository {

    public DatasetRecord create(
            Connection conn,
            UUID ownerId,
            String type,
            String title,
            String description,
            String visibility,
            String canonicalData,
            String configMetadata
    ) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(type, "type cannot be null");
        Objects.requireNonNull(title, "title cannot be null");
        Objects.requireNonNull(visibility, "visibility cannot be null");
        Objects.requireNonNull(canonicalData, "canonicalData cannot be null");

        String sql = "INSERT INTO datasets (owner_id, type, title, description, visibility, canonical_data, " +
                "config_metadata, version, usage_count, created_at, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) " +
                "RETURNING id, owner_id, type, title, description, visibility, canonical_data::text, " +
                "config_metadata::text, version, usage_count, created_at, updated_at";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (ownerId != null) {
                ps.setObject(1, ownerId);
            } else {
                ps.setNull(1, Types.OTHER);
            }
            ps.setString(2, type);
            ps.setString(3, title.trim());
            ps.setString(4, description != null ? description.trim() : "");
            ps.setString(5, visibility);
            ps.setString(6, canonicalData);
            ps.setString(7, (configMetadata != null && !configMetadata.isBlank()) ? configMetadata : "{}");

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapDataset(rs, null);
                }
                throw new SQLException("Thêm dataset thất bại: không có bản ghi trả về.");
            }
        }
    }

    public Optional<DatasetRecord> findById(Connection conn, UUID id) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        if (id == null) return Optional.empty();

        String sql = "SELECT d.id, d.owner_id, u.username AS owner_username, d.type, d.title, d.description, " +
                "d.visibility, d.canonical_data::text, d.config_metadata::text, d.version, d.usage_count, " +
                "d.created_at, d.updated_at " +
                "FROM datasets d LEFT JOIN users u ON d.owner_id = u.id " +
                "WHERE d.id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapDataset(rs, rs.getString("owner_username")));
                }
                return Optional.empty();
            }
        }
    }

    public Optional<DatasetRecord> findVisibleById(Connection conn, UUID requesterId, UUID id) throws SQLException {
        Optional<DatasetRecord> opt = findById(conn, id);
        if (opt.isEmpty()) {
            return Optional.empty();
        }

        DatasetRecord record = opt.get();
        if (!record.isVisibleTo(requesterId)) {
            throw new RepositoryForbiddenException("Bạn không có quyền truy cập dataset riêng tư này.");
        }
        return Optional.of(record);
    }

    public PagedResult<DatasetRecord> listVisible(
            Connection conn,
            UUID requesterId,
            String typeFilter,
            String visibilityFilter,
            String search,
            int page,
            int pageSize
    ) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        int p = Math.max(1, page);
        int ps = Math.max(1, Math.min(100, pageSize));
        long longOffset = (long) (p - 1) * ps;
        if (longOffset > Integer.MAX_VALUE) {
            return new PagedResult<>(Collections.emptyList(), 0, p, ps);
        }
        int offset = (int) longOffset;

        StringBuilder whereClause = new StringBuilder(" WHERE (d.visibility = 'PUBLIC'");
        if (requesterId != null) {
            whereClause.append(" OR d.owner_id = ?");
        }
        whereClause.append(")");

        List<Object> countParams = new ArrayList<>();
        if (requesterId != null) {
            countParams.add(requesterId);
        }

        if (typeFilter != null && !"ALL".equalsIgnoreCase(typeFilter) && !typeFilter.isBlank()) {
            whereClause.append(" AND d.type = ?");
            countParams.add(typeFilter.trim().toUpperCase());
        }

        if (visibilityFilter != null && !"ALL".equalsIgnoreCase(visibilityFilter) && !visibilityFilter.isBlank()) {
            if ("PUBLIC".equalsIgnoreCase(visibilityFilter)) {
                whereClause.append(" AND d.visibility = 'PUBLIC'");
            } else if ("PRIVATE".equalsIgnoreCase(visibilityFilter)) {
                if (requesterId == null) {
                    // Unauthenticated cannot see any private dataset
                    return new PagedResult<>(Collections.emptyList(), 0, p, ps);
                }
                whereClause.append(" AND d.visibility = 'PRIVATE' AND d.owner_id = ?");
                countParams.add(requesterId);
            }
        }

        if (search != null && !search.isBlank()) {
            String escapedSearch = "%" + escapeLike(search.trim()) + "%";
            whereClause.append(" AND (d.title ILIKE ? ESCAPE '\\' OR d.description ILIKE ? ESCAPE '\\')");
            countParams.add(escapedSearch);
            countParams.add(escapedSearch);
        }

        // Count query
        long totalCount = 0;
        String countSql = "SELECT COUNT(*) FROM datasets d" + whereClause;
        try (PreparedStatement psCount = conn.prepareStatement(countSql)) {
            for (int i = 0; i < countParams.size(); i++) {
                psCount.setObject(i + 1, countParams.get(i));
            }
            try (ResultSet rs = psCount.executeQuery()) {
                if (rs.next()) {
                    totalCount = rs.getLong(1);
                }
            }
        }

        if (totalCount == 0) {
            return new PagedResult<>(Collections.emptyList(), 0, p, ps);
        }

        // Data query
        String dataSql = "SELECT d.id, d.owner_id, u.username AS owner_username, d.type, d.title, d.description, " +
                "d.visibility, d.canonical_data::text, d.config_metadata::text, d.version, d.usage_count, " +
                "d.created_at, d.updated_at " +
                "FROM datasets d LEFT JOIN users u ON d.owner_id = u.id " +
                whereClause +
                " ORDER BY d.created_at DESC, d.id DESC LIMIT ? OFFSET ?";

        List<DatasetRecord> records = new ArrayList<>();
        try (PreparedStatement psData = conn.prepareStatement(dataSql)) {
            int paramIndex = 1;
            for (Object param : countParams) {
                psData.setObject(paramIndex++, param);
            }
            psData.setInt(paramIndex++, ps);
            psData.setInt(paramIndex, offset);

            try (ResultSet rs = psData.executeQuery()) {
                while (rs.next()) {
                    records.add(mapDataset(rs, rs.getString("owner_username")));
                }
            }
        }

        return new PagedResult<>(records, totalCount, p, ps);
    }

    public DatasetRecord update(
            Connection conn,
            UUID requesterId,
            UUID id,
            int expectedVersion,
            String title,
            String description,
            String visibility,
            String canonicalData,
            String configMetadata
    ) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(id, "id cannot be null");

        // Verify current existence and permissions
        DatasetRecord existing = findById(conn, id)
                .orElseThrow(() -> new RepositoryNotFoundException("Không tìm thấy dataset ID: " + id));

        if (existing.isSystemSeed()) {
            throw new RepositoryForbiddenException("Dữ liệu mẫu hệ thống là chỉ đọc (readonly), không thể sửa.");
        }
        if (!existing.isOwnedBy(requesterId)) {
            throw new RepositoryForbiddenException("Chỉ người sở hữu mới có quyền chỉnh sửa dataset này.");
        }
        if (existing.getVersion() != expectedVersion) {
            throw new RepositoryConflictException("Xung đột phiên bản: phiên bản mong đợi là " +
                    expectedVersion + " nhưng phiên bản hiện tại là " + existing.getVersion());
        }

        // Atomic update with version check
        String sql = "UPDATE datasets SET title = ?, description = ?, visibility = ?, canonical_data = ?::jsonb, " +
                "config_metadata = ?::jsonb, version = version + 1, updated_at = CURRENT_TIMESTAMP " +
                "WHERE id = ? AND version = ? " +
                "RETURNING id, owner_id, type, title, description, visibility, canonical_data::text, " +
                "config_metadata::text, version, usage_count, created_at, updated_at";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, Objects.requireNonNull(title, "title cannot be null").trim());
            ps.setString(2, description != null ? description.trim() : "");
            ps.setString(3, Objects.requireNonNull(visibility, "visibility cannot be null"));
            ps.setString(4, Objects.requireNonNull(canonicalData, "canonicalData cannot be null"));
            ps.setString(5, (configMetadata != null && !configMetadata.isBlank()) ? configMetadata : "{}");
            ps.setObject(6, id);
            ps.setInt(7, expectedVersion);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapDataset(rs, existing.getOwnerUsername());
                }
                throw new RepositoryConflictException("Cập nhật thất bại do xung đột phiên bản đồng thời.");
            }
        }
    }

    public DatasetRecord setVisibility(
            Connection conn,
            UUID requesterId,
            UUID id,
            int expectedVersion,
            String visibility
    ) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(id, "id cannot be null");
        Objects.requireNonNull(visibility, "visibility cannot be null");

        DatasetRecord existing = findById(conn, id)
                .orElseThrow(() -> new RepositoryNotFoundException("Không tìm thấy dataset ID: " + id));

        if (existing.isSystemSeed()) {
            throw new RepositoryForbiddenException("Dữ liệu mẫu hệ thống là chỉ đọc (readonly), không thể đổi chế độ chia sẻ.");
        }
        if (!existing.isOwnedBy(requesterId)) {
            throw new RepositoryForbiddenException("Chỉ người sở hữu mới có quyền thay đổi chế độ chia sẻ dataset này.");
        }
        if (existing.getVersion() != expectedVersion) {
            throw new RepositoryConflictException("Xung đột phiên bản: phiên bản mong đợi là " +
                    expectedVersion + " nhưng phiên bản hiện tại là " + existing.getVersion());
        }

        String sql = "UPDATE datasets SET visibility = ?, version = version + 1, updated_at = CURRENT_TIMESTAMP " +
                "WHERE id = ? AND version = ? " +
                "RETURNING id, owner_id, type, title, description, visibility, canonical_data::text, " +
                "config_metadata::text, version, usage_count, created_at, updated_at";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, visibility);
            ps.setObject(2, id);
            ps.setInt(3, expectedVersion);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapDataset(rs, existing.getOwnerUsername());
                }
                throw new RepositoryConflictException("Thay đổi visibility thất bại do xung đột phiên bản đồng thời.");
            }
        }
    }

    public boolean delete(Connection conn, UUID requesterId, UUID id) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(id, "id cannot be null");

        DatasetRecord existing = findById(conn, id)
                .orElseThrow(() -> new RepositoryNotFoundException("Không tìm thấy dataset ID: " + id));

        if (existing.isSystemSeed()) {
            throw new RepositoryForbiddenException("Dữ liệu mẫu hệ thống là chỉ đọc (readonly), không thể xóa.");
        }
        if (!existing.isOwnedBy(requesterId)) {
            throw new RepositoryForbiddenException("Chỉ người sở hữu mới có quyền xóa dataset này.");
        }

        String sql = "DELETE FROM datasets WHERE id = ? AND owner_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, id);
            ps.setObject(2, requesterId);
            return ps.executeUpdate() > 0;
        }
    }

    public long incrementUsageCount(Connection conn, UUID id) throws SQLException {
        Objects.requireNonNull(conn, "conn cannot be null");
        Objects.requireNonNull(id, "id cannot be null");

        String sql = "UPDATE datasets SET usage_count = usage_count + 1 WHERE id = ? RETURNING usage_count";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong("usage_count");
                }
                throw new RepositoryNotFoundException("Không tìm thấy dataset ID: " + id);
            }
        }
    }

    private static String escapeLike(String input) {
        return input.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private DatasetRecord mapDataset(ResultSet rs, String ownerUsername) throws SQLException {
        return new DatasetRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("owner_id", UUID.class),
                ownerUsername,
                rs.getString("type"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getString("visibility"),
                rs.getString("canonical_data"),
                rs.getString("config_metadata"),
                rs.getInt("version"),
                rs.getLong("usage_count"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant()
        );
    }
}
