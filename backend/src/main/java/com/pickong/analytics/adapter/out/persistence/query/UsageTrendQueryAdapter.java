package com.pickong.analytics.adapter.out.persistence.query;

import com.pickong.analytics.application.dto.UsageTrend;
import com.pickong.analytics.application.port.out.UsageTrendQueryPort;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 이용 추이 집계. 다른 모듈 테이블을 읽기 전용으로 조회. 취소한 반응은 행이 없어 세지 않음 */
@Component
public class UsageTrendQueryAdapter implements UsageTrendQueryPort {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final JdbcTemplate jdbc;

    public UsageTrendQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<UsageTrend.Day> daily(LocalDate from, LocalDate to) {
        Map<LocalDate, Long> visitors = counts(
                "SELECT visit_date, count(DISTINCT visitor_id) FROM daily_visits WHERE visit_date >= ? GROUP BY 1", from);
        Map<LocalDate, Long> signups = createdPerDay("users", "TRUE", from);
        Map<LocalDate, Long> feeds = createdPerDay("feeds", "deleted_at IS NULL", from);
        Map<LocalDate, Long> likes = createdPerDay("feed_likes", "TRUE", from);
        Map<LocalDate, Long> comments = createdPerDay("comments", "deleted_at IS NULL", from);
        Map<LocalDate, Long> bookmarks = createdPerDay("feed_bookmarks", "TRUE", from);
        Map<LocalDate, Long> places = createdPerDay("saved_places", "TRUE", from);
        return from.datesUntil(to.plusDays(1))
                .map(day -> new UsageTrend.Day(day, visitors.getOrDefault(day, 0L), signups.getOrDefault(day, 0L),
                        feeds.getOrDefault(day, 0L), likes.getOrDefault(day, 0L), comments.getOrDefault(day, 0L),
                        bookmarks.getOrDefault(day, 0L), places.getOrDefault(day, 0L)))
                .toList();
    }

    @Override
    public UsageTrend.Activation activation(LocalDate from) {
        return jdbc.queryForObject("""
                SELECT count(*),
                       count(*) FILTER (WHERE EXISTS (SELECT 1 FROM saved_places s WHERE s.user_id = u.id)),
                       count(*) FILTER (WHERE EXISTS (SELECT 1 FROM feeds f WHERE f.user_id = u.id AND f.deleted_at IS NULL))
                  FROM users u
                 WHERE u.created_at >= ? AND u.status <> 'WITHDRAWN'
                """, (rs, row) -> new UsageTrend.Activation(rs.getLong(1), rs.getLong(2), rs.getLong(3)), startOf(from));
    }

    @Override
    public UsageTrend.Waiting waiting() {
        return jdbc.queryForObject("""
                SELECT (SELECT min(created_at) FROM reports WHERE status = 'PENDING'),
                       (SELECT min(submitted_at) FROM place_submissions WHERE status = 'PENDING')
                """, (rs, row) -> new UsageTrend.Waiting(time(rs, 1), time(rs, 2)));
    }

    @Override
    public UsageTrend.Ai ai(LocalDate previousFrom, LocalDate from) {
        OffsetDateTime start = startOf(from);
        return jdbc.queryForObject("""
                SELECT count(*) FILTER (WHERE created_at >= ?),
                       count(*) FILTER (WHERE created_at >= ? AND status = 'FAILED'),
                       COALESCE(sum(cost_usd) FILTER (WHERE created_at >= ?), 0),
                       COALESCE(sum(cost_usd) FILTER (WHERE created_at < ?), 0)
                  FROM import_extraction_runs
                 WHERE created_at >= ?
                """, (rs, row) -> new UsageTrend.Ai(rs.getLong(1), rs.getLong(2), rs.getBigDecimal(3), rs.getBigDecimal(4)),
                start, start, start, start, startOf(previousFrom));
    }

    // table과 condition은 이 클래스의 상수만 넘김
    private Map<LocalDate, Long> createdPerDay(String table, String condition, LocalDate from) {
        return counts("SELECT (created_at AT TIME ZONE 'Asia/Seoul')::date, count(*) FROM " + table
                + " WHERE created_at >= ? AND " + condition + " GROUP BY 1", startOf(from));
    }

    private Map<LocalDate, Long> counts(String sql, Object from) {
        Map<LocalDate, Long> result = new HashMap<>();
        jdbc.query(sql, rs -> {
            result.put(rs.getObject(1, LocalDate.class), rs.getLong(2));
        }, from);
        return result;
    }

    private static OffsetDateTime time(ResultSet rs, int column) throws java.sql.SQLException {
        return rs.getObject(column, OffsetDateTime.class);
    }

    private static OffsetDateTime startOf(LocalDate date) {
        return date.atStartOfDay(KOREA).toOffsetDateTime();
    }
}
