package com.pickong.inquiry.adapter.out.persistence.query;

import com.pickong.inquiry.application.dto.AdminInquiryView;
import com.pickong.inquiry.application.port.out.AdminInquiryQueryPort;
import com.pickong.inquiry.domain.vo.InquiryStatus;
import com.pickong.inquiry.domain.vo.InquiryIssueKind;
import com.pickong.inquiry.domain.vo.InquiryRootCause;
import com.pickong.inquiry.domain.vo.InquiryType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 관리자 문의 목록. users는 접수한 회원 아이디만 읽음 */
@Repository
public class AdminInquiryQueryAdapter implements AdminInquiryQueryPort {

    private final JdbcTemplate jdbc;

    public AdminInquiryQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AdminInquiryView> recent(InquiryStatus status, int limit) {
        // status가 null이면 전체
        String filter = status == null ? null : status.name();
        return jdbc.query("""
                SELECT i.public_id, i.type, i.content, i.status, u.username, i.created_at, i.processed_at,
                       i.issue_kind, i.root_cause, v.public_id AS improvement_id
                  FROM user_inquiries i
                  JOIN users u ON u.id = i.user_id
                  LEFT JOIN voc_improvements v ON v.id = i.improvement_id
                 WHERE (?::text IS NULL OR i.status = ?)
                 ORDER BY i.created_at DESC, i.id DESC
                 LIMIT ?
                """, (rs, row) -> new AdminInquiryView(rs.getObject("public_id", UUID.class),
                        InquiryType.valueOf(rs.getString("type")), rs.getString("content"),
                        InquiryStatus.valueOf(rs.getString("status")), rs.getString("username"),
                        rs.getObject("created_at", OffsetDateTime.class),
                        rs.getObject("processed_at", OffsetDateTime.class),
                        rs.getString("issue_kind") == null ? null : InquiryIssueKind.valueOf(rs.getString("issue_kind")),
                        rs.getString("root_cause") == null ? null : InquiryRootCause.valueOf(rs.getString("root_cause")),
                        rs.getObject("improvement_id", UUID.class)),
                filter, filter, limit);
    }
}
