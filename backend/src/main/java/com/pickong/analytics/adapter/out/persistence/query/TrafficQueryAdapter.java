package com.pickong.analytics.adapter.out.persistence.query;

import com.pickong.analytics.application.port.out.TrafficQueryPort;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 유입과 재방문. users는 가입일과 회원 id만 읽음 */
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

    // 첫 방문은 기간 밖도 포함. 같은 브라우저의 비로그인 행만 그 회원의 방문. 다른 회원이 로그인한 행은 아님
    private static final String SIGNUP_SOURCE = """
            SELECT first_visit.source AS source, count(*) AS total
              FROM users AS member
              LEFT JOIN LATERAL (
                    SELECT visit.source
                      FROM daily_visits AS visit
                     WHERE visit.user_id = member.id
                        OR (visit.user_id IS NULL
                            AND visit.visitor_id IN (
                                   SELECT linked.visitor_id FROM daily_visits AS linked WHERE linked.user_id = member.id
                               ))
                     ORDER BY visit.visit_date, visit.first_seen_at, visit.user_id NULLS FIRST
                     LIMIT 1
                   ) AS first_visit ON TRUE
             WHERE (member.created_at AT TIME ZONE 'Asia/Seoul')::date BETWEEN ? AND ?
             GROUP BY first_visit.source
            """;

    // 같은 날 로그인 행이 있으면 회원. 비로그인만 있으면 손님
    private static final String VISIT_SPLIT = """
            SELECT visit_date,
                   count(*) FILTER (WHERE logged_in) AS members,
                   count(*) FILTER (WHERE NOT logged_in) AS guests
              FROM (
                    SELECT visit_date, visitor_id, bool_or(user_id IS NOT NULL) AS logged_in
                      FROM daily_visits
                     WHERE visit_date BETWEEN ? AND ?
                     GROUP BY visit_date, visitor_id
                   ) AS people
             GROUP BY visit_date
            """;

    private static final String ACTIVE = """
            SELECT count(DISTINCT user_id) FILTER (WHERE visit_date = ?) AS dau,
                   count(DISTINCT user_id) FILTER (WHERE visit_date >= ?) AS wau,
                   count(DISTINCT user_id) AS mau
              FROM daily_visits
             WHERE user_id IS NOT NULL
               AND visit_date BETWEEN ? AND ?
            """;

    private static final String COHORT_SIZE = """
            SELECT (date_trunc('week', created_at AT TIME ZONE 'Asia/Seoul'))::date AS week_start,
                   count(*) AS total
              FROM users
             WHERE (created_at AT TIME ZONE 'Asia/Seoul')::date BETWEEN ? AND ?
             GROUP BY 1
            """;

    // 가입한 주 자체는 빼고, 일요일이 asOf 이전인 주만 셈
    private static final String COHORT_RETAINED = """
            WITH cohort AS (
                SELECT id,
                       (date_trunc('week', created_at AT TIME ZONE 'Asia/Seoul'))::date AS week_start
                  FROM users
                 WHERE (created_at AT TIME ZONE 'Asia/Seoul')::date BETWEEN ? AND ?
            )
            SELECT cohort.week_start,
                   ((visit.visit_date - cohort.week_start) / 7) AS week_offset,
                   count(DISTINCT cohort.id) AS total
              FROM cohort
              JOIN daily_visits AS visit ON visit.user_id = cohort.id
             WHERE visit.visit_date <= ?
               AND (visit.visit_date - cohort.week_start) / 7 >= 1
               AND cohort.week_start + ((visit.visit_date - cohort.week_start) / 7) * 7 + 6 <= ?
             GROUP BY 1, 2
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

    @Override
    public List<VisitSplit> visitSplit(LocalDate from, LocalDate to) {
        return jdbc.query(VISIT_SPLIT,
                (rs, row) -> new VisitSplit(rs.getObject("visit_date", LocalDate.class), rs.getLong("members"),
                        rs.getLong("guests")),
                from, to);
    }

    @Override
    public ActiveMembers activeMembers(LocalDate mauFrom, LocalDate wauFrom, LocalDate asOf) {
        return jdbc.queryForObject(ACTIVE,
                (rs, row) -> new ActiveMembers(rs.getLong("dau"), rs.getLong("wau"), rs.getLong("mau")),
                asOf, wauFrom, mauFrom, asOf);
    }

    @Override
    public List<CohortSize> cohortSizes(LocalDate from, LocalDate to) {
        return jdbc.query(COHORT_SIZE,
                (rs, row) -> new CohortSize(rs.getObject("week_start", LocalDate.class), rs.getLong("total")),
                from, to);
    }

    @Override
    public List<CohortWeek> cohortRetained(LocalDate from, LocalDate to, LocalDate asOf) {
        return jdbc.query(COHORT_RETAINED,
                (rs, row) -> new CohortWeek(rs.getObject("week_start", LocalDate.class), rs.getInt("week_offset"),
                        rs.getLong("total")),
                from, to, asOf, asOf);
    }
}
