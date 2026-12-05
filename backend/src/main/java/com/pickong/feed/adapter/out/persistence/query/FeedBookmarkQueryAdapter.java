package com.pickong.feed.adapter.out.persistence.query;

import com.pickong.feed.application.dto.BookmarkedFeedRef;
import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.application.port.out.FeedBookmarkQueryPort;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 내가 북마크한 게시물 (#420). users(user), follows, user_blocks(social)는 query/ 아래 읽기 전용 SQL이라 허용 (blueprint 6.1)
 * 볼 수 있는지는 Feed.ensureReadable과 같은 기준이되, 관리자가 숨긴 글은 내 글이어도 목록에서 뺌 (피드 목록과 같음)
 * SQL에서 걸러야 페이지 크기가 어긋나지 않음
 */
@Repository
public class FeedBookmarkQueryAdapter implements FeedBookmarkQueryPort {

    private static final String SQL = """
            SELECT f.id, f.public_id, b.created_at AS bookmarked_at
              FROM feed_bookmarks b
              JOIN feeds f ON f.id = b.feed_id
             WHERE b.user_id = :userId
               AND f.deleted_at IS NULL
               AND f.hidden_at IS NULL
               AND (f.user_id = :userId
                    OR (EXISTS (SELECT 1 FROM users u WHERE u.id = f.user_id AND u.status = 'ACTIVE')
                        AND NOT EXISTS (SELECT 1 FROM user_blocks ub
                                         WHERE (ub.blocker_id = :userId AND ub.blocked_id = f.user_id)
                                            OR (ub.blocker_id = f.user_id AND ub.blocked_id = :userId))
                        AND (f.visibility = 'PUBLIC'
                             OR (f.visibility = 'FOLLOWERS'
                                 AND EXISTS (SELECT 1 FROM follows fw
                                              WHERE fw.follower_id = :userId AND fw.followee_id = f.user_id)))))
               AND (CAST(:cursorAt AS TIMESTAMPTZ) IS NULL
                    OR (b.created_at, f.public_id) < (CAST(:cursorAt AS TIMESTAMPTZ), CAST(:cursorId AS UUID)))
             ORDER BY b.created_at DESC, f.public_id DESC
             LIMIT :limit
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public FeedBookmarkQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<BookmarkedFeedRef> findReadableBookmarks(long userId, FeedCursor cursor, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId)
                .addValue("cursorAt", cursor == null ? null : cursor.createdAt(), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("cursorId", cursor == null ? null : cursor.publicId(), Types.OTHER)
                .addValue("limit", limit);
        return jdbc.query(SQL, params, (rs, row) -> new BookmarkedFeedRef(rs.getLong("id"), new FeedCursor(
                rs.getObject("bookmarked_at", OffsetDateTime.class), rs.getObject("public_id", UUID.class))));
    }
}
