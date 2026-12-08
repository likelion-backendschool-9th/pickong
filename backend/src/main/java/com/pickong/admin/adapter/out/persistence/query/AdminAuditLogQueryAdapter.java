package com.pickong.admin.adapter.out.persistence.query;

import com.pickong.admin.application.dto.AdminAuditLogFilter;
import com.pickong.admin.application.dto.AdminAuditLogPage;
import com.pickong.admin.application.port.out.AdminAuditLogQueryPort;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 작업 기록 조회. 대상 이름을 붙이려고 users, places, admins를 읽기 전용으로 JOIN */
@Component
public class AdminAuditLogQueryAdapter implements AdminAuditLogQueryPort {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final JdbcTemplate jdbc;

    public AdminAuditLogQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AdminAuditLogPage.Item> find(AdminAuditLogFilter filter, int limit, long offset) {
        StringBuilder sql = new StringBuilder("""
                SELECT l.id, l.created_at, a.username, a.role, l.action_type, l.target_type, l.target_id,
                       COALESCE('@' || u.username, p.name, t.username, ib.ip) AS target_name, l.reason, l.detail, l.source_report_id
                  FROM admin_action_logs l
                  JOIN admins a ON a.id = l.admin_id
                  LEFT JOIN users u ON l.target_type = 'USER' AND u.id = l.target_id
                  LEFT JOIN places p ON l.target_type = 'PLACE' AND p.id = l.target_id
                  LEFT JOIN admins t ON l.target_type = 'ADMIN' AND t.id = l.target_id
                  LEFT JOIN admin_ip_blocks ib ON l.target_type = 'IP_BLOCK' AND ib.id = l.target_id
                 WHERE TRUE
                """);
        List<Object> args = new ArrayList<>();
        if (filter.actionType() != null) {
            sql.append(" AND l.action_type = ?");
            args.add(filter.actionType());
        }
        if (filter.adminUsername() != null) {
            sql.append(" AND a.username = ?");
            args.add(filter.adminUsername());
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
        return jdbc.query(sql.toString(), (rs, row) -> new AdminAuditLogPage.Item(rs.getLong("id"),
                rs.getObject("created_at", OffsetDateTime.class), rs.getString("username"), rs.getString("role"),
                rs.getString("action_type"), rs.getString("target_type"), rs.getObject("target_id", Long.class),
                rs.getString("target_name"), rs.getString("reason"), rs.getString("detail"),
                rs.getObject("source_report_id", Long.class)), args.toArray());
    }

    private static OffsetDateTime startOf(LocalDate date) {
        return date.atStartOfDay(KST).toOffsetDateTime();
    }
}
