package com.pickong.collection.adapter.out.persistence;

import com.pickong.collection.adapter.out.persistence.entity.CollectionJpaEntity;
import com.pickong.collection.adapter.out.persistence.repository.CollectionJpaRepository;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.domain.model.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** collections 쓰기 (JPA). */
@Component
public class CollectionPersistenceAdapter implements CollectionPersistencePort {

    private final CollectionJpaRepository repository;

    public CollectionPersistenceAdapter(CollectionJpaRepository repository) {
        this.repository = repository;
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
