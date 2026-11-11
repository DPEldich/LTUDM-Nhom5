package com.algorithmstudio.protocol.dto.usage;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Weekly algorithm usage statistics payload for the authenticated user (ACCOUNT-USAGE-01).
 * Always contains 7 complete calendar days ordered old-to-new.
 */
public final class AccountUsageStatsResponseDto implements Serializable {

    private final String startDate;
    private final String endDate;
    private final long totalCount;
    private final List<UsageDayDto> dailyUsages;

    public AccountUsageStatsResponseDto(String startDate, String endDate, long totalCount, List<UsageDayDto> dailyUsages) {
        this.startDate = Objects.requireNonNull(startDate, "startDate cannot be null");
        this.endDate = Objects.requireNonNull(endDate, "endDate cannot be null");
        if (totalCount < 0) {
            throw new IllegalArgumentException("totalCount cannot be negative: " + totalCount);
        }
        this.totalCount = totalCount;
        this.dailyUsages = dailyUsages != null ? Collections.unmodifiableList(new ArrayList<>(dailyUsages)) : Collections.emptyList();
    }

    public String getStartDate() {
        return startDate;
    }

    public String getEndDate() {
        return endDate;
    }

    public long getTotalCount() {
        return totalCount;
    }

    public List<UsageDayDto> getDailyUsages() {
        return dailyUsages;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        AccountUsageStatsResponseDto that = (AccountUsageStatsResponseDto) o;
        return totalCount == that.totalCount && startDate.equals(that.startDate)
                && endDate.equals(that.endDate) && dailyUsages.equals(that.dailyUsages);
    }

    @Override
    public int hashCode() {
        return Objects.hash(startDate, endDate, totalCount, dailyUsages);
    }

    @Override
    public String toString() {
        return "AccountUsageStatsResponseDto{[" + startDate + ".." + endDate + "], total=" + totalCount + ", days=" + dailyUsages.size() + "}";
    }
}
