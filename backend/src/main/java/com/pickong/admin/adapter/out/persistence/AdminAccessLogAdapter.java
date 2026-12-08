package com.pickong.admin.adapter.out.persistence;

import com.pickong.admin.application.dto.AdminAccessLogEntry;
import com.pickong.admin.application.dto.AdminAccessLogFilter;
import com.pickong.admin.application.dto.AdminAccessLogPage;
import com.pickong.admin.application.port.out.AdminAccessLogPort;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** admin_access_logs 기록과 조회 (#502). 계정 아이디 · 역할과 지금 차단 여부를 붙여 읽습니다 */
@Component
public class AdminAccessLogAdapter implements AdminAccessLogPort {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final JdbcTemplate jdbc;

    public AdminAccessLogAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void append(AdminAccessLogEntry entry) {
        jdbc.update("""
                INSERT INTO admin_access_logs (admin_id, username, event, failure_reason, ip, user_agent, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, entry.adminId(), entry.username(), entry.event().name(),
                entry.failureReason() == null ? null : entry.failureReason().name(), entry.ip(), entry.userAgent(),
                entry.createdAt());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminAccessLogPage.Item> find(AdminAccessLogFilter filter, Long operatorViewerId, OffsetDateTime now,
            int limit, long offset) {
        List<Object> args = new ArrayList<>();
        args.add(now);
        StringBuilder sql = new StringBuilder("""
                SELECT l.id, l.created_at, l.event, l.failure_reason, l.admin_id, COALESCE(a.username, l.username) AS username,
                       a.role, l.ip, l.user_agent,
                       EXISTS (SELECT 1 FROM admin_ip_blocks b WHERE b.ip = l.ip AND b.released_at IS NULL
                                  AND (b.expires_at IS NULL OR b.expires_at > ?)) AS ip_blocked
                  FROM admin_access_logs l
                  LEFT JOIN admins a ON a.id = l.admin_id
                 WHERE TRUE
                """);
        if (operatorViewerId != null) {
            sql.append(" AND (l.admin_id IS NULL OR l.admin_id = ? OR a.role = 'STAFF')");
            args.add(operatorViewerId);
        }
        if (filter.event() != null) {
            sql.append(" AND l.event = ?");
            args.add(filter.event());
        }
        if (filter.ip() != null) {
            sql.append(" AND l.ip = ?");
            args.add(filter.ip());
        }
        if (filter.username() != null) {
            sql.append(" AND (l.username = ? OR a.username = ?)");
            args.add(filter.username());
            args.add(filter.username());
        }
        if (filter.adminId() != null) {
            sql.append(" AND l.admin_id = ?");
            args.add(filter.adminId());
        }
        if (filter.from() != null) {
            sql.append(" AND l.created_at >= ?");
            args.add(startOf(filter.from()));
        }
        if (filter.to() != null) {
            sql.append(" AND l.created_at < ?");
            args.add(startOf(filter.to().plusDays(1)));
        }
        sql.append(" ORDER BY l.created_at DESC, l.id DESC LIMIT ? OFFSET ?");
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql.toString(), (rs, row) -> new AdminAccessLogPage.Item(rs.getLong("id"),
                rs.getObject("created_at", OffsetDateTime.class), rs.getString("event"), rs.getString("failure_reason"),
                rs.getObject("admin_id", Long.class), rs.getString("username"), rs.getString("role"), rs.getString("ip"),
                rs.getString("user_agent"), rs.getBoolean("ip_blocked")), args.toArray());
    }

    private static OffsetDateTime startOf(LocalDate date) {
        return date.atStartOfDay(KST).toOffsetDateTime();
    }
}
