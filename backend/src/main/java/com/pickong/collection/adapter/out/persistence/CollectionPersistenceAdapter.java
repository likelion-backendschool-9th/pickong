package com.pickong.collection.adapter.out.persistence;

import com.pickong.collection.adapter.out.persistence.entity.CollectionJpaEntity;
import com.pickong.collection.adapter.out.persistence.repository.CollectionJpaRepository;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.domain.model.Collection;
import com.pickong.collection.domain.policy.CollectionOrder;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** collections 쓰기 (JPA). */
@Component
public class CollectionPersistenceAdapter implements CollectionPersistencePort {

    /** 순서 바꾸기 전 잠금: 다른 여러 행 잠금과 같이 id 순서로 겁니다 */
    private static final String SELECT_ORDER_FOR_UPDATE = """
            SELECT id, public_id, sort_order
              FROM collections
             WHERE owner_id = :ownerId AND deleted_at IS NULL
             ORDER BY id
               FOR UPDATE
            """;

    /**
     * sort_order는 JPA가 쓰지 않는 컬럼이라(CollectionJpaEntity) 이 SQL로만 바꿉니다. 순서는 내용이 아니라 updated_at은 두고,
     * 소유자 조건을 함께 걸어 남의 컬렉션 번호를 바꾸지 않습니다.
     */
    private static final String UPDATE_SORT_ORDER =
            "UPDATE collections SET sort_order = :sortOrder WHERE id = :id AND owner_id = :ownerId";

    private final CollectionJpaRepository repository;
    private final NamedParameterJdbcTemplate jdbc;

    public CollectionPersistenceAdapter(CollectionJpaRepository repository, NamedParameterJdbcTemplate jdbc) {
        this.repository = repository;
        this.jdbc = jdbc;
    }

    @Override
    public List<CollectionOrder.Entry> findOrderForUpdate(long ownerId) {
        record Row(CollectionOrder.Entry entry, int sortOrder) {
        }
        return jdbc.query(SELECT_ORDER_FOR_UPDATE, new MapSqlParameterSource("ownerId", ownerId),
                        (rs, n) -> new Row(new CollectionOrder.Entry(rs.getLong("id"), rs.getObject("public_id", UUID.class)),
                                rs.getInt("sort_order")))
                .stream()
                .sorted(Comparator.comparingInt(Row::sortOrder).thenComparingLong(row -> row.entry().id()))
                .map(Row::entry)
                .toList();
    }

    @Override
    public void updateOrder(long ownerId, List<Long> collectionIds) {
        MapSqlParameterSource[] rows = new MapSqlParameterSource[collectionIds.size()];
        for (int i = 0; i < collectionIds.size(); i++) {
            rows[i] = new MapSqlParameterSource()
                    .addValue("ownerId", ownerId)
                    .addValue("id", collectionIds.get(i))
                    .addValue("sortOrder", i);
        }
        jdbc.batchUpdate(UPDATE_SORT_ORDER, rows);
    }

    @Override
    public Collection save(Collection collection) {
        return repository.save(CollectionJpaEntity.from(collection)).toDomain();
    }

    @Override
    public Optional<Collection> findActiveForUpdate(UUID publicId) {
        return repository.findActiveForUpdate(publicId).map(CollectionJpaEntity::toDomain);
    }

    @Override
    public List<Collection> findAllActiveByOwnerForUpdate(long ownerId) {
        return repository.findAllActiveByOwnerForUpdate(ownerId).stream().map(CollectionJpaEntity::toDomain).toList();
    }

    @Override
    public Optional<Collection> findActiveById(long id) {
        return repository.findActiveById(id).map(CollectionJpaEntity::toDomain);
    }

    @Override
    public Optional<UUID> findPublicIdById(long id) {
        return repository.findPublicIdById(id);
    }

    @Override
    public boolean isHiddenById(long id) {
        return repository.isHiddenById(id);
    }

    @Override
    public Optional<Collection> findActiveByIdForUpdate(long id) {
        return repository.findActiveByIdForUpdate(id).map(CollectionJpaEntity::toDomain);
    }

    /**
     * 같은 트랜잭션에서 잠가 둔 엔티티(영속성 컨텍스트에 있음)에 바꿀 수 있는 값만 옮기고 바로 반영합니다.
     * 반영(flush) 뒤 응답용 조회 SQL이 바뀐 값을 읽습니다.
     */
    @Override
    public void update(Collection collection) {
        CollectionJpaEntity entity = repository.findById(collection.getId())
                .orElseThrow(() -> new IllegalStateException("잠가 둔 컬렉션이 없습니다: " + collection.getId()));
        entity.apply(collection);
        repository.flush();
    }
}
