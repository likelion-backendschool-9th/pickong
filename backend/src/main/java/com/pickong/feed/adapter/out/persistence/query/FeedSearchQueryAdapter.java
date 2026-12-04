package com.pickong.feed.adapter.out.persistence.query;

import com.pickong.feed.application.port.out.FeedSearchPort;
import java.util.Collection;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 게시물 키워드 검색 SQL (#369). 게시물 장소 이름은 places(place 모듈 테이블)를 읽기만 합니다 (blueprint 6.1).
 * <p>찾는 곳: 본문({@code feeds.content}), 나눠 쓴 텍스트 항목({@code feed_notes.content}), 사진 한마디({@code feed_photos.caption}),
 * 게시물 장소 이름({@code feed_places} → {@code places.name}, 삭제된 장소 제외. 게시물 응답의 장소와 같은 기준).
 * <p>포함 일치는 {@code LIKE} 대신 {@code strpos}로 봅니다. 검색어의 {@code %} · {@code _}를 따로 이스케이프하지 않아도 됩니다.
 * 대소문자는 무시하고, 장소 이름은 대부분 붙여 쓰므로(한국맥도날드강남2호점) 이름과 검색어 모두 공백을 지우고 비교합니다.
 * 본문은 사람이 띄어 쓴 글이라 그대로 비교합니다.
 * <p>인덱스는 걸지 않습니다. 속도 측정(#370) 뒤에 정합니다.
 */
@Repository
public class FeedSearchQueryAdapter implements FeedSearchPort {

    /** 빈 목록을 IN ()으로 넘기면 문법 오류라 어떤 회원과도 같지 않은 id 하나를 대신 넣습니다 (IDENTITY는 1부터) */
    private static final List<Long> NONE = List.of(0L);

    /**
     * 보이는 조건 (피드 목록과 같음): 내 글은 공개 범위와 관계없이,
     * 남의 글은 빼는 작성자가 아니고 전체 공개이거나 팔로우한 사람의 팔로워 공개. 삭제 · 관리자 숨김 제외.
     * 순서: 최신순(작성 시각, 공개 id 내림차순) — 피드 목록과 같은 정렬.
     */
    private static final String SEARCH = """
            WITH input AS (
                SELECT lower(CAST(:query AS text)) AS q,
                       regexp_replace(lower(CAST(:query AS text)), '\\s+', '', 'g') AS place_q
            )
            SELECT f.id
              FROM feeds f
             CROSS JOIN input i
             WHERE f.deleted_at IS NULL
               AND f.hidden_at IS NULL
               AND (
                    f.user_id = :viewerId
                 OR (f.user_id NOT IN (:excludedIds)
                     AND (f.visibility = 'PUBLIC'
                          OR (f.visibility = 'FOLLOWERS' AND f.user_id IN (:followeeIds))))
               )
               AND (
                    strpos(lower(f.content), i.q) > 0
                 OR EXISTS (SELECT 1 FROM feed_notes n
                             WHERE n.feed_id = f.id AND strpos(lower(n.content), i.q) > 0)
                 OR EXISTS (SELECT 1 FROM feed_photos ph
                             WHERE ph.feed_id = f.id AND strpos(lower(ph.caption), i.q) > 0)
                 OR EXISTS (SELECT 1 FROM feed_places fpl
                              JOIN places p ON p.id = fpl.place_id AND p.deleted_at IS NULL
                             WHERE fpl.feed_id = f.id
                               AND strpos(regexp_replace(lower(p.name), '\\s+', '', 'g'), i.place_q) > 0)
               )
             ORDER BY f.created_at DESC, f.public_id DESC
             LIMIT :limit
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public FeedSearchQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Long> search(long viewerId, String query, Collection<Long> excludedAuthorIds,
            Collection<Long> followeeIds, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("viewerId", viewerId)
                .addValue("query", query)
                .addValue("excludedIds", orNone(excludedAuthorIds))
                .addValue("followeeIds", orNone(followeeIds))
                .addValue("limit", limit);
        return jdbc.queryForList(SEARCH, params, Long.class);
    }

    private static Collection<Long> orNone(Collection<Long> ids) {
        return ids == null || ids.isEmpty() ? NONE : ids;
    }
}
