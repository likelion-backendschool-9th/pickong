package com.pickong.feed.adapter.out.persistence.query;

import com.pickong.feed.application.dto.FeedPlaceSummary;
import com.pickong.feed.application.port.out.FeedPlaceQueryPort;
import java.util.List;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 피드 지도용 장소 조회 어댑터.
 * places(place 모듈) · follows(social 모듈) 테이블을 JOIN하는 읽기 전용 SQL.
 * blueprint 6.1: 다른 모듈 테이블 JOIN은 adapter/out/persistence/query/ 에만 허용.
 * JPA 엔티티·리포지토리를 쓰지 않고 SQL만 사용.
 */
@Repository
public class FeedPlaceQueryAdapter implements FeedPlaceQueryPort {

    private static final String RECOMMENDED_SQL = """
            SELECT
                p.id              AS place_id,
                p.public_id::text AS place_public_id,
                p.name            AS place_name,
                p.address         AS place_address,
                p.region          AS place_region,
                ST_Y(p.location::geometry) AS lat,
                ST_X(p.location::geometry) AS lng,
                p.category        AS category,
                p.source_type     AS source_type,
                f.public_id::text AS feed_public_id
            FROM feeds f
            JOIN feed_places fp ON fp.feed_id = f.id
            JOIN places p       ON p.id = fp.place_id
            WHERE f.deleted_at IS NULL
              AND f.hidden_at IS NULL
              AND f.visibility = 'PUBLIC'
              -- 추천 탭과 같게 내 글은 뺌. 비로그인(null)이면 PUBLIC 전체 (null은 타입을 알 수 없어 BIGINT로 지정)
              AND (CAST(:viewerId AS BIGINT) IS NULL OR f.user_id <> :viewerId)
              -- 추천 탭과 같게 차단 사이(양방향)인 회원의 글도 뺌. user_blocks는 social 모듈 테이블이지만 query/ 아래 읽기 전용 SQL이라 허용 (blueprint 6.1)
              AND (CAST(:viewerId AS BIGINT) IS NULL OR NOT EXISTS (
                    SELECT 1 FROM user_blocks ub
                    WHERE (ub.blocker_id = :viewerId AND ub.blocked_id = f.user_id)
                       OR (ub.blocker_id = f.user_id AND ub.blocked_id = :viewerId)))
              AND p.deleted_at IS NULL
              -- 게시물에 올린 장소는 게시물의 공개 범위를 따름 (#312). 장소의 visibility는 보지 않음
              AND p.location IS NOT NULL
            ORDER BY f.created_at DESC, f.public_id DESC
            LIMIT 500
            """;

    private static final String FOLLOWING_SQL = """
            SELECT
                p.id              AS place_id,
                p.public_id::text AS place_public_id,
                p.name            AS place_name,
                p.address         AS place_address,
                p.region          AS place_region,
                ST_Y(p.location::geometry) AS lat,
                ST_X(p.location::geometry) AS lng,
                p.category        AS category,
                p.source_type     AS source_type,
                f.public_id::text AS feed_public_id
            FROM feeds f
            JOIN feed_places fp ON fp.feed_id = f.id
            JOIN places p       ON p.id = fp.place_id
            WHERE f.deleted_at IS NULL
              AND f.hidden_at IS NULL
              AND p.deleted_at IS NULL
              -- 게시물에 올린 장소는 게시물의 공개 범위를 따름 (#312). 장소의 visibility는 보지 않음
              AND p.location IS NOT NULL
              -- 팔로잉 탭과 같은 기준: 내 글 전부 + 팔로우한 사람의 PUBLIC, FOLLOWERS
              -- 차단하면 서로의 팔로우가 끊기지만(#179), 혹시 팔로우가 남아 있어도 차단 사이인 회원의 글은 뺌 (추천 지도와 같은 조건)
              AND NOT EXISTS (
                    SELECT 1 FROM user_blocks ub
                    WHERE (ub.blocker_id = :userId AND ub.blocked_id = f.user_id)
                       OR (ub.blocker_id = f.user_id AND ub.blocked_id = :userId))
              -- follows는 social 모듈 테이블이지만 query/ 아래 읽기 전용 SQL이라 JOIN 허용 (blueprint 6.1)
              AND (f.user_id = :userId
                   OR (f.visibility IN ('PUBLIC', 'FOLLOWERS')
                       AND f.user_id IN (SELECT fw.followee_id FROM follows fw WHERE fw.follower_id = :userId)))
            ORDER BY f.created_at DESC, f.public_id DESC
            LIMIT 500
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public FeedPlaceQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<FeedPlaceSummary> findRecommendedFeedPlaces(Long viewerId) {
        return jdbc.query(RECOMMENDED_SQL, new MapSqlParameterSource("viewerId", viewerId), rowMapper());
    }

    @Override
    public List<FeedPlaceSummary> findFollowingFeedPlaces(Long userId) {
        return jdbc.query(FOLLOWING_SQL, new MapSqlParameterSource("userId", userId), rowMapper());
    }

    private RowMapper<FeedPlaceSummary> rowMapper() {
        return (rs, rowNum) -> new FeedPlaceSummary(
                rs.getLong("place_id"),
                rs.getString("place_public_id"),
                rs.getString("place_name"),
                rs.getString("place_address"),
                rs.getString("place_region"),
                rs.getDouble("lat"),
                rs.getDouble("lng"),
                rs.getString("category"),
                rs.getString("source_type"),
                rs.getString("feed_public_id")
        );
    }
}
