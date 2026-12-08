package com.pickong.inquiry.adapter.out.persistence;

import com.pickong.inquiry.application.port.out.VocImprovementPort;
import com.pickong.inquiry.domain.VocImprovement;
import com.pickong.inquiry.domain.vo.VocImprovementStatus;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class VocImprovementPersistenceAdapter implements VocImprovementPort {
    private final JdbcTemplate jdbc;
    public VocImprovementPersistenceAdapter(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Override
    public VocImprovement create(long adminId, String title, OffsetDateTime now) {
        return jdbc.queryForObject("""
                INSERT INTO voc_improvements(title, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?) RETURNING id, public_id
                """, (rs, row) -> new VocImprovement(rs.getLong("id"), rs.getObject("public_id", UUID.class),
                VocImprovementStatus.OPEN, null), title, adminId, now, now);
    }
    @Override
    public Optional<VocImprovement> lock(UUID publicId) {
        return jdbc.query("SELECT id, public_id, status, released_at FROM voc_improvements WHERE public_id = ? FOR UPDATE",
                (rs, row) -> new VocImprovement(rs.getLong("id"), rs.getObject("public_id", UUID.class),
                VocImprovementStatus.valueOf(rs.getString("status")), rs.getObject("released_at", OffsetDateTime.class)),
                publicId).stream().findFirst();
    }
    @Override
    public void update(long id, VocImprovementStatus status, OffsetDateTime releasedAt, OffsetDateTime now) {
        jdbc.update("UPDATE voc_improvements SET status = ?, released_at = ?, updated_at = ? WHERE id = ?",
                status.name(), releasedAt, now, id);
    }
}
