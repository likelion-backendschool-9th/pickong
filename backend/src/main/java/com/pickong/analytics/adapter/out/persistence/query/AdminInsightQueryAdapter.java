package com.pickong.analytics.adapter.out.persistence.query;

import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;
import com.pickong.analytics.application.port.out.AdminInsightQueryPort;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 탈퇴와 콘텐츠 성과 집계. 다른 모듈 테이블을 읽기 전용으로 조회 */
@Component
public class AdminInsightQueryAdapter implements AdminInsightQueryPort {

    /** 모두가 볼 수 있는 게시물: 삭제, 숨김, 나만 보기, 탈퇴한 작성자 제외 */
    private static final String PUBLIC_FEEDS = """
             FROM feeds f
             JOIN users u ON u.id = f.user_id AND u.status NOT IN ('WITHDRAWN', 'WITHDRAWN_PENDING')
            WHERE f.deleted_at IS NULL AND f.hidden_at IS NULL AND f.visibility = 'PUBLIC'
            """;

    private final JdbcTemplate jdbc;

    public AdminInsightQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public WithdrawalStats withdrawals() {
        long[] users = jdbc.queryForObject("""
                SELECT count(*), count(*) FILTER (WHERE status IN ('WITHDRAWN', 'WITHDRAWN_PENDING')) FROM users
                """, (rs, row) -> new long[] {rs.getLong(1), rs.getLong(2)});
        return new WithdrawalStats(users[0], users[1],
                jdbc.query("SELECT reason, count(*) FROM withdrawal_reasons GROUP BY reason ORDER BY count(*) DESC, reason",
                        (rs, row) -> new WithdrawalStats.Reason(rs.getString(1), rs.getLong(2))),
                jdbc.query("""
                        SELECT to_char(requested_on, 'YYYY-MM') AS month, count(*) FROM withdrawal_reasons
                         GROUP BY month ORDER BY month DESC LIMIT 12
                        """, (rs, row) -> new WithdrawalStats.Month(rs.getString(1), rs.getLong(2))),
                jdbc.query("""
                        SELECT requested_on, reason, detail FROM withdrawal_reasons
                         WHERE detail IS NOT NULL AND btrim(detail) <> ''
                         ORDER BY requested_on DESC, id DESC LIMIT 20
                        """, (rs, row) -> new WithdrawalStats.Detail(rs.getObject(1, LocalDate.class), rs.getString(2), rs.getString(3))));
    }

    @Override
    public ContentPerformance contentPerformance() {
        return new ContentPerformance(
                jdbc.query("""
                        SELECT f.public_id, COALESCE(NULLIF(split_part(f.content, chr(10), 1), ''), '') AS title,
                               u.username, f.like_count, f.bookmark_count, f.comment_count
                        """ + PUBLIC_FEEDS + """
                         ORDER BY f.like_count + f.bookmark_count + f.comment_count DESC, f.id DESC LIMIT 10
                        """, (rs, row) -> new ContentPerformance.TopFeed(rs.getObject(1, UUID.class), rs.getString(2),
                        rs.getString(3), rs.getLong(4), rs.getLong(5), rs.getLong(6))),
                jdbc.query("""
                        SELECT p.name, p.region, count(*) FROM saved_places s
                          JOIN places p ON p.id = s.place_id AND p.deleted_at IS NULL
                         GROUP BY p.id, p.name, p.region ORDER BY count(*) DESC, p.id LIMIT 10
                        """, (rs, row) -> new ContentPerformance.TopPlace(rs.getString(1), rs.getString(2), rs.getLong(3))),
                jdbc.query("""
                        SELECT p.region, count(DISTINCT f.id)
                          FROM feeds f
                          JOIN users u ON u.id = f.user_id AND u.status NOT IN ('WITHDRAWN', 'WITHDRAWN_PENDING')
                          JOIN feed_places fp ON fp.feed_id = f.id
                          JOIN places p ON p.id = fp.place_id AND p.deleted_at IS NULL
                         WHERE f.deleted_at IS NULL AND f.hidden_at IS NULL AND f.visibility = 'PUBLIC' AND p.region IS NOT NULL
                         GROUP BY p.region ORDER BY count(DISTINCT f.id) DESC, p.region LIMIT 10
                        """, (rs, row) -> new ContentPerformance.Count(rs.getString(1), rs.getLong(2))),
                jdbc.query("SELECT u.username, count(*) " + PUBLIC_FEEDS + """
                         GROUP BY u.id, u.username ORDER BY count(*) DESC, u.id LIMIT 10
                        """, (rs, row) -> new ContentPerformance.Count(rs.getString(1), rs.getLong(2))));
    }
}
