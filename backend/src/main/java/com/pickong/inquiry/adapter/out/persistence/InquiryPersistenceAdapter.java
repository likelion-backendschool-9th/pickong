package com.pickong.inquiry.adapter.out.persistence;

import com.pickong.inquiry.application.dto.InquiryView;
import com.pickong.inquiry.application.port.out.InquiryPersistencePort;
import com.pickong.inquiry.domain.vo.InquiryStatus;
import com.pickong.inquiry.domain.vo.InquiryType;
import com.pickong.inquiry.domain.vo.InquiryIssueKind;
import com.pickong.inquiry.domain.vo.InquiryRootCause;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** user_inquiries 저장소. 다른 모듈의 테이블은 읽지 않음 */
@Repository
public class InquiryPersistenceAdapter implements InquiryPersistencePort {

    private static final String COLUMNS = "public_id, type, content, status, created_at, processed_at";

    private static final RowMapper<InquiryView> MAPPER = (rs, row) -> new InquiryView(
            rs.getObject("public_id", UUID.class), InquiryType.valueOf(rs.getString("type")), rs.getString("content"),
            InquiryStatus.valueOf(rs.getString("status")), rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("processed_at", OffsetDateTime.class));

    private final JdbcTemplate jdbc;

    public InquiryPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UUID insert(long userId, InquiryType type, String content) {
        return jdbc.queryForObject(
                "INSERT INTO user_inquiries(user_id, type, content) VALUES (?, ?, ?) RETURNING public_id",
                UUID.class, userId, type.name(), content);
    }

    @Override
    public Optional<InquiryView> findOwned(long userId, UUID inquiryId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM user_inquiries WHERE public_id = ? AND user_id = ?",
                MAPPER, inquiryId, userId).stream().findFirst();
    }

    @Override
    public List<InquiryView> findOwnedPage(long userId, int offset, int limit) {
        return jdbc.query("SELECT " + COLUMNS
                + " FROM user_inquiries WHERE user_id = ? ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                MAPPER, userId, limit, offset);
    }

    @Override
    public boolean cancel(long userId, UUID inquiryId) {
        return jdbc.update("""
                UPDATE user_inquiries SET status = 'CANCELLED'
                 WHERE public_id = ? AND user_id = ? AND status = 'PENDING'
                """, inquiryId, userId) > 0;
    }

    @Override
    public OptionalLong resolve(long adminId, UUID inquiryId, OffsetDateTime now) {
        List<Long> ids = jdbc.queryForList("""
                UPDATE user_inquiries SET status = 'RESOLVED', processed_by = ?, processed_at = ?
                 WHERE public_id = ? AND status = 'PENDING'
                RETURNING id
                """, Long.class, adminId, now, inquiryId);
        return ids.isEmpty() ? OptionalLong.empty() : OptionalLong.of(ids.getFirst());
    }

    @Override
    public OptionalLong classify(long adminId, UUID inquiryId, InquiryIssueKind issueKind,
            InquiryRootCause rootCause, OffsetDateTime now) {
        List<Long> ids = jdbc.queryForList("""
                UPDATE user_inquiries
                   SET issue_kind = ?, root_cause = ?, classified_by = ?, classified_at = ?
                 WHERE public_id = ?
                RETURNING id
                """, Long.class, issueKind.name(), rootCause.name(), adminId, now, inquiryId);
        return ids.isEmpty() ? OptionalLong.empty() : OptionalLong.of(ids.getFirst());
    }

    @Override
    public OptionalLong linkImprovement(UUID inquiryId, Long improvementId) {
        List<Long> ids = jdbc.queryForList("UPDATE user_inquiries SET improvement_id = ? WHERE public_id = ? RETURNING id",
                Long.class, improvementId, inquiryId);
        return ids.isEmpty() ? OptionalLong.empty() : OptionalLong.of(ids.getFirst());
    }

    @Override
    public void replaceContent(long userId, String content) {
        jdbc.update("UPDATE user_inquiries SET content = ? WHERE user_id = ? AND content <> ?", content, userId, content);
    }
}
