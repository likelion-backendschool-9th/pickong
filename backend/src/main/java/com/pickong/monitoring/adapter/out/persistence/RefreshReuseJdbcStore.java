package com.pickong.monitoring.adapter.out.persistence;

import com.pickong.monitoring.application.port.out.RefreshReuseStore;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class RefreshReuseJdbcStore implements RefreshReuseStore {

    private final JdbcTemplate jdbc;

    public RefreshReuseJdbcStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 같은 키가 동시에 와도 한 문장이라 건수가 빠지지 않습니다. */
    @Override
    public void increment(LocalDate day, String outcome, String reason, String elapsedBucket) {
        jdbc.update("""
                INSERT INTO refresh_reuse_days (usage_date, outcome, reason, elapsed_bucket, count)
                VALUES (?, ?, ?, ?, 1)
                ON CONFLICT (usage_date, outcome, reason, elapsed_bucket)
                DO UPDATE SET count = refresh_reuse_days.count + 1
                """, day, outcome, reason, elapsedBucket);
    }

    @Override
    public List<Row> countsSince(LocalDate fromInclusive) {
        return jdbc.query("""
                SELECT outcome, reason, elapsed_bucket, SUM(count)
                  FROM refresh_reuse_days
                 WHERE usage_date >= ?
                 GROUP BY outcome, reason, elapsed_bucket
                """, (rs, row) -> new Row(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4)), fromInclusive);
    }

    @Override
    public int deleteBefore(LocalDate day) {
        return jdbc.update("DELETE FROM refresh_reuse_days WHERE usage_date < ?", day);
    }
}
