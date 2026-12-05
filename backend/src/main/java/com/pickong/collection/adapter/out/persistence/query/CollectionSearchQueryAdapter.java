package com.pickong.collection.adapter.out.persistence.query;

import com.pickong.collection.application.dto.CollectionSearchItem;
import com.pickong.collection.application.port.out.CollectionSearchPort;
import com.pickong.common.domain.HangulQueryPolicy;
import com.pickong.user.application.dto.UserSummary;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 컬렉션 제목 검색 (#368). 자모 분해 · 초성은 마이그레이션 {@code add_collection_title_search} ·
 * {@code add_collection_title_choseong}의 {@code collection_title_jamo} · {@code collection_title_choseong}과
 * 같은 함수로 검색어를 바꿉니다.
 * <p>한글 입력 상태는 장소 검색과 같이 {@link HangulQueryPolicy}로 맞춥니다(#410): 겹자음은 풀고({@code ㅅㅅㅋㅄ}),
 * 마지막 받침을 다음 글자 첫 자음으로 옮긴 검색어({@code 성숰} → {@code 성수ㅋ})로도 앞부분 · 포함 일치를 봅니다.
 * <p>프로필 컬렉션 탭은 소유자 한 명이라 social의 관계 판정({@code relationOf})을 부르지만, 검색은 소유자가 섞여 있어
 * 같은 규칙({@code Visibility.allows})을 SQL로 옮겼습니다. follows · user_blocks · users는 읽기만 합니다(blueprint 6.1).
 * <p>찾는 조건은 trigram GIN 인덱스({@code ix_collections_title_jamo_trgm}, #370)를 쓰는 연산자로만 씁니다:
 * 포함 일치는 {@code LIKE}, 오타는 {@code <%}. 초성은 {@code ix_collections_title_choseong_trgm}(#410)을 씁니다. 함수 비교({@code strpos}, {@code word_similarity(...) >= ?})는 인덱스를 쓰지 못합니다.
 */
@Component
public class CollectionSearchQueryAdapter implements CollectionSearchPort {

    /**
     * 오타 기준값. pg_trgm {@code word_similarity}의 기본값({@code pg_trgm.word_similarity_threshold})입니다.
     * 제목은 여러 낱말이라(성수 카페 투어 모음) 제목 전체를 비교하는 {@code similarity}로는 오타가 잘 걸리지 않아,
     * 장소 검색(#366)과 같이 검색어와 제목 안에서 가장 비슷한 부분을 비교합니다.
     * <p>인덱스를 쓰는 {@code <%} 연산자는 DB 설정 {@code pg_trgm.word_similarity_threshold}(기본 0.6)로 후보를 고르고,
     * 이 값으로 한 번 더 거릅니다. 그래서 이 값은 DB 설정보다 낮출 수 없습니다.
     * <p>자모 3자 미만 검색어는 오타 조건을 보지 않습니다. 인덱스를 쓸 수 없고, 포함 일치와 결과가 같습니다(#370).
     */
    static final double MIN_WORD_SIMILARITY = 0.6;

    /**
     * 보이는 조건 (프로필 컬렉션 탭과 같음 + 탐색 비노출 제외):
     * <ul>
     *   <li>삭제 · 관리자 숨김 · 탐색 비노출({@code is_listed = false}) 제외, 소유자 ACTIVE</li>
     *   <li>공개 범위: PUBLIC은 모두, FOLLOWERS는 본인 · 팔로워, PRIVATE는 본인</li>
     *   <li>차단 사이(양방향)는 공개 범위와 관계없이 제외</li>
     * </ul>
     * 순위: 완전 일치(0) &gt; 앞부분 일치(1) &gt; 포함(2) &gt; 유사도(3).
     * 초성만 친 검색어({@code ㅅㅅㅋㅍ})는 초성 컬럼으로, 입력 도중 검색어({@code 성숰})는 받침을 옮긴 값으로 같은 단계를 매깁니다
     * (완전 일치 포함: {@code ㅅㅅㅋㅍ}는 {@code 성수 카페}와 완전 일치).
     * 초성 검색은 검색어가 초성만으로 되어 있고 한글 초성(U+1100–U+1112)이 하나 이상 있을 때만 켭니다.
     * 초성 함수는 한글 밖의 글자를 그대로 두므로, 이 확인이 없으면 영문 · 숫자만 친 검색어도 초성 검색이 됩니다(#429 리뷰).
     * 초성과 영문 · 숫자를 섞은 검색어({@code ㅅㅅ2})는 초성 검색입니다.
     * 같은 단계 안에서는 원래 검색어(또는 초성)로 일치한 것을 받침을 옮긴 값으로만 일치한 것보다 먼저 두고(장소 검색과 같음),
     * 그다음 최신순입니다.
     * <p>카드 컬럼을 {@code formatted}로 넣으므로 SQL의 {@code %} 글자는 {@code %%}로 씁니다.
     */
    private static final String SEARCH = """
            WITH params AS (
                SELECT CAST(:viewerId AS bigint) AS viewer_id,
                       collection_title_jamo(CAST(:query AS text)) AS q,
                       collection_title_choseong(CAST(:query AS text)) AS choseong,
                       collection_title_jamo(CAST(:typing AS text)) AS typing
            ),
            input AS (
                SELECT viewer_id, q, choseong, typing,
                       char_length(q) >= 3 AS typo,
                       q = choseong AND choseong ~ U&'[\\1100-\\1112]' AS by_choseong,
                       '%%' || replace(replace(replace(q, '\\', '\\\\'), '%%', '\\%%'), '_', '\\_') || '%%' AS q_like,
                       '%%' || replace(replace(replace(typing, '\\', '\\\\'), '%%', '\\%%'), '_', '\\_') || '%%' AS typing_like,
                       CASE WHEN q = choseong AND choseong ~ U&'[\\1100-\\1112]'
                            THEN '%%' || replace(replace(replace(choseong, '\\', '\\\\'), '%%', '\\%%'), '_', '\\_') || '%%'
                       END AS choseong_like
                  FROM params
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
               AND (c.title_jamo LIKE i.q_like
                    OR c.title_jamo LIKE i.typing_like
                    OR (i.typo AND i.q <%% c.title_jamo AND word_similarity(i.q, c.title_jamo) >= :minSimilarity)
                    OR c.title_choseong LIKE i.choseong_like)
             ORDER BY
               CASE
                 WHEN c.title_jamo = i.q
                   OR c.title_jamo = i.typing
                   OR (i.by_choseong AND c.title_choseong = i.choseong) THEN 0
                 WHEN strpos(c.title_jamo, i.q) = 1
                   OR (i.typing IS NOT NULL AND strpos(c.title_jamo, i.typing) = 1)
                   OR (i.by_choseong AND strpos(c.title_choseong, i.choseong) = 1) THEN 1
                 WHEN strpos(c.title_jamo, i.q) > 1
                   OR (i.typing IS NOT NULL AND strpos(c.title_jamo, i.typing) > 1)
                   OR (i.by_choseong AND strpos(c.title_choseong, i.choseong) > 1) THEN 2
                 ELSE 3
               END,
               CASE
                 WHEN strpos(c.title_jamo, i.q) > 0
                   OR (i.by_choseong AND strpos(c.title_choseong, i.choseong) > 0) THEN 0
                 ELSE 1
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
        String normalized = HangulQueryPolicy.splitCompoundConsonants(query);
        String typing = HangulQueryPolicy.withLastBatchimAsNextInitial(normalized).orElse(null);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("viewerId", viewerId)
                .addValue("query", normalized)
                .addValue("typing", typing)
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
