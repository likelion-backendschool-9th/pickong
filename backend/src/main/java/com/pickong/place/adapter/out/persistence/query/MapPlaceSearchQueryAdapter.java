package com.pickong.place.adapter.out.persistence.query;

import com.pickong.common.domain.BoundingBox;
import com.pickong.common.domain.GeoPoint;
import com.pickong.place.application.dto.MapPlaceSearchItem;
import com.pickong.place.application.port.out.MapPlaceSearchPort;
import com.pickong.common.domain.HangulQueryPolicy;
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
 * <p>찾는 조건은 trigram GIN 인덱스({@code ix_places_name_jamo_trgm} · {@code ix_places_name_choseong_trgm}, #370)를 쓰는
 * 연산자로만 씁니다: 포함 일치는 {@code LIKE}, 오타는 {@code <%}. {@code strpos} · {@code word_similarity(...) >= ?} 같은
 * 함수 비교는 인덱스를 쓰지 못하고, {@code OR} 갈래 하나라도 인덱스를 못 쓰면 표 전체를 읽습니다. 순위 계산(ORDER BY)은
 * 찾은 행에만 하므로 함수를 그대로 씁니다.
 */
@Component
public class MapPlaceSearchQueryAdapter implements MapPlaceSearchPort {

    /**
     * 오타 기준값. pg_trgm {@code word_similarity}의 기본값({@code pg_trgm.word_similarity_threshold})입니다.
     * 장소 이름에는 지점명이 붙어(스타벅스강남R) 이름 전체를 비교하는 {@code similarity}로는 오타가 거의 걸리지 않아,
     * 검색어와 이름 안에서 가장 비슷한 부분을 비교합니다. 자모 기준 {@code 스타벗스}는 {@code 스타벅스강남R}과 0.6,
     * {@code 스타박스}와 0.5입니다.
     * <p>인덱스를 쓰는 {@code <%} 연산자는 DB 설정 {@code pg_trgm.word_similarity_threshold}(기본 0.6)로 후보를 고르고,
     * 이 값으로 한 번 더 거릅니다. 그래서 이 값은 DB 설정보다 낮출 수 없습니다(낮추면 DB 설정값이 적용됨).
     * <p>자모 3자 미만 검색어는 오타 조건을 보지 않습니다. trigram 인덱스를 쓸 수 없어 모든 행에 유사도를 계산하게 되고,
     * 0.6을 넘으려면 검색어가 이름 안에 그대로 있어야 해서 포함 일치와 결과가 같습니다(#370).
     */
    static final double MIN_WORD_SIMILARITY = 0.6;

    /**
     * 순위: 완전 일치(0) > 앞부분 일치(1) > 포함(2) > 유사도(3).
     * 초성만 친 검색어({@code ㅅㅌㅂㅅ})는 초성 컬럼으로, 입력 도중 검색어({@code 블룹})는 받침을 옮긴 값으로 같은 단계를 매깁니다
     * (완전 일치 포함: {@code ㅅㅌㅂㅅ}는 {@code 스타벅스}와 완전 일치, #429 리뷰).
     * 초성 검색은 검색어가 초성만으로 되어 있고 한글 초성(U+1100–U+1112)이 하나 이상 있을 때만 켭니다.
     * 초성 함수는 한글 밖의 글자를 그대로 두므로, 이 확인이 없으면 영문 · 숫자만 친 검색어도 초성 검색이 됩니다.
     * 같은 단계 안에서는 원래 검색어(또는 초성)로 일치한 곳을 받침을 옮긴 값으로만 일치한 곳보다 먼저 둡니다
     * ({@code 수선} → {@code 보리수선릉점}이 {@code 수서난원}보다 먼저).
     * 거리 정렬은 좌표가 있을 때만, 같은 단계 안에서 적용합니다.
     * 거리는 구면으로 계산합니다({@code use_spheroid = false}). 회전타원체 계산은 프로세스마다 처음 한 번 준비에 약 100ms가 들고,
     * 병렬 작업자는 매번 새 프로세스라 검색마다 그 비용을 냅니다(#370). 정렬용이라 0.3% 안쪽 오차는 문제가 되지 않습니다.
     */
    private static final String SEARCH = """
            WITH input AS (
                SELECT raw,
                       place_name_jamo(raw) AS jamo,
                       place_name_choseong(raw) AS choseong,
                       place_name_jamo(typing) AS typing
                  FROM (SELECT CAST(? AS text) AS raw, CAST(? AS text) AS typing) params
            ),
            norm AS (
                SELECT raw, jamo, choseong, typing,
                       char_length(jamo) >= 3 AS typo,
                       jamo = choseong AND choseong ~ U&'[\\1100-\\1112]' AS by_choseong,
                       '%' || replace(replace(replace(jamo, '\\', '\\\\'), '%', '\\%'), '_', '\\_') || '%' AS jamo_like,
                       '%' || replace(replace(replace(typing, '\\', '\\\\'), '%', '\\%'), '_', '\\_') || '%' AS typing_like,
                       CASE WHEN jamo = choseong AND choseong ~ U&'[\\1100-\\1112]'
                            THEN '%' || replace(replace(replace(choseong, '\\', '\\\\'), '%', '\\%'), '_', '\\_') || '%'
                       END AS choseong_like
                  FROM input
            )
            SELECT p.public_id, p.name, p.address, p.region, p.category, p.source_type, p.visibility,
                   p.description, p.image_url,
                   ST_Y(p.location::geometry) AS lat, ST_X(p.location::geometry) AS lng
              FROM places p
             CROSS JOIN norm n
             WHERE p.deleted_at IS NULL
               AND (p.visibility = 'PUBLIC' OR p.owner_id = CAST(? AS bigint))
               AND (p.category <> 'STATION' OR strpos(n.raw, '역') > 0)
               /*building*/
               AND n.jamo <> ''
               AND (
                    p.name_jamo LIKE n.jamo_like
                 OR p.name_jamo LIKE n.typing_like
                 OR (n.typo AND n.jamo <% p.name_jamo AND word_similarity(n.jamo, p.name_jamo) >= ?)
                 OR p.name_choseong LIKE n.choseong_like
               )
             ORDER BY
               CASE
                 WHEN p.name_jamo = n.jamo
                   OR p.name_jamo = n.typing
                   OR (n.by_choseong AND p.name_choseong = n.choseong) THEN 0
                 WHEN strpos(p.name_jamo, n.jamo) = 1
                   OR (n.typing IS NOT NULL AND strpos(p.name_jamo, n.typing) = 1)
                   OR (n.by_choseong AND strpos(p.name_choseong, n.choseong) = 1) THEN 1
                 WHEN strpos(p.name_jamo, n.jamo) > 1
                   OR (n.typing IS NOT NULL AND strpos(p.name_jamo, n.typing) > 1)
                   OR (n.by_choseong AND strpos(p.name_choseong, n.choseong) > 1) THEN 2
                 ELSE 3
               END,
               CASE
                 WHEN strpos(p.name_jamo, n.jamo) > 0
                   OR (n.by_choseong AND strpos(p.name_choseong, n.choseong) > 0) THEN 0
                 ELSE 1
               END,
               CASE
                 WHEN CAST(? AS boolean)
                 THEN ST_Distance(p.location, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, false)
               END,
               word_similarity(n.jamo, p.name_jamo) DESC,
               p.id
             LIMIT ?
            """;

    /**
     * 복합 건물 범위 (#264): 주소가 같고(앞뒤 공백 무시) 건물 영역 안. 영역은 {@code ix_places_location_geom}(GiST)을 쓰는
     * {@code &&} 연산자로 거릅니다. 범위가 없을 때는 이 조건을 빼서, 지도 검색의 쿼리 계획이 바뀌지 않게 합니다.
     */
    private static final String BUILDING_CONDITION =
            "AND btrim(p.address) = ? AND p.location::geometry && ST_MakeEnvelope(?, ?, ?, ?, 4326)";

    private static final String SEARCH_ALL = SEARCH.replace("/*building*/", "");
    private static final String SEARCH_IN_BUILDING = SEARCH.replace("/*building*/", BUILDING_CONDITION);

    private final JdbcTemplate jdbc;

    public MapPlaceSearchQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<MapPlaceSearchItem> search(Long viewerId, String query, GeoPoint center, String address,
            BoundingBox area, int limit) {
        if ((address == null) != (area == null)) {
            throw new IllegalArgumentException("건물 주소와 영역은 함께 주어야 합니다");
        }
        boolean byDistance = center != null;
        double longitude = byDistance ? center.longitude() : 0;
        double latitude = byDistance ? center.latitude() : 0;
        String normalized = HangulQueryPolicy.splitCompoundConsonants(query);
        String typing = HangulQueryPolicy.withLastBatchimAsNextInitial(normalized).orElse(null);
        if (area == null) {
            return jdbc.query(SEARCH_ALL, (rs, rowNum) -> toItem(rs),
                    normalized, typing, viewerId, MIN_WORD_SIMILARITY, byDistance, longitude, latitude, limit);
        }
        return jdbc.query(SEARCH_IN_BUILDING, (rs, rowNum) -> toItem(rs),
                normalized, typing, viewerId, address, area.west(), area.south(), area.east(), area.north(),
                MIN_WORD_SIMILARITY, byDistance, longitude, latitude, limit);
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
