package com.pickong.analytics.adapter.out.persistence.query;

import com.pickong.analytics.application.port.out.TrafficQueryPort;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 유입. users는 가입일과 회원 id만 읽음 */
@Repository
public class TrafficQueryAdapter implements TrafficQueryPort {

    // 기간 안에서 가장 먼저 남은 출처. 같은 시각이면 비로그인 행
    private static final String FIRST_SOURCE = """
            SELECT source, count(*) AS total
              FROM (
                    SELECT DISTINCT ON (visitor_id) source
                      FROM daily_visits
                     WHERE visit_date BETWEEN ? AND ?
                     ORDER BY visitor_id, visit_date, first_seen_at, user_id NULLS FIRST
                   ) AS first_visit
             GROUP BY source
            """;

    // 그날 처음 남은 출처. 기간 합계의 출처와 다를 수 있음
    private static final String DAILY_SOURCE = """
            SELECT visit_date, source, count(*) AS total
              FROM (
                    SELECT DISTINCT ON (visit_date, visitor_id) visit_date, source
                      FROM daily_visits
                     WHERE visit_date BETWEEN ? AND ?
                     ORDER BY visit_date, visitor_id, first_seen_at, user_id NULLS FIRST
                   ) AS day_visit
             GROUP BY visit_date, source
            """;

    // 첫 방문은 기간 밖도 포함. 같은 브라우저의 비로그인 행도 그 회원의 방문
    private static final String SIGNUP_SOURCE = """
            SELECT first_visit.source AS source, count(*) AS total
              FROM users AS member
              LEFT JOIN LATERAL (
                    SELECT visit.source
                      FROM daily_visits AS visit
                     WHERE visit.user_id = member.id
                        OR visit.visitor_id IN (
                               SELECT linked.visitor_id FROM daily_visits AS linked WHERE linked.user_id = member.id
                           )
                     ORDER BY visit.visit_date, visit.first_seen_at, visit.user_id NULLS FIRST
                     LIMIT 1
                   ) AS first_visit ON TRUE
             WHERE (member.created_at AT TIME ZONE 'Asia/Seoul')::date BETWEEN ? AND ?
             GROUP BY first_visit.source
            """;

    private final JdbcTemplate jdbc;

    public TrafficQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<SourceCount> visitorsByFirstSource(LocalDate from, LocalDate to) {
        return jdbc.query(FIRST_SOURCE, (rs, row) -> new SourceCount(rs.getString("source"), rs.getLong("total")),
                from, to);
    }

    @Override
    public List<DaySource> dailySources(LocalDate from, LocalDate to) {
        return jdbc.query(DAILY_SOURCE,
                (rs, row) -> new DaySource(rs.getObject("visit_date", LocalDate.class), rs.getString("source"),
                        rs.getLong("total")),
                from, to);
    }

    @Override
    public List<SourceCount> signupsByFirstSource(LocalDate from, LocalDate to) {
        return jdbc.query(SIGNUP_SOURCE, (rs, row) -> new SourceCount(rs.getString("source"), rs.getLong("total")),
                from, to);
    }
}
