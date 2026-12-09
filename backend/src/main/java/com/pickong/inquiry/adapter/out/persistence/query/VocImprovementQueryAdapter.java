package com.pickong.inquiry.adapter.out.persistence.query;

import com.pickong.inquiry.application.port.out.VocImprovementQueryPort;
import com.pickong.inquiry.application.dto.VocImprovementView;
import com.pickong.inquiry.domain.vo.VocImprovementStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class VocImprovementQueryAdapter implements VocImprovementQueryPort {
    private final JdbcTemplate jdbc;
    public VocImprovementQueryAdapter(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Override
    public List<VocImprovementView> list() {
        return jdbc.query("""
                SELECT v.public_id, v.title, v.status, v.released_at, count(i.id) AS linked
                  FROM voc_improvements v LEFT JOIN user_inquiries i ON i.improvement_id = v.id
                 GROUP BY v.id ORDER BY v.updated_at DESC, v.id DESC
                """, (rs, row) -> new VocImprovementView(rs.getObject("public_id", UUID.class), rs.getString("title"),
                VocImprovementStatus.valueOf(rs.getString("status")), rs.getObject("released_at", OffsetDateTime.class), rs.getLong("linked")));
    }
}
