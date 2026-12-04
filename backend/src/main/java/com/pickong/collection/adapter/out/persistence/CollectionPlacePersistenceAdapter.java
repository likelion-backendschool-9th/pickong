package com.pickong.collection.adapter.out.persistence;

import com.pickong.collection.application.dto.CollectionPlaceSource;
import com.pickong.collection.application.port.out.CollectionPlaceCommandPort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.common.error.BusinessException;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * collection_places · collections 쓰기. 담기 · 지우기와 함께 place_count를 실제로 넣고 지운 행 수만큼 바꿔,
 * 구성 행 수와 place_count가 어긋나지 않게 합니다.
 */
@Component
public class CollectionPlacePersistenceAdapter implements CollectionPlaceCommandPort {

    private static final String DELETE_BY_SAVED_PLACES = """
            WITH removed AS (
                DELETE FROM collection_places
                 WHERE saved_place_id IN (:savedPlaceIds)
             RETURNING collection_id
            )
            UPDATE collections c
               SET place_count = GREATEST(c.place_count - r.removed_count, 0),
                   updated_at = now()
              FROM (SELECT collection_id, count(*) AS removed_count FROM removed GROUP BY collection_id) r
             WHERE c.id = r.collection_id
            """;

    /** 이 컬렉션의 행만 지움 (collection_id 조건). 지운 행이 없으면 place_count는 그대로 */
    private static final String DELETE_ITEMS = """
            WITH removed AS (
                DELETE FROM collection_places
                 WHERE collection_id = :collectionId
                   AND id IN (:itemIds)
             RETURNING id
            )
            UPDATE collections c
               SET place_count = GREATEST(c.place_count - r.removed_count, 0),
                   updated_at = now()
              FROM (SELECT count(*) AS removed_count FROM removed) r
             WHERE c.id = :collectionId
               AND r.removed_count > 0
            """;

    private static final String SELECT_EXISTING = """
            SELECT saved_place_id FROM collection_places
             WHERE collection_id = :collectionId
               AND saved_place_id IN (:savedPlaceIds)
            """;

    private static final String SELECT_LAST_SORT_ORDER =
            "SELECT COALESCE(MAX(sort_order), -1) FROM collection_places WHERE collection_id = :collectionId";

    private static final String INSERT_ITEM = """
            INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order)
            VALUES (:collectionId, :savedPlaceId, :placeId, :sortOrder)
            """;

    private static final String INCREASE_PLACE_COUNT = """
            UPDATE collections
               SET place_count = place_count + :added,
                   updated_at = now()
             WHERE id = :collectionId
            """;

    private static final String UPDATE_SORT_ORDER = """
            UPDATE collection_places SET sort_order = :sortOrder
             WHERE id = :itemId
               AND collection_id = :collectionId
            """;

    private static final String TOUCH_COLLECTION = "UPDATE collections SET updated_at = now() WHERE id = :collectionId";

    private final NamedParameterJdbcTemplate jdbc;

    public CollectionPlacePersistenceAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int lockPublicPlacesForSale(long collectionId) {
        try {
            return jdbc.queryForObject("SELECT collection_lock_public_places(:id)",
                    new MapSqlParameterSource("id", collectionId), Integer.class);
        } catch (DataAccessException error) {
            if (error.getMostSpecificCause() instanceof SQLException sql && "55P03".equals(sql.getSQLState())) {
                throw new BusinessException(CollectionErrorCode.COLLECTION_SALE_CONFLICT);
            }
            throw error;
        }
    }

    @Override
    public void deleteBySavedPlaceIds(Collection<Long> savedPlaceIds) {
        if (savedPlaceIds.isEmpty()) {
            return;
        }
        var params = new MapSqlParameterSource("savedPlaceIds", savedPlaceIds);
        List<Long> affected = jdbc.queryForList("""
                SELECT c.id FROM collections c
                 WHERE EXISTS (SELECT 1 FROM collection_places cp
                                WHERE cp.collection_id = c.id AND cp.saved_place_id IN (:savedPlaceIds))
                 ORDER BY c.id FOR UPDATE
                """, params, Long.class);
        jdbc.update(DELETE_BY_SAVED_PLACES, params);
        if (!affected.isEmpty()) {
            jdbc.update("""
                    UPDATE collections SET sale_enabled = FALSE
                     WHERE id IN (:ids) AND sale_enabled AND collection_public_place_count(id) < 3
                    """, new MapSqlParameterSource("ids", affected));
        }
    }

    /**
     * 컬렉션 행이 잠겨 있어(findActiveForUpdate) 다른 요청이 그 사이에 담지 못하므로,
     * 이미 담긴 것을 먼저 거르고 남은 것만 넣습니다. 넣은 수와 place_count 증가가 어긋나지 않습니다.
     */
    @Override
    public void addItems(long collectionId, List<CollectionPlaceSource> items) {
        if (items.isEmpty()) {
            return;
        }
        MapSqlParameterSource collection = new MapSqlParameterSource("collectionId", collectionId);
        Set<Long> existing = new HashSet<>(jdbc.queryForList(SELECT_EXISTING, new MapSqlParameterSource()
                .addValue("collectionId", collectionId)
                .addValue("savedPlaceIds", items.stream().map(CollectionPlaceSource::savedPlaceId).toList()), Long.class));
        List<CollectionPlaceSource> added = items.stream().filter(item -> !existing.contains(item.savedPlaceId())).toList();
        if (added.isEmpty()) {
            return;
        }

        int sortOrder = jdbc.queryForObject(SELECT_LAST_SORT_ORDER, collection, Integer.class);
        MapSqlParameterSource[] rows = new MapSqlParameterSource[added.size()];
        for (int i = 0; i < added.size(); i++) {
            rows[i] = new MapSqlParameterSource()
                    .addValue("collectionId", collectionId)
                    .addValue("savedPlaceId", added.get(i).savedPlaceId())
                    .addValue("placeId", added.get(i).placeId())
                    .addValue("sortOrder", ++sortOrder);
        }
        jdbc.batchUpdate(INSERT_ITEM, rows);
        jdbc.update(INCREASE_PLACE_COUNT, collection.addValue("added", added.size()));
    }

    @Override
    public void reorderItems(long collectionId, List<Long> itemIds) {
        if (itemIds.isEmpty()) {
            return;
        }
        MapSqlParameterSource[] rows = new MapSqlParameterSource[itemIds.size()];
        for (int i = 0; i < itemIds.size(); i++) {
            rows[i] = new MapSqlParameterSource()
                    .addValue("collectionId", collectionId)
                    .addValue("itemId", itemIds.get(i))
                    .addValue("sortOrder", i);
        }
        jdbc.batchUpdate(UPDATE_SORT_ORDER, rows);
        jdbc.update(TOUCH_COLLECTION, new MapSqlParameterSource("collectionId", collectionId));
    }

    @Override
    public void deleteItems(long collectionId, Collection<Long> itemIds) {
        jdbc.update(DELETE_ITEMS, new MapSqlParameterSource()
                .addValue("collectionId", collectionId)
                .addValue("itemIds", itemIds));
    }
}
