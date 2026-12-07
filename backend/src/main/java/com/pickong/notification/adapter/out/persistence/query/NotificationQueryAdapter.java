package com.pickong.notification.adapter.out.persistence.query;

import com.pickong.notification.application.dto.NotificationResult;
import com.pickong.notification.application.dto.NotificationType;
import com.pickong.notification.application.port.out.NotificationQueryPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 보이는 알림을 읽습니다. 한 사람은 users(user), 차단 · 팔로우는 user_blocks · follows(social), 대상은 feeds · comments ·
 * feed_photos(feed) · media_files(media) · plans(plan)를 읽기만 하고, 다른 모듈의 저장소와 엔티티는 주입하지 않습니다 (blueprint 6.1).
 * <p>
 * 목록과 안 읽은 수가 같은 {@link #FROM_VISIBLE}을 써서, 목록에 없는 알림이 종 아이콘 점에 세어지지 않습니다.
 */
@Component
public class NotificationQueryAdapter implements NotificationQueryPort {

    /**
     * 알림(n) · 한 사람(a) · 대상 댓글(c) · 대상 게시물(f, 댓글이면 그 댓글의 게시물) · 대상 일정(p)과 보이는 조건.
     * <ul>
     *   <li>한 사람이 있으면(일정 알림은 없음) 정상(ACTIVE) 회원이고, 받는 사람과 차단 사이가 아님 (누가 차단했든)</li>
     *   <li>대상 댓글은 지워지거나 숨겨지지 않음</li>
     *   <li>대상 게시물은 지워지거나 숨겨지지 않았고, 받는 사람이 볼 수 있음: 작성자 본인이거나, 작성자와 차단 사이가 아니면서
     *       전체 공개이거나 팔로워 공개이고 작성자를 팔로우함. 게시물 상세(Feed.ensureReadable)와 같은 기준이라
     *       <b>게시물 공개 규칙이 바뀌면 이 SQL도 함께 고칩니다.</b> (작성자 본인이 받는 좋아요 · 댓글도 숨긴 글이면 뺌)</li>
     *   <li>대상 일정은 지워지지 않은 받는 사람의 일정 (다녀온 일정이 되어도 보임)</li>
     * </ul>
     */
    private static final String FROM_VISIBLE = """
              FROM notifications n
              LEFT JOIN users a ON a.id = n.actor_id
              LEFT JOIN comments c ON n.target_type = 'COMMENT' AND c.id = n.target_id
              LEFT JOIN feeds f ON f.id = CASE n.target_type WHEN 'FEED' THEN n.target_id WHEN 'COMMENT' THEN c.feed_id END
              LEFT JOIN plans p ON n.target_type = 'PLAN' AND p.id = n.target_id
             WHERE n.user_id = :userId
               AND (n.actor_id IS NULL OR (
                    a.status = 'ACTIVE'
                    AND NOT EXISTS (SELECT 1 FROM user_blocks ub
                                     WHERE (ub.blocker_id = n.user_id AND ub.blocked_id = n.actor_id)
                                        OR (ub.blocker_id = n.actor_id AND ub.blocked_id = n.user_id))))
               AND (n.target_type IS DISTINCT FROM 'COMMENT' OR (c.deleted_at IS NULL AND c.hidden_at IS NULL))
               AND (n.target_type IS NULL
                    OR (n.target_type = 'PLAN' AND p.user_id = n.user_id)
                    OR (n.target_type IN ('FEED', 'COMMENT')
                        AND f.id IS NOT NULL AND f.deleted_at IS NULL AND f.hidden_at IS NULL
                        AND (f.user_id = n.user_id OR (
                             NOT EXISTS (SELECT 1 FROM user_blocks fb
                                          WHERE (fb.blocker_id = n.user_id AND fb.blocked_id = f.user_id)
                                             OR (fb.blocker_id = f.user_id AND fb.blocked_id = n.user_id))
                             AND (f.visibility = 'PUBLIC'
                                  OR (f.visibility = 'FOLLOWERS' AND EXISTS (SELECT 1 FROM follows fw
                                       WHERE fw.follower_id = n.user_id AND fw.followee_id = f.user_id)))))))
            """;

    /**
     * 목록 컬럼. 댓글 본문은 한 줄만 보여 주므로 첫 줄 100자까지. 사진은 게시물 화면과 같이 확인이 끝난 사진이 있는지만 보고,
     * 주소는 프론트가 대표 사진 주소(/feeds/{id}/cover)로 만듭니다 (게시물 사진은 비공개 저장소, #231)
     */
    private static final String SELECT_LIST = """
            SELECT n.id, n.type, n.is_read, n.created_at,
                   a.public_id AS a_public_id, a.username AS a_username, a.display_name AS a_name,
                   a.profile_image_url AS a_image,
                   f.public_id AS f_public_id, c.id AS c_id,
                   LEFT(split_part(c.content, chr(10), 1), 100) AS c_text,
                   f.id IS NOT NULL AND EXISTS (SELECT 1 FROM feed_photos fp JOIN media_files mf ON mf.id = fp.media_file_id
                                                 WHERE fp.feed_id = f.id AND mf.status IN ('UPLOADED', 'PROCESSED')
                                                   AND mf.storage_key IS NOT NULL) AS f_has_photo,
                   p.public_id AS p_public_id, p.title AS p_title, p.plan_date AS p_date
            """ + FROM_VISIBLE;

    private final NamedParameterJdbcTemplate jdbc;

    public NotificationQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<NotificationResult> findVisible(long userId, Long cursor, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId).addValue("limit", limit);
        String cursorCondition = "";
        if (cursor != null) {
            cursorCondition = " AND n.id < :cursor";
            params.addValue("cursor", cursor);
        }
        return jdbc.query(SELECT_LIST + cursorCondition + " ORDER BY n.id DESC LIMIT :limit", params,
                NotificationQueryAdapter::toResult);
    }

    @Override
    public long countUnread(long userId) {
        Long count = jdbc.queryForObject("SELECT count(*) " + FROM_VISIBLE + " AND n.is_read = FALSE",
                new MapSqlParameterSource("userId", userId), Long.class);
        return count == null ? 0 : count;
    }

    @Override
    public Optional<NotificationResult> findVisibleOne(long userId, long notificationId) {
        return jdbc.query(SELECT_LIST + " AND n.id = :id",
                new MapSqlParameterSource("userId", userId).addValue("id", notificationId),
                NotificationQueryAdapter::toResult).stream().findFirst();
    }

    private static NotificationResult toResult(ResultSet rs, int row) throws SQLException {
        long commentId = rs.getLong("c_id");
        Long comment = rs.wasNull() ? null : commentId;
        UUID actorId = rs.getObject("a_public_id", UUID.class);
        NotificationResult.Actor actor = actorId == null ? null : new NotificationResult.Actor(actorId,
                rs.getString("a_username"), rs.getString("a_name"), rs.getString("a_image"));
        UUID planId = rs.getObject("p_public_id", UUID.class);
        NotificationResult.Plan plan = planId == null ? null : new NotificationResult.Plan(planId,
                rs.getString("p_title"), rs.getObject("p_date", LocalDate.class));
        return new NotificationResult(
                rs.getLong("id"),
                NotificationType.valueOf(rs.getString("type")),
                actor,
                rs.getObject("f_public_id", UUID.class),
                comment,
                rs.getString("c_text"),
                rs.getBoolean("f_has_photo"),
                plan,
                rs.getBoolean("is_read"),
                rs.getObject("created_at", OffsetDateTime.class));
    }
}
