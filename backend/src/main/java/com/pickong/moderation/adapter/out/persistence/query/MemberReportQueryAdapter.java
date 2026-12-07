package com.pickong.moderation.adapter.out.persistence.query;

import com.pickong.moderation.application.dto.ReceivedReport;
import com.pickong.moderation.application.dto.ReceivedReports;
import com.pickong.moderation.application.port.out.MemberReportQueryPort;
import com.pickong.moderation.domain.vo.ReportTargetType;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 회원 상세의 받은 신고. 사용자 목록과 같이 실제 작성자를 우선하고, 대상이 없으면 스냅샷 작성자를 씁니다.
 * 신고자 id는 읽지 않습니다. users·feeds·comments는 작성자 판별용 읽기입니다.
 */
@Component
public class MemberReportQueryAdapter implements MemberReportQueryPort {
    private final JdbcTemplate jdbc;

    public MemberReportQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public ReceivedReports findAgainstUser(long userId, int limit) {
        record ReportRow(ReceivedReport report, long total) {}
        List<ReportRow> rows = jdbc.query("""
                WITH report_authors AS (
                    SELECT r.id, r.target_type, r.reason, r.detail, r.status, r.created_at,
                           COALESCE(u.id, f.user_id, c.user_id) AS author_id, r.snapshot
                      FROM reports r
                      LEFT JOIN users u ON r.target_type = 'USER' AND u.id = r.target_id
                      LEFT JOIN feeds f ON r.target_type = 'FEED' AND f.id = r.target_id
                      LEFT JOIN comments c ON r.target_type = 'COMMENT' AND c.id = r.target_id
                ), matched AS (
                    SELECT id, target_type, reason, detail, status, created_at
                      FROM report_authors
                     WHERE author_id = ?
                        OR CASE WHEN author_id IS NULL AND pg_input_is_valid(snapshot, 'jsonb')
                                THEN ltrim(snapshot::json ->> 'reportedUserId', '+0') = ?
                                     AND json_typeof(snapshot::json -> 'reportedUserId') IN ('number', 'string')
                                     AND (snapshot::json ->> 'reportedUserId') ~ '^[+]?[0-9]+$'
                                ELSE false END
                )
                SELECT id, target_type, reason, detail, status, created_at, count(*) OVER () AS total
                  FROM matched
                 ORDER BY created_at DESC, id DESC
                 LIMIT ?
                """, (rs, row) -> new ReportRow(new ReceivedReport(rs.getLong("id"),
                ReportTargetType.valueOf(rs.getString("target_type")), rs.getString("reason"), rs.getString("detail"),
                rs.getString("status"), rs.getObject("created_at", OffsetDateTime.class)), rs.getLong("total")),
                userId, Long.toString(userId), limit);
        long total = rows.isEmpty() ? 0 : rows.getFirst().total();
        return new ReceivedReports(rows.stream().map(ReportRow::report).toList(), total);
    }
}
