package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.Objects;

/**
 * Payload for DATASET_LIST operation (PROTOCOL_V1 §9.2, DATASET-STAR-01, CONTRIBUTIONS-01).
 * Supports type, visibility, text search, pagination, and authoritative sort mode:
 * DEFAULT, TOP_STAR, TOP_USAGE, STARED (or alias STARRED).
 */
public final class DatasetListRequestDto implements Serializable {

    private final String type;
    private final String visibility;
    private final String search;
    private final int page;
    private final int pageSize;
    private final String sort;

    public DatasetListRequestDto() {
        this("ALL", "ALL", "", 1, 10, "DEFAULT");
    }

    public DatasetListRequestDto(String type, String visibility, String search, int page, int pageSize) {
        this(type, visibility, search, page, pageSize, "DEFAULT");
    }

    public DatasetListRequestDto(String type, String visibility, String search, int page, int pageSize, String sort) {
        this.type = (type != null && !type.isBlank()) ? type.trim().toUpperCase() : "ALL";
        this.visibility = (visibility != null && !visibility.isBlank()) ? visibility.trim().toUpperCase() : "ALL";
        this.search = search != null ? search.trim() : "";
        this.page = page >= 1 ? page : 1;
        this.pageSize = (pageSize >= 1 && pageSize <= 100) ? pageSize : 10;
        this.sort = (sort != null && !sort.isBlank()) ? sort.trim().toUpperCase() : "DEFAULT";
    }

    public String getType() {
        return type;
    }

    public String getVisibility() {
        return visibility;
    }

    public String getSearch() {
        return search;
    }

    public int getPage() {
        return page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public String getSort() {
        return sort;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DatasetListRequestDto that = (DatasetListRequestDto) o;
        return page == that.page && pageSize == that.pageSize
                && type.equals(that.type) && visibility.equals(that.visibility)
                && search.equals(that.search) && sort.equals(that.sort);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, visibility, search, page, pageSize, sort);
    }

    @Override
    public String toString() {
        return "DatasetListRequestDto{type='" + type + "', visibility='" + visibility + "', search='" + search + "', page=" + page + ", pageSize=" + pageSize + ", sort='" + sort + "'}";
    }
}
