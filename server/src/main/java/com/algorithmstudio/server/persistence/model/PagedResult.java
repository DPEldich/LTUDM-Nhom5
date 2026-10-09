package com.algorithmstudio.server.persistence.model;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Generic container for paginated query results.
 */
public final class PagedResult<T> {

    private final List<T> items;
    private final long total;
    private final int page;
    private final int pageSize;

    public PagedResult(List<T> items, long total, int page, int pageSize) {
        this.items = items != null ? Collections.unmodifiableList(items) : Collections.emptyList();
        this.total = Math.max(0, total);
        this.page = Math.max(1, page);
        this.pageSize = Math.max(1, pageSize);
    }

    public List<T> getItems() {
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

    public int getTotalPages() {
        return (int) Math.ceil((double) total / (double) pageSize);
    }
}
