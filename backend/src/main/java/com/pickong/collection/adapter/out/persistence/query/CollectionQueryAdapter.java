package com.pickong.collection.adapter.out.persistence.query;

import com.pickong.collection.application.dto.CollectionDetailSource;
import com.pickong.collection.application.dto.CollectionPlaceItem;
import com.pickong.collection.application.dto.CollectionPlaceSource;
import com.pickong.collection.application.dto.CollectionSummary;
import com.pickong.collection.application.port.out.CollectionQueryPort;
import com.pickong.collection.domain.policy.CollectionPlaceOrder;
import com.pickong.collection.domain.vo.CollectionSaleStatus;
import com.pickong.common.domain.Visibility;
import com.pickong.user.application.dto.UserSummary;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 컬렉션 카드 · 상세를 읽습니다. places · saved_places · users는 읽기만 하고(blueprint 6.1 조회 예외),
 * 다른 모듈의 저장소와 엔티티는 주입하지 않습니다.
 */
@Component
public class CollectionQueryAdapter implements CollectionQueryPort {

    /**
     * {@code viewer}(SQL 식)가 볼 수 있는 장소인지: 삭제되지 않았고, 전체 공개이거나 viewer가 직접 추가한 장소.
     * 남이 직접 추가한 비공개 장소는 컬렉션에 담겨 있어도 보여 주지 않습니다 (#283 표지와 같은 기준).
     */
    private static final String PLACE_VISIBLE = "p.deleted_at IS NULL AND (p.visibility = 'PUBLIC' OR p.owner_id = :viewerId)";

    /**
     * 표지는 순서상 첫 번째로 사진이 있는 장소의 사진입니다 (mock과 같은 규칙).
     * <p>직접 고른 표지(cover_media_id)는 아직 정하는 API가 없어 읽지 않습니다. 표지 지정 작업에서
     * media의 서명 주소와 함께 붙입니다 (media_files.storage_key → MediaDownloadUseCase).
     */
    private static final String CARD_COLUMNS = """
            c.public_id, c.title, c.description, c.visibility, c.pin_color, c.pin_icon, c.is_listed,
                   c.place_count, c.price,
                   CASE
                     WHEN c.price IS NULL THEN 'FREE'
                     WHEN c.sale_enabled AND c.visibility = 'PUBLIC' AND c.hidden_at IS NULL
                          AND EXISTS (SELECT 1 FROM users seller JOIN creators cr ON cr.user_id = seller.id
                                       WHERE seller.id = c.owner_id AND seller.status = 'ACTIVE'
                                         AND cr.status = 'APPROVED')
                          AND collection_public_place_count(c.id) >= 3 THEN 'ON_SALE'
                     ELSE 'PAUSED'
                   END AS sale_status,
                   (   SELECT p.image_url
                         FROM collection_places cp
                         JOIN places p ON p.id = cp.place_id
                        WHERE cp.collection_id = c.id
                          AND p.image_url IS NOT NULL
                          AND %s
                        ORDER BY cp.sort_order, cp.id
                        LIMIT 1) AS cover_image_url""".formatted(PLACE_VISIBLE);

    private static final String SELECT_BY_OWNER = """
            SELECT %s
              FROM collections c
             WHERE c.owner_id = :ownerId
               AND c.deleted_at IS NULL
               AND c.hidden_at IS NULL
               AND c.visibility IN (:visibilities)
             ORDER BY c.created_at DESC, c.id DESC
            """.formatted(CARD_COLUMNS);

    /** 상세: 소유자가 정상(ACTIVE) 회원이어야 함 (프로필 · 프로필 컬렉션 탭과 같은 기준). 숨김 · 공개 범위는 서비스가 판단 */
    private static final String SELECT_DETAIL = """
            SELECT c.id, c.hidden_at IS NOT NULL AS hidden,
                   u.id AS owner_id, u.public_id AS owner_public_id, u.username AS owner_username,
                   u.display_name AS owner_name, u.profile_image_url AS owner_profile_image_url,
                   %s
              FROM collections c
              JOIN users u ON u.id = c.owner_id AND u.status = 'ACTIVE'
             WHERE c.public_id = :publicId
               AND c.deleted_at IS NULL
            """.formatted(CARD_COLUMNS);

    private static final String SELECT_PLACES = """
            SELECT p.public_id, p.name, p.address, p.region,
                   ST_Y(p.location::geometry) AS lat, ST_X(p.location::geometry) AS lng,
                   p.category, p.source_type, p.visibility, p.description, p.image_url,
                   EXISTS (SELECT 1 FROM saved_places s WHERE s.user_id = :viewerId AND s.place_id = p.id) AS saved_by_me
              FROM collection_places cp
              JOIN places p ON p.id = cp.place_id
             WHERE cp.collection_id = :collectionId
               AND %s
             ORDER BY cp.sort_order, cp.id
            """.formatted(PLACE_VISIBLE);

    /** 장소 공개 id → 이 컬렉션의 구성 행 id. 지우기는 CollectionPlacePersistenceAdapter가 내부 id로만 합니다 */
    private static final String SELECT_ITEM_IDS = """
            SELECT cp.id
              FROM collection_places cp
              JOIN places p ON p.id = cp.place_id
             WHERE cp.collection_id = :collectionId
               AND p.public_id IN (:placePublicIds)
            """;

