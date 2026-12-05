package com.pickong.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.TestcontainersConfiguration;
import com.pickong.analytics.application.dto.UsageTrend;
import com.pickong.analytics.application.port.in.UsageTrendQueryUseCase;
import com.pickong.common.error.BusinessException;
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
class UsageTrendIntegrationTest {

    @Autowired
    private UsageTrendQueryUseCase usage;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("이번 기간과 앞 기간을 나눠 세고, 빈 날도 채운다")
    void splitsPeriods() {
        UsageTrend before = usage.getTrend(7);
        long author = user("0 days");
        user("8 days");
        long feed = jdbc.queryForObject("INSERT INTO feeds (user_id, content) VALUES (?, '글') RETURNING id", Long.class, author);
        jdbc.update("INSERT INTO comments (feed_id, user_id, content) VALUES (?, ?, '댓글')", feed, author);
        jdbc.update("INSERT INTO comments (feed_id, user_id, content, deleted_at) VALUES (?, ?, '삭제', now())", feed, author);

        UsageTrend after = usage.getTrend(7);

        assertThat(after.daily()).hasSize(7);
        assertThat(after.daily().getLast().signups() - before.daily().getLast().signups()).isEqualTo(1);
        assertThat(after.previous().signups() - before.previous().signups()).isEqualTo(1);
        assertThat(after.daily().getLast().feeds() - before.daily().getLast().feeds()).isEqualTo(1);
        assertThat(after.daily().getLast().comments() - before.daily().getLast().comments()).isEqualTo(1);
        // 기간에 가입한 회원 중 게시물을 올린 회원만 늘고, 장소 저장은 그대로
        assertThat(after.activation().signups() - before.activation().signups()).isEqualTo(1);
        assertThat(after.activation().posted() - before.activation().posted()).isEqualTo(1);
        assertThat(after.activation().savedPlace()).isEqualTo(before.activation().savedPlace());
    }

    @Test
    @DisplayName("대기 중인 신고가 없으면 비고, 있으면 가장 오래된 시각을 준다")
    void oldestWaitingReport() {
        jdbc.update("UPDATE reports SET status = 'RESOLVED' WHERE status = 'PENDING'");
        assertThat(usage.getTrend(30).waiting().oldestReportAt()).isNull();

        long reporter = user("0 days");
        jdbc.update("INSERT INTO reports (reporter_id, target_type, target_id, reason, created_at) VALUES (?, 'USER', ?, 'SPAM', now() - INTERVAL '3 days')",
                reporter, reporter);

        assertThat(usage.getTrend(30).waiting().oldestReportAt()).isNotNull();
    }

    @Test
    @DisplayName("7, 30, 90일 밖의 기간은 거절한다")
    void rejectsOtherPeriods() {
        assertThatThrownBy(() -> usage.getTrend(14)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> usage.getTrend(0)).isInstanceOf(BusinessException.class);
    }

    private long user(String ago) {
        return jdbc.queryForObject("INSERT INTO users (username, created_at) VALUES (?, now() - ?::interval) RETURNING id",
                Long.class, "u_" + UUID.randomUUID().toString().substring(0, 8), ago);
    }
}
