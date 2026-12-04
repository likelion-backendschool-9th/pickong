package com.pickong.analytics.adapter.out.persistence.query;

import com.pickong.analytics.application.dto.ServiceStats;
import com.pickong.analytics.application.port.out.ServiceStatsQueryPort;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 다른 모듈 테이블(users, feeds, feed_places, places)은 개수만 읽음 (blueprint 6.1) */
@Repository
public class ServiceStatsQueryAdapter implements ServiceStatsQueryPort {

    // 첫 두 값은 기간의 시작과 끝. JOIN 조건의 날짜는 한국 시간
    private static final String DAILY_SQL = """
            SELECT d.day::date AS day, count(%s) AS total
              FROM generate_series(CAST(? AS date), CAST(? AS date), INTERVAL '1 day') AS d(day)
              LEFT JOIN %s
             GROUP BY d.day
             ORDER BY d.day
            """;

    private final JdbcTemplate jdbc;

    public ServiceStatsQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public ServiceStats find(LocalDate from, LocalDate today) {
        List<ServiceStats.DailyCount> visitors = daily("DISTINCT v.visitor_id",
                "daily_visits v ON v.visit_date = d.day::date", from, today);
        List<ServiceStats.DailyCount> signups = daily("u.id",
                "users u ON (u.created_at AT TIME ZONE 'Asia/Seoul')::date = d.day::date", from, today);
        List<ServiceStats.DailyCount> feeds = daily("f.id",
                "feeds f ON f.deleted_at IS NULL AND (f.created_at AT TIME ZONE 'Asia/Seoul')::date = d.day::date", from, today);
        return new ServiceStats(
                visitors.getLast().count(),
                count("SELECT count(*) FROM users WHERE status <> 'WITHDRAWN'"),
                count("SELECT count(*) FROM feeds WHERE deleted_at IS NULL"),
                count("SELECT count(*) FROM places WHERE deleted_at IS NULL"),
                visitors, signups, feeds,
                count("""
                        SELECT count(DISTINCT v.user_id) FROM daily_visits v JOIN users u ON u.id = v.user_id
                         WHERE u.status <> 'WITHDRAWN' AND v.visit_date >= CAST(? AS date) - 6
                        """, today),
                count("SELECT count(DISTINCT visitor_id) FROM daily_visits WHERE visit_date = ? AND user_id IS NOT NULL", today),
                // 지금 모두에게 보이는 게시물: 숨김과 활동 중이 아닌 작성자는 제외
                count("""
                        SELECT count(*) FROM feeds f JOIN users u ON u.id = f.user_id AND u.status = 'ACTIVE'
                         WHERE f.deleted_at IS NULL AND f.hidden_at IS NULL AND f.visibility = 'PUBLIC'
                        """),
                count("""
                        SELECT count(*) FROM feeds f
                         WHERE f.deleted_at IS NULL AND EXISTS (SELECT 1 FROM feed_places p WHERE p.feed_id = f.id)
                        """),
                jdbc.query("""
                        SELECT source, count(*) AS total FROM daily_visits
                         WHERE visit_date BETWEEN ? AND ?
                         GROUP BY source
                         ORDER BY total DESC, source
                         LIMIT 5
                        """,
                        (rs, row) -> new ServiceStats.SourceCount(rs.getString("source"), rs.getLong("total")),
                        from, today));
    }

    private List<ServiceStats.DailyCount> daily(String counted, String join, LocalDate from, LocalDate today) {
        return jdbc.query(DAILY_SQL.formatted(counted, join),
                (rs, row) -> new ServiceStats.DailyCount(rs.getObject("day", LocalDate.class), rs.getLong("total")),
                from, today);
    }

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }
}
