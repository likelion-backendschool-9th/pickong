package com.pickong.analytics.adapter.out.persistence.query;

import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;
import com.pickong.analytics.application.port.out.AdminInsightQueryPort;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 탈퇴와 콘텐츠 성과 집계. 다른 모듈 테이블을 읽기 전용으로 조회 */
@Component
public class AdminInsightQueryAdapter implements AdminInsightQueryPort {

    /** 모두가 볼 수 있는 게시물: 삭제, 숨김, 나만 보기, 활동 중이 아닌(정지, 탈퇴) 작성자 제외 */
    private static final String PUBLIC_FEEDS = """
             FROM feeds f
             JOIN users u ON u.id = f.user_id AND u.status = 'ACTIVE'
            WHERE f.deleted_at IS NULL AND f.hidden_at IS NULL AND f.visibility = 'PUBLIC'
            """;

    private final JdbcTemplate jdbc;

    public AdminInsightQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public WithdrawalStats withdrawals() {
        long[] users = jdbc.queryForObject("""
                SELECT count(*), count(*) FILTER (WHERE status IN ('WITHDRAWN', 'WITHDRAWN_PENDING')) FROM users
                """, (rs, row) -> new long[] {rs.getLong(1), rs.getLong(2)});
        return new WithdrawalStats(users[0], users[1],
                jdbc.query("SELECT reason, count(*) FROM withdrawal_reasons GROUP BY reason ORDER BY count(*) DESC, reason",
                        (rs, row) -> new WithdrawalStats.Reason(rs.getString(1), rs.getLong(2))),
                jdbc.query("""
                        SELECT to_char(requested_on, 'YYYY-MM') AS month, count(*) FROM withdrawal_reasons
                         GROUP BY month ORDER BY month DESC LIMIT 12
                        """, (rs, row) -> new WithdrawalStats.Month(rs.getString(1), rs.getLong(2))),
                jdbc.query("""
                        SELECT requested_on, reason, detail FROM withdrawal_reasons
                         WHERE detail IS NOT NULL AND btrim(detail) <> ''
                         ORDER BY requested_on DESC, id DESC LIMIT 20
                        """, (rs, row) -> new WithdrawalStats.Detail(rs.getObject(1, LocalDate.class), rs.getString(2), rs.getString(3))));
    }

    @Override
    public ContentPerformance contentPerformance(OffsetDateTime since, int limit) {
        return since == null ? lifetime(limit) : since(since, limit);
    }

    private ContentPerformance lifetime(int limit) {
        return new ContentPerformance(
                jdbc.query("""
                        SELECT f.public_id, COALESCE(NULLIF(split_part(f.content, chr(10), 1), ''), '') AS title,
                               u.username, f.like_count, f.bookmark_count, f.comment_count
                        """ + PUBLIC_FEEDS + """
                         ORDER BY f.like_count + f.bookmark_count + f.comment_count DESC, f.id DESC LIMIT ?
                        """, (rs, row) -> new ContentPerformance.TopFeed(rs.getObject(1, UUID.class), rs.getString(2),
                        rs.getString(3), rs.getLong(4), rs.getLong(5), rs.getLong(6), null), limit),
                jdbc.query("""
                        SELECT p.name, p.region, count(*), p.image_url FROM saved_places s
                          JOIN places p ON p.id = s.place_id AND p.deleted_at IS NULL
                         GROUP BY p.id, p.name, p.region, p.image_url ORDER BY count(*) DESC, p.id LIMIT ?
                        """, (rs, row) -> new ContentPerformance.TopPlace(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getString(4)), limit),
                jdbc.query("""
                        SELECT p.region, count(DISTINCT f.id)
                          FROM feeds f
                          JOIN users u ON u.id = f.user_id AND u.status = 'ACTIVE'
                          JOIN feed_places fp ON fp.feed_id = f.id
                          JOIN places p ON p.id = fp.place_id AND p.deleted_at IS NULL
                         WHERE f.deleted_at IS NULL AND f.hidden_at IS NULL AND f.visibility = 'PUBLIC' AND p.region IS NOT NULL
                         GROUP BY p.region ORDER BY count(DISTINCT f.id) DESC, p.region LIMIT ?
                        """, (rs, row) -> new ContentPerformance.Count(rs.getString(1), rs.getLong(2)), limit),
                jdbc.query("SELECT u.username, count(*) " + PUBLIC_FEEDS + """
                         GROUP BY u.id, u.username ORDER BY count(*) DESC, u.id LIMIT ?
                        """, (rs, row) -> new ContentPerformance.Count(rs.getString(1), rs.getLong(2)), limit),
                null);
    }

