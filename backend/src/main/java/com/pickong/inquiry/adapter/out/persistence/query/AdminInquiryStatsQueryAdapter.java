package com.pickong.inquiry.adapter.out.persistence.query;

import com.pickong.inquiry.application.port.out.AdminInquiryStatsPort;
import com.pickong.inquiry.domain.vo.InquiryStatus;
import com.pickong.inquiry.domain.vo.InquiryType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** VOC 분석 집계. admins는 처리한 관리자 이름만 읽음 */
@Repository
public class AdminInquiryStatsQueryAdapter implements AdminInquiryStatsPort {

    private final JdbcTemplate jdbc;

    public AdminInquiryStatsQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Bucket> buckets(OffsetDateTime from, OffsetDateTime to) {
        return jdbc.query("""
                SELECT (i.created_at AT TIME ZONE 'Asia/Seoul')::date AS day,
                       EXTRACT(ISODOW FROM (i.created_at AT TIME ZONE 'Asia/Seoul'))::int AS weekday,
                       EXTRACT(HOUR FROM (i.created_at AT TIME ZONE 'Asia/Seoul'))::int AS hour,
                       i.type, i.status, a.username AS admin_name, count(*) AS cnt,
                       COALESCE(sum(EXTRACT(EPOCH FROM (i.processed_at - i.created_at)))
                                FILTER (WHERE i.status = 'RESOLVED'), 0) AS resolve_seconds,
                       CASE WHEN i.status = 'RESOLVED'
                            THEN EXTRACT(EPOCH FROM (i.processed_at - i.created_at))
                            ELSE NULL END AS duration_seconds
                  FROM user_inquiries i
                  LEFT JOIN admins a ON a.id = i.processed_by
                 WHERE i.created_at >= ? AND i.created_at < ?
                 GROUP BY 1, 2, 3, 4, 5, 6, 9
                """, (rs, row) -> new Bucket(rs.getObject("day", LocalDate.class),
                        rs.getInt("weekday"), rs.getInt("hour"),
                        InquiryType.valueOf(rs.getString("type")), InquiryStatus.valueOf(rs.getString("status")),
                        rs.getString("admin_name"), rs.getLong("cnt"), rs.getDouble("resolve_seconds"),
                        rs.getDouble("duration_seconds")), from, to);
    }

    @Override
    public Map<InquiryType, Long> countsByType(OffsetDateTime from, OffsetDateTime to) {
        Map<InquiryType, Long> counts = new EnumMap<>(InquiryType.class);
        jdbc.query("""
                SELECT type, count(*) AS cnt FROM user_inquiries
                 WHERE created_at >= ? AND created_at < ?
                 GROUP BY type
                """, rs -> {
                    counts.put(InquiryType.valueOf(rs.getString("type")), rs.getLong("cnt"));
                }, from, to);
        return counts;
    }

    @Override
    public Members members(OffsetDateTime from, OffsetDateTime to) {
        return jdbc.queryForObject("""
                SELECT count(*) AS inquirers, count(*) FILTER (WHERE n >= 2) AS repeat
                  FROM (SELECT user_id, count(*) AS n FROM user_inquiries
                         WHERE created_at >= ? AND created_at < ?
                         GROUP BY user_id) per_member
                """, (rs, row) -> new Members(rs.getLong("inquirers"), rs.getLong("repeat")), from, to);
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
