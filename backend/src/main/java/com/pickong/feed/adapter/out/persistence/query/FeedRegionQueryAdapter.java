package com.pickong.feed.adapter.out.persistence.query;

import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.application.port.out.FeedRegionQueryPort;
import com.pickong.feed.domain.model.RegionFilter;
import java.sql.Types;
import java.util.Collection;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 지역으로 거른 추천 게시물 (#122). places는 place 모듈 테이블이지만 query/ 아래 읽기 전용 SQL이라 허용 (blueprint 6.1)
 * 조건과 순서는 FeedJpaRepository.findRecommendedFeeds와 같게 유지
 */
@Repository
public class FeedRegionQueryAdapter implements FeedRegionQueryPort {

    // 장소의 지역이 고른 값과 같거나 "고른 값 + 공백"으로 시작하면 포함. 지도(FeedPlaceQueryAdapter)와 같은 조건
    static final String PLACE_IN_REGIONS = """
            EXISTS (SELECT 1 FROM unnest(string_to_array(CAST(:regions AS TEXT), ',')) AS r(name)
                     WHERE p.region = r.name OR starts_with(p.region, r.name || ' '))
            """;

    private static final String SQL = """
            SELECT f.id
              FROM feeds f
             WHERE f.visibility = 'PUBLIC'
               AND (CAST(:viewerId AS BIGINT) IS NULL OR f.user_id <> :viewerId)
               AND f.user_id NOT IN (:excluded)
               AND f.deleted_at IS NULL
               AND f.hidden_at IS NULL
               AND (CAST(:cursorAt AS TIMESTAMPTZ) IS NULL
                    OR (f.created_at, f.public_id) < (CAST(:cursorAt AS TIMESTAMPTZ), CAST(:cursorId AS UUID)))
               AND EXISTS (SELECT 1 FROM feed_places fp
                             JOIN places p ON p.id = fp.place_id
                            WHERE fp.feed_id = f.id
                              AND p.deleted_at IS NULL
                              AND """ + " " + PLACE_IN_REGIONS + """
                          )
             ORDER BY f.created_at DESC, f.public_id DESC
             LIMIT :limit
            """;

    // 어떤 경계 이름과도 맞지 않는 값의 수. 필터(PLACE_IN_REGIONS)와 같은 비교
    private static final String UNKNOWN_SQL = """
            SELECT count(*)
              FROM unnest(string_to_array(CAST(:regions AS TEXT), ',')) AS r(name)
             WHERE NOT EXISTS (SELECT 1 FROM region_boundaries b
                                WHERE b.name = r.name OR starts_with(b.name, r.name || ' '))
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public FeedRegionQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean allKnown(RegionFilter regions) {
        Long unknown = jdbc.queryForObject(UNKNOWN_SQL, new MapSqlParameterSource("regions", regions.joined()), Long.class);
        return unknown != null && unknown == 0;
    }

    @Override
    public List<Long> findRecommendedFeedIds(Long viewerId, Collection<Long> excludedUserIds, RegionFilter regions,
            FeedCursor cursor, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("viewerId", viewerId, Types.BIGINT)
                // 빈 NOT IN ()은 문법 오류라 어떤 회원도 아닌 0을 넣음
                .addValue("excluded", excludedUserIds.isEmpty() ? List.of(0L) : excludedUserIds)
                .addValue("regions", regions.joined())
                .addValue("cursorAt", cursor == null ? null : cursor.createdAt(), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("cursorId", cursor == null ? null : cursor.publicId(), Types.OTHER)
                .addValue("limit", limit);
        return jdbc.queryForList(SQL, params, Long.class);
    }
}
