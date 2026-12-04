package com.pickong.collection.adapter.out.persistence.query;

import com.pickong.collection.application.dto.CollectionSearchItem;
import com.pickong.collection.application.port.out.CollectionSearchPort;
import com.pickong.user.application.dto.UserSummary;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 컬렉션 제목 검색 (#368). 자모 분해는 마이그레이션 {@code add_collection_title_search}의
 * {@code collection_title_jamo}와 같은 함수로 검색어를 바꿉니다.
 * <p>프로필 컬렉션 탭은 소유자 한 명이라 social의 관계 판정({@code relationOf})을 부르지만, 검색은 소유자가 섞여 있어
 * 같은 규칙({@code Visibility.allows})을 SQL로 옮겼습니다. follows · user_blocks · users는 읽기만 합니다(blueprint 6.1).
 * <p>인덱스는 걸지 않습니다. 속도 측정(#370) 뒤에 정합니다.
 */
@Component
public class CollectionSearchQueryAdapter implements CollectionSearchPort {

    /**
     * 오타 기준값. pg_trgm {@code word_similarity}의 기본값({@code pg_trgm.word_similarity_threshold})입니다.
     * 제목은 여러 낱말이라(성수 카페 투어 모음) 제목 전체를 비교하는 {@code similarity}로는 오타가 잘 걸리지 않아,
     * 장소 검색(#366)과 같이 검색어와 제목 안에서 가장 비슷한 부분을 비교합니다. #370에서 조정합니다.
     */
    static final double MIN_WORD_SIMILARITY = 0.6;

    /**
     * 보이는 조건 (프로필 컬렉션 탭과 같음 + 탐색 비노출 제외):
     * <ul>
     *   <li>삭제 · 관리자 숨김 · 탐색 비노출({@code is_listed = false}) 제외, 소유자 ACTIVE</li>
     *   <li>공개 범위: PUBLIC은 모두, FOLLOWERS는 본인 · 팔로워, PRIVATE는 본인</li>
     *   <li>차단 사이(양방향)는 공개 범위와 관계없이 제외</li>
     * </ul>
     * 순위: 완전 일치(0) &gt; 앞부분 일치(1) &gt; 포함(2) &gt; 유사도(3), 같으면 최신순.
     */
    private static final String SEARCH = """
            WITH input AS (
                SELECT CAST(:viewerId AS bigint) AS viewer_id, collection_title_jamo(CAST(:query AS text)) AS q
            )
            SELECT %s,
                   u.id AS owner_id, u.public_id AS owner_public_id, u.username AS owner_username,
                   u.display_name AS owner_name, u.profile_image_url AS owner_profile_image_url
              FROM collections c
              JOIN users u ON u.id = c.owner_id AND u.status = 'ACTIVE'
             CROSS JOIN input i
             WHERE c.deleted_at IS NULL
               AND c.hidden_at IS NULL
               AND c.is_listed
               AND i.q <> ''
               AND (
                    c.visibility = 'PUBLIC'
                 OR c.owner_id = i.viewer_id
                 OR (c.visibility = 'FOLLOWERS'
                     AND EXISTS (SELECT 1 FROM follows f
                                  WHERE f.follower_id = i.viewer_id AND f.followee_id = c.owner_id))
               )
               AND NOT EXISTS (SELECT 1 FROM user_blocks b
                                WHERE (b.blocker_id = i.viewer_id AND b.blocked_id = c.owner_id)
                                   OR (b.blocker_id = c.owner_id AND b.blocked_id = i.viewer_id))
               AND (strpos(c.title_jamo, i.q) > 0 OR word_similarity(i.q, c.title_jamo) >= :minSimilarity)
             ORDER BY
               CASE
                 WHEN c.title_jamo = i.q THEN 0
                 WHEN strpos(c.title_jamo, i.q) = 1 THEN 1
                 WHEN strpos(c.title_jamo, i.q) > 1 THEN 2
                 ELSE 3
               END,
               c.created_at DESC,
               c.id DESC
             LIMIT :limit
            """.formatted(CollectionQueryAdapter.CARD_COLUMNS);

    private final NamedParameterJdbcTemplate jdbc;

    public CollectionSearchQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<CollectionSearchItem> search(long viewerId, String query, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("viewerId", viewerId)
                .addValue("query", query)
                .addValue("minSimilarity", MIN_WORD_SIMILARITY)
                .addValue("limit", limit);
        return jdbc.query(SEARCH, params, (rs, rowNum) -> toItem(rs, viewerId));
    }

    private static CollectionSearchItem toItem(ResultSet rs, long viewerId) throws SQLException {
        long ownerId = rs.getLong("owner_id");
        UserSummary owner = new UserSummary(
                ownerId,
                rs.getObject("owner_public_id", UUID.class),
                rs.getString("owner_username"),
                rs.getString("owner_name"),
                rs.getString("owner_profile_image_url"));
        return new CollectionSearchItem(CollectionQueryAdapter.toSummary(rs), owner, ownerId == viewerId);
    }
}
