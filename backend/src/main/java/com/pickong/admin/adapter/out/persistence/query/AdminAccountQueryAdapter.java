package com.pickong.admin.adapter.out.persistence.query;

import com.pickong.admin.application.dto.AdminAccountView;
import com.pickong.admin.application.port.out.AdminAccountQueryPort;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.admin.domain.vo.AdminStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 관리자 계정 목록 · 상세. 관리자 수가 적어 페이지 없이 한 번에 읽습니다 */
@Component
public class AdminAccountQueryAdapter implements AdminAccountQueryPort {

    private static final String SELECT = """
            SELECT a.id, a.username, a.role, a.status, a.status_reason, a.status_changed_at, c.username AS created_by_username,
                   a.last_login_at, a.created_at, COALESCE(l.action_count, 0) AS action_count, l.last_action_at
              FROM admins a
              LEFT JOIN admins c ON c.id = a.created_by
              LEFT JOIN (SELECT admin_id, COUNT(*) AS action_count, MAX(created_at) AS last_action_at
                           FROM admin_action_logs GROUP BY admin_id) l ON l.admin_id = a.id
            """;

    private final JdbcTemplate jdbc;

    public AdminAccountQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AdminAccountView> findAll() {
        return jdbc.query(SELECT + """
                 ORDER BY CASE a.role WHEN 'SUPER_ADMIN' THEN 0 WHEN 'OPERATOR' THEN 1 ELSE 2 END, a.username
                """, (rs, row) -> map(rs));
    }

    @Override
    public Optional<AdminAccountView> findById(long id) {
        return jdbc.query(SELECT + " WHERE a.id = ?", (rs, row) -> map(rs), id).stream().findFirst();
    }

    private static AdminAccountView map(ResultSet rs) throws SQLException {
        return new AdminAccountView(rs.getLong("id"), rs.getString("username"), AdminRole.valueOf(rs.getString("role")),
                AdminStatus.valueOf(rs.getString("status")), rs.getString("status_reason"),
                rs.getObject("status_changed_at", OffsetDateTime.class), rs.getString("created_by_username"),
                rs.getObject("last_login_at", OffsetDateTime.class), rs.getObject("created_at", OffsetDateTime.class),
                rs.getLong("action_count"), rs.getObject("last_action_at", OffsetDateTime.class));
    }
}
