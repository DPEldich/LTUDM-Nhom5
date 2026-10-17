package com.algorithmstudio.controller;

import com.algorithmstudio.controller.DatasetPaginationHelper.PageItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class DatasetPaginationHelperTest {

    private String formatItems(List<PageItem> items) {
        return items.stream()
                .map(PageItem::toString)
                .collect(Collectors.joining(" "));
    }

    @Test
    @DisplayName("0 pages returns empty list")
    void testZeroPages() {
        List<PageItem> items = DatasetPaginationHelper.computePageItems(1, 0);
        assertTrue(items.isEmpty());
    }

    @Test
    @DisplayName("1 page returns [1]")
    void testOnePage() {
        List<PageItem> items = DatasetPaginationHelper.computePageItems(1, 1);
        assertEquals(List.of(PageItem.number(1)), items);
        assertEquals("1", formatItems(items));
    }

    @Test
    @DisplayName("3 pages returns all 3 pages without ellipsis")
    void testThreePages() {
        List<PageItem> items = DatasetPaginationHelper.computePageItems(1, 3);
        assertEquals(List.of(PageItem.number(1), PageItem.number(2), PageItem.number(3)), items);
        assertEquals("1 2 3", formatItems(items));
    }

    @Test
    @DisplayName("4 pages returns all 4 pages without ellipsis")
    void testFourPages() {
        List<PageItem> items = DatasetPaginationHelper.computePageItems(2, 4);
        assertEquals(List.of(PageItem.number(1), PageItem.number(2), PageItem.number(3), PageItem.number(4)), items);
        assertEquals("1 2 3 4", formatItems(items));
    }

    @Test
    @DisplayName("7 pages returns all 7 pages without ellipsis")
    void testSevenPages() {
        List<PageItem> items = DatasetPaginationHelper.computePageItems(4, 7);
        assertEquals(7, items.size());
        assertEquals("1 2 3 4 5 6 7", formatItems(items));
    }

    @Test
    @DisplayName("10 pages at page 5: exact match to Paging.md example '1 … 4 5 6 … 10'")
    void testTenPagesCurrentFive() {
        List<PageItem> items = DatasetPaginationHelper.computePageItems(5, 10);
        assertEquals("1 … 4 5 6 … 10", formatItems(items));
        long btnCount = items.stream().filter(PageItem::isPageNumber).count();
        long ellipsisCount = items.stream().filter(PageItem::isEllipsis).count();
        assertEquals(5, btnCount);
        assertEquals(2, ellipsisCount);
        assertTrue(btnCount <= 7);
    }

    @Test
    @DisplayName("10 pages at page 4: single skipped page 2 becomes number instead of ellipsis: '1 2 3 4 5 … 10'")
    void testTenPagesCurrentFour() {
        List<PageItem> items = DatasetPaginationHelper.computePageItems(4, 10);
        assertEquals("1 2 3 4 5 … 10", formatItems(items));
        long btnCount = items.stream().filter(PageItem::isPageNumber).count();
        assertTrue(btnCount <= 7);
    }

    @Test
    @DisplayName("10 pages at page 7: single skipped page 9 becomes number instead of ellipsis: '1 … 6 7 8 9 10'")
    void testTenPagesCurrentSeven() {
        List<PageItem> items = DatasetPaginationHelper.computePageItems(7, 10);
        assertEquals("1 … 6 7 8 9 10", formatItems(items));
        long btnCount = items.stream().filter(PageItem::isPageNumber).count();
        assertTrue(btnCount <= 7);
    }

    @Test
    @DisplayName("10 pages at page 1: '1 2 3 … 10'")
    void testTenPagesCurrentOne() {
        List<PageItem> items = DatasetPaginationHelper.computePageItems(1, 10);
        assertEquals("1 2 3 … 10", formatItems(items));
        long btnCount = items.stream().filter(PageItem::isPageNumber).count();
        assertTrue(btnCount <= 7);
    }

    @Test
    @DisplayName("10 pages at page 10: '1 … 8 9 10'")
    void testTenPagesCurrentTen() {
        List<PageItem> items = DatasetPaginationHelper.computePageItems(10, 10);
        assertEquals("1 … 8 9 10", formatItems(items));
        long btnCount = items.stream().filter(PageItem::isPageNumber).count();
        assertTrue(btnCount <= 7);
    }

    @Test
    @DisplayName("All pages from 1 to 50 never exceed 7 buttons or 2 ellipses")
    void testBoundariesAcrossManyPages() {
        for (int total = 1; total <= 50; total++) {
            for (int curr = 1; curr <= total; curr++) {
                List<PageItem> items = DatasetPaginationHelper.computePageItems(curr, total);
                long buttons = items.stream().filter(PageItem::isPageNumber).count();
                long ellipses = items.stream().filter(PageItem::isEllipsis).count();

                assertTrue(buttons >= 1 && buttons <= 7,
                        "Button count must be in [1, 7], got: " + buttons + " for total=" + total + ", curr=" + curr);
                assertTrue(ellipses >= 0 && ellipses <= 2,
                        "Ellipses count must be in [0, 2], got: " + ellipses + " for total=" + total + ", curr=" + curr);

                // Always starts with 1
                assertEquals(1, items.get(0).getPageNumber());
                // Always ends with total
                assertEquals(total, items.get(items.size() - 1).getPageNumber());
            }
        }
    }
}
