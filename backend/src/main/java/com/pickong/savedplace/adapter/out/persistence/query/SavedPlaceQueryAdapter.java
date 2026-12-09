package com.pickong.savedplace.adapter.out.persistence.query;

import com.pickong.savedplace.application.dto.SavedPlaceInfo;
import com.pickong.savedplace.application.dto.SavedPlacePhotoResult;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import com.pickong.savedplace.application.port.out.SavedPlaceQueryPort;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 내 저장 장소와 장소 표시 정보를 한 번에 읽습니다. places · feeds · collections · collection_places · media_files는
 * 읽기만 합니다 (backend_blueprint.md 6.1 조회 예외).
 * place · feed 모듈의 저장소와 엔티티는 주입하지 않습니다.
 */
@Component
public class SavedPlaceQueryAdapter implements SavedPlaceQueryPort {

    /**
     * 삭제된 장소와, 볼 수 없게 된 남의 비공개 장소는 읽지 않습니다. 남의 내 장소(비공개)도 내가 볼 수 있는 게시물에 올라가 있으면
     * 읽습니다(#312, 게시물 공개 범위를 따름). 그 게시물이 지워지거나 볼 수 없게 되면 목록에서도 빠집니다.
     * 출처 게시물 · 컬렉션은 지금 이 회원이 열 수 있을 때만 공개 id(refId)를 내보냅니다. 삭제됐거나, 숨김(작성자 제외)이거나,
     * 공개 범위가 바뀌거나 팔로우를 끊어 볼 수 없게 되거나, 남의 컬렉션이 유료로 바뀌면 refId는 null이고
     * 타인의 유료 컬렉션은 출처 문구와 종류도 제거합니다. 저장한 장소와 개인 기록은 유지합니다.
     * collection_ids는 이 저장 장소를 담은 내 컬렉션(#571)으로, 내 컬렉션 목록(GET /collections)과 같이
     * 삭제 · 관리자 숨김 컬렉션을 빼고 내가 정한 순서(sort_order, #584)입니다. 컬렉션에는 소유자의 저장 장소만 담기지만 소유자 조건도 둡니다.
     */
    private static final String SELECT_MINE = """
            SELECT s.id, s.visit_status, s.memo,
                   CASE WHEN paid_source.id IS NOT NULL THEN 'SEARCH' ELSE s.source_type END AS saved_source,
                   CASE WHEN paid_source.id IS NULL THEN s.source_label END AS source_label, s.source_url,
                   s.created_at, f.public_id::text AS feed_public_id, c.public_id::text AS collection_public_id,
                   p.public_id, p.name, p.address, p.region,
                   ST_Y(p.location::geometry) AS lat, ST_X(p.location::geometry) AS lng,
                   p.category, p.source_type AS place_source, p.visibility, p.description, p.image_url,
                   origin.public_id AS copied_from_public_id,
                   ph.id AS photo_id, ph.storage_key AS photo_storage_key, ph.created_at AS photo_created_at,
                   ARRAY(SELECT mc.public_id::text
                           FROM collection_places cp
                           JOIN collections mc ON mc.id = cp.collection_id
                          WHERE cp.saved_place_id = s.id
                            AND mc.owner_id = s.user_id
                            AND mc.deleted_at IS NULL
                            AND mc.hidden_at IS NULL
                          ORDER BY mc.sort_order, mc.id) AS collection_ids
              FROM saved_places s
              JOIN places p ON p.id = s.place_id
              LEFT JOIN places origin ON origin.id = p.copied_from_place_id
              LEFT JOIN LATERAL (
                  SELECT sp.id, mf.storage_key, sp.created_at
                    FROM saved_place_photos sp
                    JOIN media_files mf ON mf.id = sp.media_id AND mf.status IN ('UPLOADED', 'PROCESSED')
                   WHERE sp.saved_place_id = s.id
                   ORDER BY sp.position
                   LIMIT 1
              ) ph ON true
              LEFT JOIN feeds f ON f.id = s.source_feed_id AND f.deleted_at IS NULL
                   AND (f.hidden_at IS NULL OR f.user_id = s.user_id) AND %1$s
              LEFT JOIN collections c ON c.id = s.source_collection_id AND c.deleted_at IS NULL
                   AND (c.hidden_at IS NULL OR c.owner_id = s.user_id) AND %2$s AND %3$s
              LEFT JOIN collections paid_source ON paid_source.id = s.source_collection_id
                   AND paid_source.price IS NOT NULL AND paid_source.owner_id <> s.user_id
             WHERE s.user_id = :userId
               AND %4$s
            """.formatted(SourceVisibilitySql.feedReadableBy("f", "s.user_id"), SourceVisibilitySql.collectionReadableBy("c", "s.user_id"),
                    SourceVisibilitySql.collectionUnlockedFor("c", "s.user_id"), SourceVisibilitySql.placeVisibleTo("p", "s.user_id"));

