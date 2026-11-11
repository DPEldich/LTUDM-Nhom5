package com.algorithmstudio.server.usage;

import com.algorithmstudio.protocol.dto.usage.AccountUsageStatsResponseDto;
import com.algorithmstudio.protocol.dto.usage.UsageDayDto;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.persistence.repository.AccountUsageRepository;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Service for managing account usage accounting and weekly aggregations (ACCOUNT-USAGE-01).
 *
 * Invariants:
 * 1. Calendar window is server-authoritative in Asia/Ho_Chi_Minh timezone.
 * 2. Window is [today-7 at midnight VN, today at midnight VN), excluding today (7 complete days through yesterday).
 * 3. Dates derived server-side via injectable Clock for testing boundaries.
 * 4. Zero days are never omitted and never fabricated; recorded with count 0.
 * 5. Deduplicated on (user_id, run_id).
 */
public final class AccountUsageService {

    public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final DatabaseConnectionPool pool;
    private final AccountUsageRepository repository;
    private final Clock clock;

    public AccountUsageService(DatabaseConnectionPool pool) {
        this(pool, new AccountUsageRepository(), Clock.systemUTC());
    }

    public AccountUsageService(DatabaseConnectionPool pool, Clock clock) {
        this(pool, new AccountUsageRepository(), clock);
    }

    public AccountUsageService(DatabaseConnectionPool pool, AccountUsageRepository repository, Clock clock) {
        this.pool = pool;
        this.repository = Objects.requireNonNull(repository, "repository cannot be null");
        this.clock = Objects.requireNonNull(clock, "clock cannot be null");
    }

    public boolean recordUsage(UUID userId, UUID runId, String algorithmType) throws SQLException {
        return recordUsage(userId, runId, algorithmType, clock.instant());
    }

    public boolean recordUsage(UUID userId, UUID runId, String algorithmType, Instant completedAt) throws SQLException {
        Objects.requireNonNull(userId, "userId cannot be null");
        Objects.requireNonNull(runId, "runId cannot be null");
        Objects.requireNonNull(algorithmType, "algorithmType cannot be null");
        Objects.requireNonNull(completedAt, "completedAt cannot be null");
        if (pool == null) {
            throw new IllegalStateException("Database connection pool is not configured for account usage tracking.");
        }
        try (Connection conn = pool.getConnection()) {
            return repository.recordUsage(conn, userId, runId, algorithmType, completedAt);
        }
    }

    public AccountUsageStatsResponseDto getWeeklyStats(UUID userId) throws SQLException {
        Objects.requireNonNull(userId, "userId cannot be null");
        if (pool == null) {
            throw new SQLException("Database connection pool is not configured.");
        }

        ZonedDateTime nowVn = ZonedDateTime.now(clock.withZone(VN_ZONE));
        LocalDate todayVn = nowVn.toLocalDate();

        LocalDate startDateVn = todayVn.minusDays(7);
        LocalDate endDateVn = todayVn.minusDays(1);

        Instant startUtc = startDateVn.atStartOfDay(VN_ZONE).toInstant();
        Instant endUtc = todayVn.atStartOfDay(VN_ZONE).toInstant();

        Map<LocalDate, Long> countsByDate;
        try (Connection conn = pool.getConnection()) {
            countsByDate = repository.getDailyCounts(conn, userId, startUtc, endUtc);
        }

        List<UsageDayDto> dailyUsages = new ArrayList<>(7);
        long totalCount = 0;

        for (int i = 7; i >= 1; i--) {
            LocalDate d = todayVn.minusDays(i);
            long count = countsByDate.getOrDefault(d, 0L);
            totalCount += count;
            dailyUsages.add(new UsageDayDto(d.toString(), count));
        }

        return new AccountUsageStatsResponseDto(startDateVn.toString(), endDateVn.toString(), totalCount, dailyUsages);
    }

    public Clock getClock() {
        return clock;
    }
}
