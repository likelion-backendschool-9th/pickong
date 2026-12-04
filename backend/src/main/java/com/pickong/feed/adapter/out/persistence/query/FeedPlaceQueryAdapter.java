package com.pickong.feed.adapter.out.persistence.query;

import com.pickong.feed.domain.model.RegionFilter;
import com.pickong.common.domain.BoundingBox;
import com.pickong.feed.application.dto.FeedPlaceSummary;
import com.pickong.feed.application.port.out.FeedPlaceQueryPort;
import java.util.Collection;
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
              -- 추천 탭과 같게 활동 중이 아닌 작성자(탈퇴 유예 · 탈퇴 · 정지 · 영구 정지)의 글은 뺌 (#103). users는 query/ 아래 읽기 전용 SQL이라 허용 (blueprint 6.1)
              AND EXISTS (SELECT 1 FROM users u WHERE u.id = f.user_id AND u.status = 'ACTIVE')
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
              -- 지역 필터 (#122): 값이 없으면 거르지 않음
              AND (CAST(:regions AS TEXT) IS NULL OR """ + " " + FeedRegionQueryAdapter.PLACE_IN_REGIONS + """
                  )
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
              -- 활동 중이 아닌 작성자의 글은 뺌, 내 글은 내 상태와 관계없이 (#103)
              AND (f.user_id = :userId
                   OR (f.visibility IN ('PUBLIC', 'FOLLOWERS')
                       AND f.user_id IN (SELECT fw.followee_id FROM follows fw WHERE fw.follower_id = :userId)
                       AND EXISTS (SELECT 1 FROM users u WHERE u.id = f.user_id AND u.status = 'ACTIVE')))
            ORDER BY f.created_at DESC, f.public_id DESC
            LIMIT 500
            """;

    /**
     * 지도 범위 게시물 장소 (#300). 내가 볼 수 있는 모든 게시물 = 내 글 전부 + 차단 사이가 아닌 회원의 PUBLIC + 팔로우한 사람의 FOLLOWERS
     * (추천 · 팔로잉 탭을 합친 범위, 게시물 상세의 공개 범위 규칙과 같음). 범위 조건은 place의 지도 조회(PlaceMapQueryAdapter)와 같이
     * &&(GiST)로 거르고 &&가 float 사각형 비교라 좌표를 한 번 더 비교합니다.
     */
    private static final String READABLE_IN_BOUNDS_SQL = """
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
              AND p.location IS NOT NULL
              AND p.location::geometry && ST_MakeEnvelope(:west, :south, :east, :north, 4326)
              AND ST_X(p.location::geometry) BETWEEN :west AND :east
              AND ST_Y(p.location::geometry) BETWEEN :south AND :north
              AND (CAST(:category AS varchar) IS NULL OR p.category = :category)
              -- 활동 중이 아닌 작성자의 글은 뺌, 내 글은 내 상태와 관계없이 (#103)
              AND (f.user_id = :viewerId
                   OR (EXISTS (SELECT 1 FROM users u WHERE u.id = f.user_id AND u.status = 'ACTIVE')
                       AND NOT EXISTS (
                          SELECT 1 FROM user_blocks ub
                          WHERE (ub.blocker_id = :viewerId AND ub.blocked_id = f.user_id)
                             OR (ub.blocker_id = f.user_id AND ub.blocked_id = :viewerId))
                       AND (f.visibility = 'PUBLIC'
                            OR (f.visibility = 'FOLLOWERS'
                                AND EXISTS (SELECT 1 FROM follows fw WHERE fw.follower_id = :viewerId AND fw.followee_id = f.user_id)))))
            ORDER BY f.created_at DESC, f.public_id DESC
            LIMIT :limit
            """;

    /**
     * 프로필 방문 지도 (#360). 공개 범위는 프로필 게시물 탭과 같게 서비스가 보는 사람과의 관계로 골라 넘깁니다
     * (차단 사이면 서비스가 쿼리 없이 빈 목록).
     */
    private static final String OWNER_SQL = """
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
            WHERE f.user_id = :ownerId
              AND f.visibility IN (:visibilities)
              AND f.deleted_at IS NULL
              AND f.hidden_at IS NULL
              AND p.deleted_at IS NULL
              -- 게시물에 올린 장소는 게시물의 공개 범위를 따름 (#312). 장소의 visibility는 보지 않음
              AND p.location IS NOT NULL
            ORDER BY f.created_at DESC, f.public_id DESC
            LIMIT :limit
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public FeedPlaceQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<FeedPlaceSummary> findRecommendedFeedPlaces(Long viewerId) {
        return recommendedPlaces(viewerId, null);
    }

    @Override
    public List<FeedPlaceSummary> findRecommendedFeedPlacesInRegions(Long viewerId, RegionFilter regions) {
        return recommendedPlaces(viewerId, regions.joined());
    }

    private List<FeedPlaceSummary> recommendedPlaces(Long viewerId, String regions) {
        MapSqlParameterSource params = new MapSqlParameterSource("viewerId", viewerId).addValue("regions", regions);
        return jdbc.query(RECOMMENDED_SQL, params, rowMapper());
    }

    @Override
    public List<FeedPlaceSummary> findFollowingFeedPlaces(Long userId) {
        return jdbc.query(FOLLOWING_SQL, new MapSqlParameterSource("userId", userId), rowMapper());
    }

    @Override
    public List<FeedPlaceSummary> findReadableFeedPlacesInBounds(long viewerId, BoundingBox box, String category, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource("viewerId", viewerId)
                .addValue("west", box.west()).addValue("south", box.south())
                .addValue("east", box.east()).addValue("north", box.north())
                .addValue("category", category).addValue("limit", limit);
        return jdbc.query(READABLE_IN_BOUNDS_SQL, params, rowMapper());
    }

    @Override
    public List<FeedPlaceSummary> findOwnerFeedPlaces(long ownerId, Collection<String> visibilities, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource("ownerId", ownerId)
                .addValue("visibilities", visibilities).addValue("limit", limit);
        return jdbc.query(OWNER_SQL, params, rowMapper());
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
