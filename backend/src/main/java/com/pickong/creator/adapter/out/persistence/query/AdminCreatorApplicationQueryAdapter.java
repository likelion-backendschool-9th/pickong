package com.pickong.creator.adapter.out.persistence.query;

import com.pickong.creator.application.dto.AdminCreatorApplicationView;
import com.pickong.creator.application.dto.CreatorApplicationView;
import com.pickong.creator.application.port.out.AdminCreatorApplicationQueryPort;
import com.pickong.creator.domain.vo.CreatorApplicationCategory;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AdminCreatorApplicationQueryAdapter implements AdminCreatorApplicationQueryPort {

    // 제재 회원은 보이고, 유예·완료 회원 및 비식별화 신청은 목록과 집계에서 함께 제외합니다.
    private static final String VISIBLE_APPLICATIONS = """
              FROM creator_applications a
              JOIN users u ON u.id = a.user_id
             WHERE a.redacted_at IS NULL
               AND u.deleted_at IS NULL
               AND u.status IN ('ACTIVE', 'SUSPENDED', 'BANNED')
               AND a.status IN (:statuses)
            """;

    private static final String SELECT_APPLICATION = """
                SELECT a.public_id, a.category, a.intro, a.plan, a.channel_url, a.status,
                       a.submitted_at, a.reviewed_at, a.rejection_reason,
                       u.public_id AS member_public_id, u.username, u.display_name, u.profile_image_url,
                       (a.status = 'PENDING' AND u.status = 'ACTIVE'
                            AND NOT EXISTS (SELECT 1 FROM creators c WHERE c.user_id = u.id)) AS reviewable
                """;

    private static final RowMapper<AdminCreatorApplicationView> ROW_MAPPER =
                (row, index) -> new AdminCreatorApplicationView(
                        new CreatorApplicationView(row.getObject("public_id", UUID.class),
                                CreatorApplicationCategory.valueOf(row.getString("category")),
                                row.getString("intro"), row.getString("plan"), row.getString("channel_url"),
                                CreatorApplicationStatus.valueOf(row.getString("status")),
                                row.getObject("submitted_at", OffsetDateTime.class),
                                row.getObject("reviewed_at", OffsetDateTime.class), row.getString("rejection_reason")),
                        row.getObject("member_public_id", UUID.class), row.getString("username"),
                        row.getString("display_name"), row.getString("profile_image_url"), row.getBoolean("reviewable"));

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public List<AdminCreatorApplicationView> findVisible(Set<CreatorApplicationStatus> statuses) {
        return jdbc.query(SELECT_APPLICATION + VISIBLE_APPLICATIONS + "ORDER BY a.submitted_at DESC, a.id DESC",
                Map.of("statuses", statuses.stream().map(Enum::name).toList()), ROW_MAPPER);
    }

    @Override
    public Optional<AdminCreatorApplicationView> findReviewed(UUID applicationId) {
        return jdbc.query(SELECT_APPLICATION + VISIBLE_APPLICATIONS + "AND a.public_id = :applicationId",
                Map.of("statuses", List.of("APPROVED", "REJECTED"), "applicationId", applicationId), ROW_MAPPER)
                .stream().findFirst();
    }

    @Override
    public long countVisiblePending() {
        return jdbc.queryForObject("SELECT count(*)" + VISIBLE_APPLICATIONS, Map.of("statuses", List.of("PENDING")),
                Long.class);
    }
}
