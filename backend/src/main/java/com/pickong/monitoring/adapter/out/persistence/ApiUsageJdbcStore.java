package com.pickong.monitoring.adapter.out.persistence;

import com.pickong.monitoring.application.dto.ApiUsageView.Alert;
import com.pickong.monitoring.application.dto.ApiUsageView.Day;
import com.pickong.monitoring.application.port.out.ApiUsageStore;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

@Component
public class ApiUsageJdbcStore implements ApiUsageStore {
    private static final String POLICY_COLUMNS = "SELECT api_id, display_name, purpose, monthly_limit, block_on_limit FROM api_usage_policies";
    private static final RowMapper<Policy> POLICY = (rs, row) -> new Policy(rs.getString(1), rs.getString(2),
            rs.getString(3), rs.getObject(4, Integer.class), rs.getBoolean(5));

    private final JdbcTemplate jdbc;

    public ApiUsageJdbcStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Policy> policies() {
        return jdbc.query(POLICY_COLUMNS + " ORDER BY api_id", POLICY);
    }

    @Override
    public Optional<Policy> lockPolicy(String apiId) {
        return jdbc.query(POLICY_COLUMNS + " WHERE api_id = ? FOR UPDATE", POLICY, apiId).stream().findFirst();
    }

    @Override
    public void updatePolicy(Policy policy, OffsetDateTime now) {
        jdbc.update("""
                UPDATE api_usage_policies SET monthly_limit = ?, block_on_limit = ?, updated_at = ? WHERE api_id = ?
                """, policy.monthlyLimit(), policy.blockOnLimit(), now, policy.apiId());
    }

    @Override
    public Counts monthlyCounts(String apiId, String month) {
        return jdbc.query("""
                SELECT call_count, failed_count FROM api_usage_months WHERE api_id = ? AND year_month = ?
                """, rs -> rs.next() ? new Counts(rs.getInt(1), rs.getInt(2)) : new Counts(0, 0), apiId, month);
    }

    @Override
    public List<Day> dailyCounts(String apiId, LocalDate through) {
        return jdbc.query("""
                SELECT (?::date - n) AS day, coalesce(d.call_count, 0)
                  FROM generate_series(6, 0, -1) AS days(n)
                  LEFT JOIN api_usage_days d ON d.api_id = ? AND d.usage_date = (?::date - n)
                 ORDER BY day
                """, (rs, row) -> new Day(rs.getObject(1, LocalDate.class).toString(), rs.getInt(2)), through, apiId, through);
    }

    @Override
    public List<Alert> sentAlerts(String apiId, String month) {
        return jdbc.query("""
                SELECT threshold, sent_at FROM api_usage_alerts
                 WHERE api_id = ? AND year_month = ? AND sent_at IS NOT NULL ORDER BY threshold
                """, (rs, row) -> new Alert(rs.getInt(1), rs.getObject(2, OffsetDateTime.class)), apiId, month);
    }

    @Override
    public void enqueueAlerts(Policy policy, String month, int calls, OffsetDateTime now) {
        if (policy.monthlyLimit() == null || (long) calls * 100 < (long) policy.monthlyLimit() * 80) {
            return;
        }
        jdbc.update("""
                INSERT INTO api_usage_alerts (api_id, year_month, threshold, call_count, monthly_limit, next_attempt_at)
                SELECT ?, ?, threshold, ?, ?, ?
                  FROM (VALUES (80), (100)) AS limits(threshold)
                 WHERE CAST(? AS bigint) * 100 >= CAST(? AS bigint) * threshold
                ON CONFLICT (api_id, year_month, threshold) DO NOTHING
                """, policy.apiId(), month, calls, policy.monthlyLimit(), now, calls, policy.monthlyLimit());
    }

    @Override
    public int addAttempt(String apiId, String month, LocalDate date, OffsetDateTime now) {
        int calls = jdbc.queryForObject("""
                INSERT INTO api_usage_months (api_id, year_month, call_count, updated_at)
                VALUES (?, ?, 1, ?)
                ON CONFLICT (api_id, year_month) DO UPDATE
                    SET call_count = api_usage_months.call_count + 1, updated_at = EXCLUDED.updated_at
                RETURNING call_count
                """, Integer.class, apiId, month, now);
        jdbc.update("""
                INSERT INTO api_usage_days (api_id, usage_date, call_count) VALUES (?, ?, 1)
                ON CONFLICT (api_id, usage_date) DO UPDATE SET call_count = api_usage_days.call_count + 1
                """, apiId, date);
        return calls;
    }

    @Override
    public void addFailure(String apiId, String month, OffsetDateTime now) {
        jdbc.update("""
                UPDATE api_usage_months
                   SET failed_count = failed_count + 1, updated_at = ?
                 WHERE api_id = ? AND year_month = ? AND failed_count < call_count
                """, now, apiId, month);
    }

    @Override
    public Optional<PendingAlert> lockNextAlert(OffsetDateTime now) {
        return jdbc.query("""
                SELECT a.api_id, a.year_month, a.threshold, a.call_count, a.monthly_limit, p.display_name
                  FROM api_usage_alerts a
                  JOIN api_usage_policies p ON p.api_id = a.api_id
                 WHERE a.sent_at IS NULL AND a.next_attempt_at <= ?
                 ORDER BY a.next_attempt_at, a.api_id, a.year_month, a.threshold
                 LIMIT 1 FOR UPDATE OF a SKIP LOCKED
                """, (rs, row) -> new PendingAlert(rs.getString(1), rs.getString(2), rs.getInt(3),
                rs.getInt(4), rs.getInt(5), rs.getString(6)), now).stream().findFirst();
    }

    @Override
    public void markSent(PendingAlert alert, OffsetDateTime sentAt) {
        jdbc.update("""
                UPDATE api_usage_alerts SET sent_at = ? WHERE api_id = ? AND year_month = ? AND threshold = ?
                """, sentAt, alert.apiId(), alert.month(), alert.threshold());
    }

    @Override
    public void defer(PendingAlert alert, OffsetDateTime nextAttemptAt) {
        jdbc.update("""
                UPDATE api_usage_alerts SET next_attempt_at = ? WHERE api_id = ? AND year_month = ? AND threshold = ?
                """, nextAttemptAt, alert.apiId(), alert.month(), alert.threshold());
    }
}
