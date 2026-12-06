package com.pickong.feed.adapter.out.persistence.query;

import com.pickong.feed.application.dto.AdminCommentPage;
import com.pickong.feed.application.port.out.AdminCommentQueryPort;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 관리자 댓글 목록. 작성자와 신고 수를 붙이려고 users, reports를 읽기 전용으로 JOIN */
@Component
public class AdminCommentQueryAdapter implements AdminCommentQueryPort {

    private final JdbcTemplate jdbc;

    public AdminCommentQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AdminCommentPage.Item> find(String search, boolean reportedOnly, boolean hiddenOnly, int limit, long offset) {
        StringBuilder sql = new StringBuilder("""
                SELECT c.id, f.public_id, c.content, u.username, u.display_name, c.parent_id, c.hidden_at, c.created_at,
                       COALESCE(r.report_count, 0) AS report_count
                  FROM comments c
                  JOIN feeds f ON f.id = c.feed_id
                  JOIN users u ON u.id = c.user_id
                  LEFT JOIN (SELECT target_id, count(*) AS report_count FROM reports
                              WHERE target_type = 'COMMENT' GROUP BY target_id) r ON r.target_id = c.id
                 WHERE c.deleted_at IS NULL AND f.deleted_at IS NULL
                """);
        List<Object> args = new ArrayList<>();
        if (!search.isEmpty()) {
            // 입력한 %, _는 글자 그대로 찾음
            String like = "%" + search.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            sql.append(" AND (c.content ILIKE ? OR u.username ILIKE ? OR u.display_name ILIKE ?)");
            args.add(like);
            args.add(like);
            args.add(like);
        }
        if (reportedOnly) {
            sql.append(" AND r.report_count > 0");
        }
        if (hiddenOnly) {
            sql.append(" AND c.hidden_at IS NOT NULL");
        }
        sql.append(" ORDER BY c.id DESC LIMIT ? OFFSET ?");
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql.toString(), (rs, row) -> {
            String username = rs.getString("username");
            String name = rs.getString("display_name");
            return new AdminCommentPage.Item(rs.getLong("id"), rs.getObject("public_id", UUID.class), rs.getString("content"),
                    username, name == null || name.isBlank() ? username : name, rs.getObject("parent_id") != null,
                    rs.getTimestamp("hidden_at") != null, rs.getLong("report_count"),
                    rs.getObject("created_at", OffsetDateTime.class));
        }, args.toArray());
    }
}