    /** 장소 상세(#312): 남의 비공개 장소라도 내가 볼 수 있는 게시물에 올라가 있으면 볼 수 있음 */
    private static final String PLACE_ON_READABLE_FEED = """
            SELECT EXISTS (SELECT 1 FROM places p WHERE p.public_id = :placeId AND p.deleted_at IS NULL AND %s)
            """.formatted(SourceVisibilitySql.placeOnReadableFeed("p", ":userId"));

    private static final String ORDER = " ORDER BY s.created_at DESC, s.id DESC";

    private final NamedParameterJdbcTemplate jdbc;

    public SavedPlaceQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<SavedPlaceResult> findByUserId(long userId) {
        return jdbc.query(SELECT_MINE + ORDER, new MapSqlParameterSource("userId", userId), (rs, rowNum) -> toResult(rs));
    }

    @Override
    public List<SavedPlaceResult> findByUserIdAndIds(long userId, Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId).addValue("ids", ids);
        return jdbc.query(SELECT_MINE + " AND s.id IN (:ids)" + ORDER, params, (rs, rowNum) -> toResult(rs));
    }

    /** 그 장소를 저장한 기록. 남의 내 장소를 가져와 복제본으로 저장했으면 원본 id로도 찾습니다(#509). 둘 다 있으면 그 장소 자체를 먼저 */
    @Override
    public Optional<SavedPlaceResult> findByUserIdAndPlace(long userId, UUID placeId) {
        var params = new MapSqlParameterSource("userId", userId).addValue("placeId", placeId);
        return jdbc.query(SELECT_MINE + " AND (p.public_id = :placeId OR origin.public_id = :placeId)"
                        + " ORDER BY (p.public_id = :placeId) DESC, s.id LIMIT 1", params, (rs, rowNum) -> toResult(rs))
                .stream().findFirst();
    }

    @Override
    public boolean isPlaceOnReadableFeed(long userId, UUID placeId) {
        var params = new MapSqlParameterSource("userId", userId).addValue("placeId", placeId);
        return Boolean.TRUE.equals(jdbc.queryForObject(PLACE_ON_READABLE_FEED, params, Boolean.class));
    }

    private static SavedPlaceResult toResult(ResultSet rs) throws SQLException {
        String source = rs.getString("saved_source");
        return new SavedPlaceResult(
                rs.getLong("id"),
                new SavedPlaceInfo(
                        rs.getObject("public_id", UUID.class),
                        rs.getString("name"),
                        rs.getString("address"),
                        rs.getString("region"),
                        rs.getDouble("lat"),
                        rs.getDouble("lng"),
                        rs.getString("category"),
                        rs.getString("place_source"),
                        rs.getString("visibility"),
                        rs.getString("description"),
                        rs.getString("image_url"),
                        rs.getObject("copied_from_public_id", UUID.class)),
                rs.getString("visit_status"),
                rs.getString("memo"),
                source,
                refId(source, rs.getString("feed_public_id"), rs.getString("collection_public_id"), rs.getString("source_url")),
                rs.getString("source_label"),
                rs.getObject("created_at", OffsetDateTime.class),
                photo(rs),
                collectionIds(rs));
    }

    /** 내가 올린 사진 (#292). 주소는 서비스가 서명해 채웁니다. 지금은 장소당 1장이라 순서가 가장 앞인 한 장만 읽습니다 */
    private static SavedPlacePhotoResult photo(ResultSet rs) throws SQLException {
        long id = rs.getLong("photo_id");
        if (rs.wasNull()) {
            return null;
        }
        return new SavedPlacePhotoResult(id, rs.getString("photo_storage_key"), null,
                rs.getObject("photo_created_at", OffsetDateTime.class));
    }

    /** 이 저장 장소를 담은 내 컬렉션의 공개 id (#571) */
    private static List<String> collectionIds(ResultSet rs) throws SQLException {
        Array array = rs.getArray("collection_ids");
        return array == null ? List.of() : List.of((String[]) array.getArray());
    }

    /** 게시물 출처는 게시물 공개 id, 컬렉션 출처는 컬렉션 공개 id, 링크 가져오기는 원문 URL입니다. */
    private static String refId(String source, String feedPublicId, String collectionPublicId, String sourceUrl) {
        return switch (source) {
            case "FEED" -> feedPublicId;
            case "COLLECTION" -> collectionPublicId;
            case "LINK_IMPORT" -> sourceUrl;
            case null, default -> null;
        };
    }
}
