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

    // 브라우저 식별자까지 바꿔야 같은 브라우저의 다른 기록과 이어지지 않음
    @Override
    public void anonymize(long userId) {
        jdbc.update("UPDATE daily_visits SET user_id = NULL, visitor_id = gen_random_uuid() WHERE user_id = ?", userId);
    }

    @Override
    public int deleteBefore(LocalDate date) {
        return jdbc.update("DELETE FROM daily_visits WHERE visit_date < ?", date);
    }
}
