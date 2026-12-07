package com.pickong.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.TestcontainersConfiguration;
import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;
import com.pickong.analytics.application.port.in.AdminInsightQueryUseCase;
import com.pickong.common.error.BusinessException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminInsightIntegrationTest {

    @Autowired
    private AdminInsightQueryUseCase reports;
    @Autowired
    private JdbcTemplate jdbc;

    private final String name = "r_" + UUID.randomUUID().toString().substring(0, 8);

    @Test
    @DisplayName("탈퇴 사유를 많은 순으로 세고, 직접 적은 사유는 내용이 있는 것만 보여 준다")
    void withdrawals() {
        jdbc.update("DELETE FROM withdrawal_reasons");
        jdbc.update("""
                INSERT INTO withdrawal_reasons (reason, detail, requested_on)
                VALUES ('PRIVACY', NULL, '2026-11-02'), ('ETC', '알림이 많아요', '2026-12-01'), ('ETC', ' ', '2026-12-02')
                """);

        WithdrawalStats stats = reports.withdrawals();

        assertThat(stats.reasons()).containsExactly(new WithdrawalStats.Reason("ETC", 2), new WithdrawalStats.Reason("PRIVACY", 1));
        assertThat(stats.months()).containsExactly(new WithdrawalStats.Month("2026-12", 2), new WithdrawalStats.Month("2026-11", 1));
        assertThat(stats.recentDetails()).extracting(WithdrawalStats.Detail::detail).containsExactly("알림이 많아요");
    }

    @Test
    @DisplayName("성과에는 공개 게시물만 넣고 숨김, 삭제, 나만 보기는 뺀다")
    void onlyPublicFeeds() {
        long user = jdbc.queryForObject("INSERT INTO users (username, display_name) VALUES (?, '성과') RETURNING id", Long.class, name);
        feed(user, "공개", "PUBLIC", false, false);
        feed(user, "숨김", "PUBLIC", true, false);
        feed(user, "삭제", "PUBLIC", false, true);
        feed(user, "나만", "PRIVATE", false, false);

        ContentPerformance result = reports.contentPerformance();

        assertThat(result.feeds()).filteredOn(f -> f.authorUsername().equals(name))
                .extracting(ContentPerformance.TopFeed::title).containsExactly("공개");
    }

    @Test
    @DisplayName("정지되거나 탈퇴를 신청한 작성자의 게시물은 성과에서 뺀다")
    void excludesInactiveAuthors() {
        long user = jdbc.queryForObject("INSERT INTO users (username, display_name) VALUES (?, '정지') RETURNING id", Long.class, name);
        feed(user, "공개", "PUBLIC", false, false);

        for (String status : new String[] {"SUSPENDED", "BANNED", "WITHDRAWN_PENDING"}) {
            jdbc.update("UPDATE users SET status = ?, withdrawal_requested_at = CASE WHEN ? = 'WITHDRAWN_PENDING' THEN now() END WHERE id = ?",
                    status, status, user);
            assertThat(reports.contentPerformance().feeds()).as(status).noneMatch(f -> f.authorUsername().equals(name));
        }
    }

    @Test
    @DisplayName("사진이 없는 게시물은 사진 주소 없이 보여 준다")
    void feedWithoutPhoto() {
        long user = jdbc.queryForObject("INSERT INTO users (username, display_name) VALUES (?, '사진') RETURNING id", Long.class, name);
        feed(user, "글만", "PUBLIC", false, false);

        assertThat(reports.contentPerformance().feeds()).filteredOn(f -> f.authorUsername().equals(name))
                .extracting(ContentPerformance.TopFeed::imageUrl).containsExactly((String) null);
    }

    @Test
    @DisplayName("전체 기간은 누적 반응 순이고, 기간을 주면 그 사이 반응과 새 글만 센다")
    void daysFiltersReactionsAndKeepsAllTimeOrder() {
        long user = jdbc.queryForObject("INSERT INTO users (username, display_name) VALUES (?, '기간') RETURNING id", Long.class, name);
        long oldId = feed(user, "오래됨", "PUBLIC", false, false);
        long recentId = feed(user, "최근", "PUBLIC", false, false);
        jdbc.update("UPDATE feeds SET created_at = now() - interval '40 days', like_count = 1000000 WHERE id = ?", oldId);
        jdbc.update("UPDATE feeds SET like_count = 0 WHERE id = ?", recentId);
        jdbc.update("INSERT INTO feed_likes (feed_id, user_id, created_at) VALUES (?, ?, now() - interval '40 days')", oldId, user);
        jdbc.update("INSERT INTO feed_likes (feed_id, user_id) VALUES (?, ?)", recentId, user);

        assertThat(reports.contentPerformance().feeds()).filteredOn(f -> f.authorUsername().equals(name))
                .extracting(ContentPerformance.TopFeed::title).containsExactly("오래됨", "최근");
        ContentPerformance week = reports.contentPerformance(7, 10);
        assertThat(week.applied()).isEqualTo(new ContentPerformance.Applied(7, 10));
        assertThat(week.feeds()).filteredOn(f -> f.authorUsername().equals(name))
                .extracting(ContentPerformance.TopFeed::title, ContentPerformance.TopFeed::likes)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("최근", 1L));
    }

    @Autowired Clock clock;

    @Test
    void cutoffIncludesKoreanMidnightAndExcludesPreviousInstant() {
        long user = jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class, name);
        ZoneId seoul = ZoneId.of("Asia/Seoul");
        LocalDate today = LocalDate.ofInstant(clock.instant(), seoul);
        long atCutoff = feed(user, "boundary", "PUBLIC", false, false);
        long beforeCutoff = feed(user, "previous", "PUBLIC", false, false);
        for (int days : new int[] {7, 30, 90}) {
            OffsetDateTime cutoff = today.minusDays(days - 1L).atStartOfDay(seoul).toOffsetDateTime();
            jdbc.update("UPDATE feeds SET created_at = ? WHERE id = ?", cutoff, atCutoff);
            jdbc.update("UPDATE feeds SET created_at = ? WHERE id = ?", cutoff.minusSeconds(1), beforeCutoff);
            assertThat(reports.contentPerformance(days, 100).feeds()).filteredOn(f -> f.authorUsername().equals(name))
                    .extracting(ContentPerformance.TopFeed::title).containsExactly("boundary");
            assertThat(reports.contentPerformance(days, 100).authors())
                    .contains(new ContentPerformance.Count(name, 1L));
        }
    }

    @Test
    void rankingHonorsBothLimitsAndKeepsTieOrder() {
        long user = jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class, name);
        jdbc.update("""
                INSERT INTO feeds (user_id, content, visibility, like_count)
                SELECT ?, 'entry-' || n, 'PUBLIC', 1000000 FROM generate_series(1, 101) n ORDER BY n
                """, user);
        for (int limit : new int[] {10, 100}) {
            var feeds = reports.contentPerformance(0, limit).feeds();
            assertThat(feeds).hasSize(limit);
            assertThat(feeds.getFirst().title()).isEqualTo("entry-101");
            assertThat(feeds.getLast().title()).isEqualTo("entry-" + (102 - limit));
        }
    }

    @Test
    @DisplayName("상위 개수보다 적으면 있는 만큼만 주고, 기본 조회는 전체 기간 상위 10개다")
    void limitAndDefaultApplied() {
        long user = jdbc.queryForObject("INSERT INTO users (username, display_name) VALUES (?, '개수') RETURNING id", Long.class, name);
        feed(user, "하나", "PUBLIC", false, false);

        ContentPerformance defaults = reports.contentPerformance();
        assertThat(defaults.applied()).isEqualTo(new ContentPerformance.Applied(0, 10));
        assertThat(defaults.feeds()).filteredOn(f -> f.authorUsername().equals(name)).hasSize(1);
        assertThat(reports.contentPerformance(0, 100).feeds()).filteredOn(f -> f.authorUsername().equals(name)).hasSize(1);
        assertThat(reports.contentPerformance(90, 100).applied()).isEqualTo(new ContentPerformance.Applied(90, 100));
    }

    @Test
    @DisplayName("기간과 개수는 화면이 보내는 값만 받는다")
    void rejectsUnknownDaysAndLimit() {
        assertThatThrownBy(() -> reports.contentPerformance(1, 10)).isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode().name()).isEqualTo("INVALID_INPUT");
        assertThatThrownBy(() -> reports.contentPerformance(7, 11)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> reports.contentPerformance(0, 0)).isInstanceOf(BusinessException.class);
    }

    private long feed(long user, String content, String visibility, boolean hidden, boolean deleted) {
        // 상위 10개에 확실히 들도록 반응 수를 크게 둠
        return jdbc.queryForObject("""
                INSERT INTO feeds (user_id, content, visibility, like_count, hidden_at, deleted_at)
                VALUES (?, ?, ?, 1000000, CASE WHEN ? THEN now() END, CASE WHEN ? THEN now() END)
                RETURNING id
                """, Long.class, user, content, visibility, hidden, deleted);
    }
}
