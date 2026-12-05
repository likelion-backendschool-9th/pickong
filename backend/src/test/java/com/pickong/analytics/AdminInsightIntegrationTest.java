package com.pickong.analytics;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;
import com.pickong.analytics.application.port.in.AdminInsightQueryUseCase;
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

    private void feed(long user, String content, String visibility, boolean hidden, boolean deleted) {
        // 상위 10개에 확실히 들도록 반응 수를 크게 둠
        jdbc.update("""
                INSERT INTO feeds (user_id, content, visibility, like_count, hidden_at, deleted_at)
                VALUES (?, ?, ?, 1000000, CASE WHEN ? THEN now() END, CASE WHEN ? THEN now() END)
                """, user, content, visibility, hidden, deleted);
    }
}
