package com.pickong.analytics.adapter.out.persistence.query;

import com.pickong.analytics.application.dto.AdminExplore;
import com.pickong.analytics.application.port.out.AdminExploreQueryPort;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 지역 지도, 최근 활동, 시간대 분포. 다른 모듈 테이블을 읽기 전용으로 조회 */
@Component
public class AdminExploreQueryAdapter implements AdminExploreQueryPort {

    private final JdbcTemplate jdbc;

    public AdminExploreQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AdminExplore.Region> regions() {
        // 게시물은 지금 모두에게 보이는 것만, 한 지역에 장소가 여러 개여도 한 번
        return jdbc.query("""
                WITH feed_counts AS (
                    SELECT p.region, count(DISTINCT f.id) AS total
                      FROM feeds f
                      JOIN users u ON u.id = f.user_id AND u.status = 'ACTIVE'
                      JOIN feed_places fp ON fp.feed_id = f.id
                      JOIN places p ON p.id = fp.place_id AND p.deleted_at IS NULL
                     WHERE f.deleted_at IS NULL AND f.hidden_at IS NULL AND f.visibility = 'PUBLIC' AND p.region IS NOT NULL
                     GROUP BY p.region),
                save_counts AS (
                    SELECT p.region, count(*) AS total
                      FROM saved_places s
                      JOIN places p ON p.id = s.place_id AND p.deleted_at IS NULL
                     WHERE p.region IS NOT NULL
                     GROUP BY p.region)
                SELECT COALESCE(f.region, s.region) AS region, COALESCE(f.total, 0), COALESCE(s.total, 0)
                  FROM feed_counts f
                  FULL JOIN save_counts s ON s.region = f.region
                 ORDER BY COALESCE(f.total, 0) + COALESCE(s.total, 0) DESC, region
                """, (rs, row) -> new AdminExplore.Region(rs.getString(1), rs.getLong(2), rs.getLong(3)));
    }

    @Override
    public List<AdminExplore.Shape> regionShapes() {
        // 화면에 그리는 용도라 약 300m 오차로 줄이고 소수 넷째 자리까지만 보냄
        return jdbc.query("""
                SELECT code, name, ST_AsGeoJSON(ST_SimplifyPreserveTopology(geom, 0.003), 4)
                  FROM region_boundaries
                 ORDER BY code
                """, (rs, row) -> new AdminExplore.Shape(rs.getString(1).strip(), rs.getString(2), rs.getString(3)));
    }

    @Override
    public List<AdminExplore.Event> recentActivity(int limit) {
        // 게시물과 댓글은 지금 모두에게 보이는 것만. 비공개, 팔로워 공개, 숨김 글은 작성 사실도 드러내지 않음
        return jdbc.query("""
                SELECT type, at, username, feed_id FROM (
                    (SELECT 'SIGNUP' AS type, u.created_at AS at, u.username, NULL::uuid AS feed_id
                       FROM users u WHERE u.status NOT IN ('WITHDRAWN', 'WITHDRAWN_PENDING')
                      ORDER BY u.created_at DESC LIMIT ?)
                    UNION ALL
                    (SELECT 'FEED', f.created_at, u.username, f.public_id
                       FROM feeds f JOIN users u ON u.id = f.user_id
                      WHERE f.deleted_at IS NULL AND f.hidden_at IS NULL AND f.visibility = 'PUBLIC'
                        AND u.status NOT IN ('WITHDRAWN', 'WITHDRAWN_PENDING')
                      ORDER BY f.created_at DESC LIMIT ?)
                    UNION ALL
                    (SELECT 'COMMENT', c.created_at, u.username, f.public_id
                       FROM comments c JOIN users u ON u.id = c.user_id JOIN feeds f ON f.id = c.feed_id
                      WHERE c.deleted_at IS NULL AND c.hidden_at IS NULL AND f.deleted_at IS NULL AND f.hidden_at IS NULL
                        AND f.visibility = 'PUBLIC' AND u.status NOT IN ('WITHDRAWN', 'WITHDRAWN_PENDING')
                      ORDER BY c.created_at DESC LIMIT ?)
                    UNION ALL
                    (SELECT 'REPORT', r.created_at, u.username, NULL::uuid
                       FROM reports r JOIN users u ON u.id = r.reporter_id
                      ORDER BY r.created_at DESC LIMIT ?)
                ) events
                 ORDER BY at DESC LIMIT ?
                """, (rs, row) -> new AdminExplore.Event(AdminExplore.EventType.valueOf(rs.getString(1)),
                rs.getObject(2, OffsetDateTime.class), rs.getString(3), rs.getObject(4, UUID.class)),
                limit, limit, limit, limit, limit);
    }

    @Override
    public List<AdminExplore.Cell> activityByHour(OffsetDateTime from) {
        return jdbc.query("""
                SELECT extract(isodow FROM at AT TIME ZONE 'Asia/Seoul')::int AS day,
                       extract(hour FROM at AT TIME ZONE 'Asia/Seoul')::int AS hour, count(*)
                  FROM (SELECT created_at AS at FROM feeds WHERE created_at >= ? AND deleted_at IS NULL
                        UNION ALL SELECT created_at FROM comments WHERE created_at >= ? AND deleted_at IS NULL
                        UNION ALL SELECT created_at FROM feed_likes WHERE created_at >= ?
                        UNION ALL SELECT created_at FROM feed_bookmarks WHERE created_at >= ?
                        UNION ALL SELECT created_at FROM saved_places WHERE created_at >= ?) actions
                 GROUP BY day, hour
                 ORDER BY day, hour
                """, (rs, row) -> new AdminExplore.Cell(rs.getInt(1), rs.getInt(2), rs.getLong(3)),
                from, from, from, from, from);
    }
}
