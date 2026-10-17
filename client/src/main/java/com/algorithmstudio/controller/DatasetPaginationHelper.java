package com.algorithmstudio.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Pure helper for computing bounded numbered pagination item strips.
 * Generates at most 7 page buttons and at most 2 ellipses.
 */
public final class DatasetPaginationHelper {

    private DatasetPaginationHelper() {}

    public enum ItemType {
        PAGE_NUMBER,
        ELLIPSIS
    }

    public static final class PageItem {
        private final ItemType type;
        private final int pageNumber;

        private PageItem(ItemType type, int pageNumber) {
            this.type = type;
            this.pageNumber = pageNumber;
        }

        public static PageItem number(int page) {
            if (page < 1) {
                throw new IllegalArgumentException("Page number must be >= 1: " + page);
            }
            return new PageItem(ItemType.PAGE_NUMBER, page);
        }

        public static PageItem ellipsis() {
            return new PageItem(ItemType.ELLIPSIS, -1);
        }

        public ItemType getType() {
            return type;
        }

        public boolean isEllipsis() {
            return type == ItemType.ELLIPSIS;
        }

        public boolean isPageNumber() {
            return type == ItemType.PAGE_NUMBER;
        }

        public int getPageNumber() {
            return pageNumber;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            PageItem pageItem = (PageItem) o;
            return pageNumber == pageItem.pageNumber && type == pageItem.type;
        }

        @Override
        public int hashCode() {
            return Objects.hash(type, pageNumber);
        }

        @Override
        public String toString() {
            return isEllipsis() ? "…" : String.valueOf(pageNumber);
        }
    }

    /**
     * Computes the list of page items (buttons and ellipses) for a given current page
     * and total page count.
     *
     * Rules:
     * - Returns empty list when totalPages <= 0.
     * - Returns [1] when totalPages == 1.
     * - Shows all pages when totalPages <= 7 (no ellipses).
     * - When totalPages > 7:
     *   - Bounded strip with first and last page anchors.
     *   - Neighborhood around current page.
     *   - Replaces ellipsis with single missing page number when only one number is skipped.
     *   - At most 7 number buttons and at most 2 ellipses.
     */
    public static List<PageItem> computePageItems(int currentPage, int totalPages) {
        if (totalPages <= 0) {
            return Collections.emptyList();
        }
        if (totalPages == 1) {
            return List.of(PageItem.number(1));
        }
        if (totalPages <= 7) {
            List<PageItem> items = new ArrayList<>(totalPages);
            for (int p = 1; p <= totalPages; p++) {
                items.add(PageItem.number(p));
            }
            return Collections.unmodifiableList(items);
        }

        int clampedCurrent = Math.max(1, Math.min(currentPage, totalPages));

        int start = clampedCurrent - 1;
        int end = clampedCurrent + 1;

        if (clampedCurrent <= 3) {
            start = 1;
            end = Math.max(end, 3);
        }
        if (clampedCurrent >= totalPages - 2) {
            end = totalPages;
            start = Math.min(start, totalPages - 2);
        }

        List<PageItem> items = new ArrayList<>();
        items.add(PageItem.number(1));

        int leftGap = start - 1;
        if (leftGap == 2) {
            items.add(PageItem.number(2));
        } else if (leftGap > 2) {
            items.add(PageItem.ellipsis());
        }

        for (int p = Math.max(2, start); p <= Math.min(totalPages - 1, end); p++) {
            items.add(PageItem.number(p));
        }

        int rightGap = totalPages - end;
        if (rightGap == 2) {
            items.add(PageItem.number(totalPages - 1));
        } else if (rightGap > 2) {
            items.add(PageItem.ellipsis());
        }

        items.add(PageItem.number(totalPages));
        return Collections.unmodifiableList(items);
    }
}
