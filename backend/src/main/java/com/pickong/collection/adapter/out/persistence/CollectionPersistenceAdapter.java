package com.pickong.collection.adapter.out.persistence;

import com.pickong.collection.adapter.out.persistence.entity.CollectionJpaEntity;
import com.pickong.collection.adapter.out.persistence.repository.CollectionJpaRepository;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.domain.model.Collection;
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
}
