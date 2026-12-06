package com.pickong.analytics.adapter.out.persistence;

import com.pickong.analytics.application.port.out.VisitPort;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class VisitPersistenceAdapter implements VisitPort {

    private final JdbcTemplate jdbc;

    public VisitPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insertIfAbsent(LocalDate date, UUID visitorId, Long userId, String source) {
        jdbc.update("""
                INSERT INTO daily_visits (visit_date, visitor_id, user_id, source)
                VALUES (?, ?, ?, ?)
                ON CONFLICT DO NOTHING
                """, date, visitorId, userId, source);
    }

    // 브라우저 식별자까지 바꿔야 같은 브라우저의 다른 기록과 이어지지 않음. 그 브라우저의 비로그인 기록도 함께 바꿈.
    // 같은 날의 비로그인 행과 회원 행은 이미 방문자 1명이다. 행마다 UUID를 바꾸면 둘 다 user_id가 비워져 2명이 된다.
    @Override
    public void anonymize(long userId) {
        jdbc.update("""
                DELETE FROM daily_visits AS anon
                 WHERE anon.user_id IS NULL
                   AND EXISTS (
                       SELECT 1 FROM daily_visits AS member
                        WHERE member.user_id = ?
                          AND member.visit_date = anon.visit_date
                          AND member.visitor_id = anon.visitor_id
                   )
                """, userId);
        jdbc.update("""
                UPDATE daily_visits AS visit
                   SET user_id = NULL, visitor_id = mapped.new_id
                  FROM (
                      SELECT visitor_id, gen_random_uuid() AS new_id
                        FROM daily_visits
                       WHERE user_id = ?
                       GROUP BY visitor_id
                  ) AS mapped
                 WHERE visit.visitor_id = mapped.visitor_id
                   AND (visit.user_id = ? OR visit.user_id IS NULL)
                """, userId, userId);
    }

    @Override
    public int deleteBefore(LocalDate date) {
        return jdbc.update("DELETE FROM daily_visits WHERE visit_date < ?", date);
    }
}
