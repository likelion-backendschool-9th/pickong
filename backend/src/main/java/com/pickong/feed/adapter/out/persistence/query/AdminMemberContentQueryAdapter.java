package com.pickong.feed.adapter.out.persistence.query;

import com.pickong.feed.application.port.out.AdminMemberContentQueryPort;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 관리자 회원 상세의 작성 글. 삭제된 게시물·댓글은 빼고 숨긴 글은 포함합니다.
 * 신고 수는 reports를 읽기만 합니다.
 */
@Component
public class AdminMemberContentQueryAdapter implements AdminMemberContentQueryPort {
    private static final String TITLE = """
            split_part(replace(replace(COALESCE(f.content,
                    (SELECT t.body FROM (SELECT fp.sort_order, fp.caption AS body FROM feed_photos fp
                                          WHERE fp.feed_id = f.id AND btrim(fp.caption) <> ''
                                         UNION ALL
                                         SELECT fn.sort_order, fn.content FROM feed_notes fn WHERE fn.feed_id = f.id) t
                      ORDER BY t.sort_order LIMIT 1), ''), chr(13) || chr(10), chr(10)),
                               chr(13), chr(10)), chr(10), 1)
            """;

    private final JdbcTemplate jdbc;

    public AdminMemberContentQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long countPosts(long userId) {
        Long count = jdbc.queryForObject("SELECT count(*) FROM feeds WHERE user_id = ? AND deleted_at IS NULL", Long.class, userId);
        return count == null ? 0 : count;
    }

    @Override
    public long countComments(long userId) {
        Long count = jdbc.queryForObject("""
                SELECT count(*) FROM comments c
                  JOIN feeds f ON f.id = c.feed_id
                 WHERE c.user_id = ? AND c.deleted_at IS NULL AND f.deleted_at IS NULL AND btrim(c.content) <> ''
                """, Long.class, userId);
        return count == null ? 0 : count;
    }

    @Override
    public List<PostRow> findPosts(long userId, int limit) {
        return jdbc.query("""
                SELECT f.public_id, %s AS title, f.hidden_at, f.created_at,
                       photo.storage_key, COALESCE(r.report_count, 0) AS report_count
                  FROM feeds f
                  LEFT JOIN LATERAL (
                       SELECT mf.storage_key
                         FROM feed_photos fp
                         JOIN media_files mf ON mf.id = fp.media_file_id
                        WHERE fp.feed_id = f.id
                          AND mf.status IN ('UPLOADED', 'PROCESSED')
                          AND mf.storage_key IS NOT NULL
                        ORDER BY fp.sort_order, fp.id
                        LIMIT 1) photo ON true
                  LEFT JOIN LATERAL (
                       SELECT count(*) AS report_count
                         FROM reports
                        WHERE target_type = 'FEED' AND target_id = f.id) r ON true
                 WHERE f.user_id = ? AND f.deleted_at IS NULL
                 ORDER BY f.created_at DESC, f.id DESC
                 LIMIT ?
                """.formatted(TITLE), (rs, row) -> new PostRow(rs.getObject("public_id", UUID.class), rs.getString("title"),
                rs.getString("storage_key"), rs.getObject("created_at", OffsetDateTime.class),
                rs.getTimestamp("hidden_at") != null, rs.getLong("report_count")), userId, limit);
    }

    @Override
    public List<CommentRow> findComments(long userId, int limit) {
        return jdbc.query("""
                SELECT c.id, f.public_id, c.content, c.hidden_at, c.created_at
                  FROM comments c
                  JOIN feeds f ON f.id = c.feed_id
                 WHERE c.user_id = ? AND c.deleted_at IS NULL AND f.deleted_at IS NULL AND btrim(c.content) <> ''
                 ORDER BY c.created_at DESC, c.id DESC
                 LIMIT ?
                """, (rs, row) -> new CommentRow(rs.getLong("id"), rs.getObject("public_id", UUID.class), rs.getString("content"),
                rs.getObject("created_at", OffsetDateTime.class), rs.getTimestamp("hidden_at") != null), userId, limit);
    }
}
