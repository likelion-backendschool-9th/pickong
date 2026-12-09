package com.pickong.feed.adapter.out.persistence.query;

import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.application.port.out.FeedRecommendationQueryPort;
import com.pickong.feed.domain.model.RegionFilter;
import java.sql.Types;
import java.util.Collection;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 취향 · 탐색 추천 줄기 (#602). places는 place 모듈 테이블이지만 query/ 아래 읽기 전용 SQL이라 허용 (blueprint 6.1)
 * 기본 조건과 순서는 FeedJpaRepository.findRecommendedFeeds · FeedRegionQueryAdapter와 같게 유지
 * 같은 SQL에서 카테고리 조건만 EXISTS(취향) 또는 NOT EXISTS(탐색)로 달라서, 두 줄기에 같은 글이 겹치지 않음
 */
@Repository
public class FeedRecommendationQueryAdapter implements FeedRecommendationQueryPort {

    private static final String BASE = """
            SELECT f.id
              FROM feeds f
             WHERE f.visibility = 'PUBLIC'
               AND (CAST(:viewerId AS BIGINT) IS NULL OR f.user_id <> :viewerId)
               AND f.user_id NOT IN (:excluded)
               AND f.deleted_at IS NULL
               AND f.hidden_at IS NULL
               AND (CAST(:cursorAt AS TIMESTAMPTZ) IS NULL
                    OR (f.created_at, f.public_id) < (CAST(:cursorAt AS TIMESTAMPTZ), CAST(:cursorId AS UUID)))
            """;

    /** 지정한 카테고리의 장소가 하나라도 태그됨 */
    private static final String HAS_CATEGORY = """
            EXISTS (SELECT 1 FROM feed_places fp
                      JOIN places p ON p.id = fp.place_id
                     WHERE fp.feed_id = f.id AND p.deleted_at IS NULL AND p.category IN (:categories))
            """;

    /** 고른 지역의 장소가 하나라도 태그됨 (지도 · 지역 추천과 같은 조건) */
    private static final String HAS_REGION = """
            EXISTS (SELECT 1 FROM feed_places fp
                      JOIN places p ON p.id = fp.place_id
                     WHERE fp.feed_id = f.id AND p.deleted_at IS NULL AND """ + " " + FeedRegionQueryAdapter.PLACE_IN_REGIONS + """
                   )
            """;

    private static final String ORDER = " ORDER BY f.created_at DESC, f.public_id DESC LIMIT :limit";

    private final NamedParameterJdbcTemplate jdbc;

    public FeedRecommendationQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Long> findTasteFeedIds(Long viewerId, Collection<Long> excludedUserIds, Collection<String> categories,
            RegionFilter regions, FeedCursor cursor, int limit) {
        // 고른 취향이 없으면 취향 줄기도 없음 (빈 IN ()은 문법 오류)
        if (categories.isEmpty()) {
            return List.of();
        }
        return query(BASE + " AND " + HAS_CATEGORY + regionCondition(regions) + ORDER, viewerId, excludedUserIds, categories, regions, cursor, limit);
    }

    @Override
    public List<Long> findExploreFeedIds(Long viewerId, Collection<Long> excludedUserIds, Collection<String> categories,
            RegionFilter regions, FeedCursor cursor, int limit) {
        String notTaste = categories.isEmpty() ? "" : " AND NOT " + HAS_CATEGORY;
        return query(BASE + notTaste + regionCondition(regions) + ORDER, viewerId, excludedUserIds, categories, regions, cursor, limit);
    }

    private static String regionCondition(RegionFilter regions) {
        return regions.isEmpty() ? "" : " AND " + HAS_REGION;
    }

    private List<Long> query(String sql, Long viewerId, Collection<Long> excludedUserIds, Collection<String> categories,
            RegionFilter regions, FeedCursor cursor, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("viewerId", viewerId, Types.BIGINT)
                // 빈 NOT IN ()은 문법 오류라 어떤 회원도 아닌 0을 넣음
                .addValue("excluded", excludedUserIds.isEmpty() ? List.of(0L) : excludedUserIds)
                .addValue("cursorAt", cursor == null ? null : cursor.createdAt(), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("cursorId", cursor == null ? null : cursor.publicId(), Types.OTHER)
                .addValue("limit", limit);
        if (!categories.isEmpty()) {
            params.addValue("categories", categories);
        }
        if (!regions.isEmpty()) {
            params.addValue("regions", regions.joined());
        }
        return jdbc.queryForList(sql, params, Long.class);
    }
}
