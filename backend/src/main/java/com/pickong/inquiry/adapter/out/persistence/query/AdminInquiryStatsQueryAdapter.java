package com.pickong.inquiry.adapter.out.persistence.query;

import com.pickong.inquiry.application.port.out.AdminInquiryStatsPort;
import com.pickong.inquiry.domain.vo.InquiryStatus;
import com.pickong.inquiry.domain.vo.InquiryType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** VOC 분석 집계. admins는 처리한 관리자 이름만 읽음 */
@Repository
public class AdminInquiryStatsQueryAdapter implements AdminInquiryStatsPort {

    private static final String ZONE = "Asia/Seoul";

    private final JdbcTemplate jdbc;

    public AdminInquiryStatsQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Bucket> buckets(OffsetDateTime from, OffsetDateTime to) {
        return jdbc.query("""
                SELECT (i.created_at AT TIME ZONE ?)::date AS day, i.type, i.status, a.username AS admin_name,
                       count(*) AS cnt,
                       COALESCE(sum(EXTRACT(EPOCH FROM (i.processed_at - i.created_at)))
                                FILTER (WHERE i.status = 'RESOLVED'), 0) AS resolve_seconds
                  FROM user_inquiries i
                  LEFT JOIN admins a ON a.id = i.processed_by
                 WHERE i.created_at >= ? AND i.created_at < ?
                 GROUP BY 1, 2, 3, 4
                """, (rs, row) -> new Bucket(rs.getObject("day", LocalDate.class),
                        InquiryType.valueOf(rs.getString("type")), InquiryStatus.valueOf(rs.getString("status")),
                        rs.getString("admin_name"), rs.getLong("cnt"), rs.getDouble("resolve_seconds")),
                ZONE, from, to);
    }

    @Override
    public long count(OffsetDateTime from, OffsetDateTime to) {
        Long count = jdbc.queryForObject(
                "SELECT count(*) FROM user_inquiries WHERE created_at >= ? AND created_at < ?", Long.class, from, to);
        return count == null ? 0 : count;
    }

    @Override
    public Pending pending(OffsetDateTime staleBefore) {
        return jdbc.queryForObject("""
                SELECT min(created_at) AS oldest, count(*) FILTER (WHERE created_at <= ?) AS stale
                  FROM user_inquiries
                 WHERE status = 'PENDING'
                """, (rs, row) -> new Pending(rs.getObject("oldest", OffsetDateTime.class), rs.getLong("stale")),
                staleBefore);
    }
}
