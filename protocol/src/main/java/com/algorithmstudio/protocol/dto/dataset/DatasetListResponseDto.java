package com.algorithmstudio.protocol.dto.dataset;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Data payload returned by DATASET_LIST operation.
 */
public final class DatasetListResponseDto implements Serializable {

    private final List<DatasetSummaryDto> items;
    private final long total;
    private final int page;
    private final int pageSize;

    public DatasetListResponseDto(List<DatasetSummaryDto> items, long total, int page, int pageSize) {
        this.items = items != null ? Collections.unmodifiableList(new ArrayList<>(items)) : Collections.emptyList();
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
    }

    public List<DatasetSummaryDto> getItems() {
        return items;
    }

    public long getTotal() {
        return total;
    }

    public int getPage() {
        return page;
    }

    public int getPageSize() {
        return pageSize;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DatasetListResponseDto that = (DatasetListResponseDto) o;
        return total == that.total && page == that.page && pageSize == that.pageSize && items.equals(that.items);
    }

    @Override
    public int hashCode() {
        return Objects.hash(items, total, page, pageSize);
    }

    @Override
    public String toString() {
        return "DatasetListResponseDto{itemsCount=" + items.size() + ", total=" + total + ", page=" + page + ", pageSize=" + pageSize + '}';
    }
}