    /**
     * 담을 장소: 소유자의 저장 장소이고 삭제되지 않은 장소 (saved_places · places 읽기만, 6.1).
     * 잠그지 않습니다. 저장 장소 잠금은 서비스가 savedplace in-port({@code lockMineForShare})로 따로 겁니다(#348).
     */
    private static final String SELECT_SAVED_PLACES = """
            SELECT p.public_id, s.id AS saved_place_id, p.id AS place_id
              FROM saved_places s
              JOIN places p ON p.id = s.place_id
             WHERE s.user_id = :ownerId
               AND p.public_id IN (:placePublicIds)
               AND p.deleted_at IS NULL
            """;

    /** 순서 바꾸기용: 이 컬렉션의 구성 행 전부 (장소 상태로 거르지 않음) */
    private static final String SELECT_ITEM_ORDER = """
            SELECT cp.id, p.public_id
              FROM collection_places cp
              JOIN places p ON p.id = cp.place_id
             WHERE cp.collection_id = :collectionId
             ORDER BY cp.sort_order, cp.id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public CollectionQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<CollectionSummary> findByOwner(long ownerId, Set<Visibility> visibilities, long viewerId) {
        MapSqlParameterSource params = viewer(viewerId)
                .addValue("ownerId", ownerId)
                .addValue("visibilities", visibilities.stream().map(Visibility::name).toList());
        return jdbc.query(SELECT_BY_OWNER, params, (rs, rowNum) -> toSummary(rs));
    }

    @Override
    public Optional<CollectionDetailSource> findDetail(UUID publicId, Long viewerId) {
        MapSqlParameterSource params = viewer(viewerId).addValue("publicId", publicId);
        return jdbc.query(SELECT_DETAIL, params, (rs, rowNum) -> new CollectionDetailSource(
                rs.getLong("id"),
                rs.getBoolean("hidden"),
                new UserSummary(
                        rs.getLong("owner_id"),
                        rs.getObject("owner_public_id", UUID.class),
                        rs.getString("owner_username"),
                        rs.getString("owner_name"),
                        rs.getString("owner_profile_image_url")),
                toSummary(rs))).stream().findFirst();
    }

    @Override
    public List<CollectionPlaceItem> findPlaces(long collectionId, Long viewerId) {
        MapSqlParameterSource params = viewer(viewerId).addValue("collectionId", collectionId);
        return jdbc.query(SELECT_PLACES, params, (rs, rowNum) -> new CollectionPlaceItem(
                rs.getObject("public_id", UUID.class),
                rs.getString("name"),
                rs.getString("address"),
                rs.getString("region"),
                rs.getDouble("lat"),
                rs.getDouble("lng"),
                rs.getString("category"),
                "CUSTOM".equals(rs.getString("source_type")),
                Visibility.valueOf(rs.getString("visibility")),
                rs.getString("description"),
                rs.getString("image_url"),
                rs.getBoolean("saved_by_me")));
    }

    @Override
    public List<Long> findItemIds(long collectionId, Set<UUID> placePublicIds) {
        if (placePublicIds.isEmpty()) {
            return List.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("collectionId", collectionId)
                .addValue("placePublicIds", placePublicIds);
        return jdbc.queryForList(SELECT_ITEM_IDS, params, Long.class);
    }

    @Override
    public List<CollectionPlaceSource> findSavedPlaces(long ownerId, Set<UUID> placePublicIds) {
        if (placePublicIds.isEmpty()) {
            return List.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("ownerId", ownerId)
                .addValue("placePublicIds", placePublicIds);
        return jdbc.query(SELECT_SAVED_PLACES, params, (rs, rowNum) -> new CollectionPlaceSource(
                rs.getObject("public_id", UUID.class),
                rs.getLong("saved_place_id"),
                rs.getLong("place_id")));
    }

    @Override
    public List<CollectionPlaceOrder.Entry> findItemOrder(long collectionId) {
        return jdbc.query(SELECT_ITEM_ORDER, new MapSqlParameterSource("collectionId", collectionId),
                (rs, rowNum) -> new CollectionPlaceOrder.Entry(rs.getLong("id"), rs.getObject("public_id", UUID.class)));
    }

    /** 비로그인(null)이어도 SQL에서 타입을 알 수 있게 BIGINT로 넘김 (null과의 비교는 거짓이라 공개 장소만 남음) */
    private static MapSqlParameterSource viewer(Long viewerId) {
        return new MapSqlParameterSource().addValue("viewerId", viewerId, Types.BIGINT);
    }

    private static CollectionSummary toSummary(ResultSet rs) throws SQLException {
        return new CollectionSummary(
                rs.getObject("public_id", UUID.class),
                rs.getString("title"),
                rs.getString("description"),
                rs.getString("cover_image_url"),
                Visibility.valueOf(rs.getString("visibility")),
                rs.getString("pin_color"),
                rs.getInt("place_count"),
                rs.getObject("price", Integer.class),
                rs.getBoolean("is_listed"),
                rs.getString("pin_icon"),
                CollectionSaleStatus.valueOf(rs.getString("sale_status")));
    }
}