    /** 기간 안 반응(좋아요·저장·삭제되지 않은 댓글), 그 기간에 만든 게시물, 그 기간의 장소 저장만 셉니다. */
    private ContentPerformance since(OffsetDateTime since, int limit) {
        return new ContentPerformance(
                jdbc.query("""
                        SELECT f.public_id, COALESCE(NULLIF(split_part(f.content, chr(10), 1), ''), '') AS title,
                               u.username, COALESCE(lk.cnt, 0), COALESCE(bm.cnt, 0), COALESCE(cm.cnt, 0)
                          FROM feeds f
                          JOIN users u ON u.id = f.user_id AND u.status = 'ACTIVE'
                          LEFT JOIN (SELECT feed_id, count(*) AS cnt FROM feed_likes WHERE created_at >= ? GROUP BY feed_id) lk
                            ON lk.feed_id = f.id
                          LEFT JOIN (SELECT feed_id, count(*) AS cnt FROM feed_bookmarks WHERE created_at >= ? GROUP BY feed_id) bm
                            ON bm.feed_id = f.id
                          LEFT JOIN (SELECT feed_id, count(*) AS cnt FROM comments WHERE deleted_at IS NULL AND created_at >= ? GROUP BY feed_id) cm
                            ON cm.feed_id = f.id
                         WHERE f.deleted_at IS NULL AND f.hidden_at IS NULL AND f.visibility = 'PUBLIC'
                           AND (f.created_at >= ? OR lk.cnt IS NOT NULL OR bm.cnt IS NOT NULL OR cm.cnt IS NOT NULL)
                         ORDER BY COALESCE(lk.cnt, 0) + COALESCE(bm.cnt, 0) + COALESCE(cm.cnt, 0) DESC, f.id DESC LIMIT ?
                        """, (rs, row) -> new ContentPerformance.TopFeed(rs.getObject(1, UUID.class), rs.getString(2),
                        rs.getString(3), rs.getLong(4), rs.getLong(5), rs.getLong(6), null), since, since, since, since, limit),
                jdbc.query("""
                        SELECT p.name, p.region, count(*), p.image_url FROM saved_places s
                          JOIN places p ON p.id = s.place_id AND p.deleted_at IS NULL
                         WHERE s.created_at >= ?
                         GROUP BY p.id, p.name, p.region, p.image_url ORDER BY count(*) DESC, p.id LIMIT ?
                        """, (rs, row) -> new ContentPerformance.TopPlace(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getString(4)), since, limit),
                jdbc.query("""
                        SELECT p.region, count(DISTINCT f.id)
                          FROM feeds f
                          JOIN users u ON u.id = f.user_id AND u.status = 'ACTIVE'
                          JOIN feed_places fp ON fp.feed_id = f.id
                          JOIN places p ON p.id = fp.place_id AND p.deleted_at IS NULL
                         WHERE f.deleted_at IS NULL AND f.hidden_at IS NULL AND f.visibility = 'PUBLIC' AND p.region IS NOT NULL
                           AND f.created_at >= ?
                         GROUP BY p.region ORDER BY count(DISTINCT f.id) DESC, p.region LIMIT ?
                        """, (rs, row) -> new ContentPerformance.Count(rs.getString(1), rs.getLong(2)), since, limit),
                jdbc.query("SELECT u.username, count(*) " + PUBLIC_FEEDS + """
                           AND f.created_at >= ?
                         GROUP BY u.id, u.username ORDER BY count(*) DESC, u.id LIMIT ?
                        """, (rs, row) -> new ContentPerformance.Count(rs.getString(1), rs.getLong(2)), since, limit),
                null);
    }

    @Override
    public Map<UUID, String> coverPhotoKeys(List<UUID> feedIds) {
        Map<UUID, String> keys = new HashMap<>();
        if (feedIds.isEmpty()) {
            return keys;
        }
        String marks = String.join(",", Collections.nCopies(feedIds.size(), "?"));
        jdbc.query("""
                SELECT DISTINCT ON (f.id) f.public_id, mf.storage_key
                  FROM feeds f
                  JOIN feed_photos fp ON fp.feed_id = f.id
                  JOIN media_files mf ON mf.id = fp.media_file_id
                 WHERE mf.status IN ('UPLOADED', 'PROCESSED') AND mf.storage_key IS NOT NULL
                   AND f.public_id IN (""" + marks + """
                )
                 ORDER BY f.id, fp.sort_order, fp.id
                """, rs -> {
            keys.put(rs.getObject(1, UUID.class), rs.getString(2));
        }, feedIds.toArray());
        return keys;
    }
}
