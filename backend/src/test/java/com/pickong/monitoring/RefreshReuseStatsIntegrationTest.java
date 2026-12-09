package com.pickong.monitoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.monitoring.application.dto.SystemStatus.RefreshReuse;
import com.pickong.monitoring.application.dto.SystemStatus.RefreshReuse.BucketCount;
import com.pickong.monitoring.application.dto.SystemStatus.RefreshReuse.ReasonCount;
import com.pickong.monitoring.application.port.in.RefreshReuseStatsUseCase;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Refresh Token 재사용 일별 집계(#540): 실제 PostgreSQL로 저장 · 합계 · 정리를 확인합니다. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RefreshReuseStatsIntegrationTest {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    @Autowired
    RefreshReuseStatsUseCase stats;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM refresh_reuse_days");
    }

    private static Instant daysAgo(Instant now, int days) {
        return now.minusSeconds(days * 86_400L);
    }

    @Test
    @DisplayName("같은 날 · 같은 키는 한 행에 더하고, 날짜는 한국 시간으로 나눈다")
    void sameKeyAddsUp() {
        Instant beforeMidnightKst = Instant.parse("2026-12-08T14:59:59Z");
        stats.record("REVOKED", "GRACE_EXPIRED", 40, beforeMidnightKst);
        stats.record("REVOKED", "GRACE_EXPIRED", 200, beforeMidnightKst);
        stats.record("REVOKED", "GRACE_EXPIRED", 40, beforeMidnightKst.plusSeconds(1));

        assertThat(jdbc.queryForList("SELECT usage_date || ' ' || count FROM refresh_reuse_days ORDER BY usage_date", String.class))
                .containsExactly("2026-12-08 2", "2026-12-09 1");
    }

    @Test
    @DisplayName("최근 7일(오늘 포함)만 합치고, 폐기는 원인별 · 모든 경과 구간을 돌려준다")
    void lastWeek() {
        Instant now = Instant.now();
        stats.record("GRACE_RETRY", "WITHIN_GRACE", 3, now);
        stats.record("GRACE_RETRY", "CONCURRENT", 0, daysAgo(now, 6));
        stats.record("REVOKED", "GRACE_EXPIRED", 120, now);
        stats.record("REVOKED", "GRACE_EXPIRED", 7200, daysAgo(now, 1));
        stats.record("REVOKED", "SESSION_ENDED", 10, now);
        stats.record("REVOKED", "GRACE_EXPIRED", 120, daysAgo(now, 7)); // 7일 전은 빠짐

        RefreshReuse week = stats.lastWeek(now);

        assertThat(week.days()).isEqualTo(7);
        assertThat(week.graceRetries()).isEqualTo(2);
        assertThat(week.revoked()).isEqualTo(3);
        assertThat(week.revokedByReason()).containsExactly(new ReasonCount("GRACE_EXPIRED", 2), new ReasonCount("SESSION_ENDED", 1));
        assertThat(week.elapsed()).containsExactly(
                new BucketCount("UNDER_30S", 2, 1),
                new BucketCount("UNDER_5M", 0, 1),
                new BucketCount("UNDER_1H", 0, 0),
                new BucketCount("UNDER_1D", 0, 1),
                new BucketCount("OVER_1D", 0, 0));
    }

    @Test
    @DisplayName("보관 기간(90일)이 지난 날의 행만 지운다")
    void deletesExpired() {
        LocalDate today = LocalDate.now(KOREA);
        for (int days : new int[] {91, 90, 89, 0}) {
            jdbc.update("INSERT INTO refresh_reuse_days (usage_date, outcome, reason, elapsed_bucket, count) VALUES (?, 'REVOKED', 'GRACE_EXPIRED', 'UNDER_5M', 1)",
                    today.minusDays(days));
        }

        assertThat(stats.deleteExpired()).isEqualTo(1);

        assertThat(jdbc.queryForList("SELECT usage_date FROM refresh_reuse_days ORDER BY usage_date", LocalDate.class))
                .containsExactly(today.minusDays(90), today.minusDays(89), today);
    }
}
