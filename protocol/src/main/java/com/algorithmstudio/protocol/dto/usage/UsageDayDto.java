package com.algorithmstudio.protocol.dto.usage;

import java.io.Serializable;
import java.util.Objects;

/**
 * Single calendar day usage entry (PROTOCOL_V1, ACCOUNT-USAGE-01).
 */
public final class UsageDayDto implements Serializable {

    private final String date;
    private final long count;

    public UsageDayDto(String date, long count) {
        this.date = Objects.requireNonNull(date, "date cannot be null");
        if (count < 0) {
            throw new IllegalArgumentException("count cannot be negative: " + count);
        }
        this.count = count;
    }

    public String getDate() {
        return date;
    }

    public long getCount() {
        return count;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        UsageDayDto that = (UsageDayDto) o;
        return count == that.count && date.equals(that.date);
    }

    @Override
    public int hashCode() {
        return Objects.hash(date, count);
    }

    @Override
    public String toString() {
        return "UsageDayDto{" + date + ": " + count + "}";
    }
}
