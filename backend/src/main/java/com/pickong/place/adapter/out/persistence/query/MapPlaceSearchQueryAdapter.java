package com.pickong.place.adapter.out.persistence.query;

import com.pickong.common.domain.GeoPoint;
import com.pickong.place.application.dto.MapPlaceSearchItem;
import com.pickong.place.application.port.out.MapPlaceSearchPort;
import com.pickong.place.domain.policy.HangulQueryPolicy;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 장소 이름 검색. 자모 분해 · 초성은 마이그레이션 {@code add_place_name_search}의
 * {@code place_name_jamo} · {@code place_name_choseong}과 같은 함수로 검색어를 바꿉니다.
 * <p>한글 입력 상태는 {@link HangulQueryPolicy}로 맞춥니다: 겹자음은 풀고({@code ㅅㅌㅄ}),
 * 마지막 받침을 다음 글자 첫 자음으로 옮긴 검색어({@code 블룹} → {@code 블루ㅂ})로도 앞부분 · 포함 일치를 봅니다.
 * <p>인덱스는 걸지 않습니다. 속도 측정(#370) 뒤에 정합니다.
 */
@Component
public class MapPlaceSearchQueryAdapter implements MapPlaceSearchPort {

    /**
     * 오타 기준값. pg_trgm {@code word_similarity}의 기본값({@code pg_trgm.word_similarity_threshold})입니다.
     * 장소 이름에는 지점명이 붙어(스타벅스강남R) 이름 전체를 비교하는 {@code similarity}로는 오타가 거의 걸리지 않아,
     * 검색어와 이름 안에서 가장 비슷한 부분을 비교합니다. 자모 기준 {@code 스타벗스}는 {@code 스타벅스강남R}과 0.6,
     * {@code 스타박스}와 0.5입니다. #370에서 조정합니다.
     */
    static final double MIN_WORD_SIMILARITY = 0.6;

    /**
     * 순위: 완전 일치(0) > 앞부분 일치(1) > 포함(2) > 유사도(3).
     * 초성만 친 검색어({@code ㅅㅌㅂㅅ})는 초성 컬럼으로, 입력 도중 검색어({@code 블룹})는 받침을 옮긴 값으로 같은 단계를 매깁니다.
     * 같은 단계 안에서는 원래 검색어(또는 초성)로 일치한 곳을 받침을 옮긴 값으로만 일치한 곳보다 먼저 둡니다
     * ({@code 수선} → {@code 보리수선릉점}이 {@code 수서난원}보다 먼저).
     * 거리 정렬은 좌표가 있을 때만, 같은 단계 안에서 적용합니다.
     */
    private static final String SEARCH = """
            WITH norm AS (
                SELECT raw,
                       place_name_jamo(raw) AS jamo,
                       place_name_choseong(raw) AS choseong,
                       place_name_jamo(typing) AS typing
                  FROM (SELECT CAST(? AS text) AS raw, CAST(? AS text) AS typing) input
            )
            SELECT p.public_id, p.name, p.address, p.region, p.category, p.source_type, p.visibility,
                   p.description, p.image_url,
                   ST_Y(p.location::geometry) AS lat, ST_X(p.location::geometry) AS lng
              FROM places p
             CROSS JOIN norm n
             WHERE p.deleted_at IS NULL
               AND (p.visibility = 'PUBLIC' OR p.owner_id = CAST(? AS bigint))
               AND (p.category <> 'STATION' OR strpos(n.raw, '역') > 0)
               AND n.jamo <> ''
               AND (
                    strpos(p.name_jamo, n.jamo) > 0
                 OR (n.typing IS NOT NULL AND strpos(p.name_jamo, n.typing) > 0)
                 OR word_similarity(n.jamo, p.name_jamo) >= ?
                 OR (n.jamo = n.choseong AND n.choseong <> '' AND strpos(p.name_choseong, n.choseong) > 0)
               )
             ORDER BY
               CASE
                 WHEN p.name_jamo = n.jamo THEN 0
                 WHEN strpos(p.name_jamo, n.jamo) = 1
                   OR (n.typing IS NOT NULL AND strpos(p.name_jamo, n.typing) = 1)
                   OR (n.jamo = n.choseong AND n.choseong <> '' AND strpos(p.name_choseong, n.choseong) = 1) THEN 1
                 WHEN strpos(p.name_jamo, n.jamo) > 1
                   OR (n.typing IS NOT NULL AND strpos(p.name_jamo, n.typing) > 1)
                   OR (n.jamo = n.choseong AND n.choseong <> '' AND strpos(p.name_choseong, n.choseong) > 1) THEN 2
                 ELSE 3
               END,
               CASE
                 WHEN strpos(p.name_jamo, n.jamo) > 0
                   OR (n.jamo = n.choseong AND n.choseong <> '' AND strpos(p.name_choseong, n.choseong) > 0) THEN 0
                 ELSE 1
               END,
               CASE
                 WHEN CAST(? AS boolean)
                 THEN ST_Distance(p.location, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography)
               END,
               word_similarity(n.jamo, p.name_jamo) DESC,
               p.id
             LIMIT ?
            """;

    private final JdbcTemplate jdbc;

    public MapPlaceSearchQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<MapPlaceSearchItem> search(Long viewerId, String query, GeoPoint center, int limit) {
        boolean byDistance = center != null;
        double longitude = byDistance ? center.longitude() : 0;
        double latitude = byDistance ? center.latitude() : 0;
        String normalized = HangulQueryPolicy.splitCompoundConsonants(query);
        String typing = HangulQueryPolicy.withLastBatchimAsNextInitial(normalized).orElse(null);
        return jdbc.query(SEARCH, (rs, rowNum) -> toItem(rs),
                normalized, typing, viewerId, MIN_WORD_SIMILARITY, byDistance, longitude, latitude, limit);
    }

    private static MapPlaceSearchItem toItem(ResultSet rs) throws SQLException {
        return new MapPlaceSearchItem(
                rs.getObject("public_id", UUID.class),
                rs.getString("name"),
                rs.getString("address"),
                rs.getString("region"),
                rs.getDouble("lat"),
                rs.getDouble("lng"),
                rs.getString("category"),
                rs.getString("source_type"),
                rs.getString("visibility"),
                rs.getString("description"),
                rs.getString("image_url"));
    }
}
