package com.pickong.collection.adapter.out.persistence.repository;

import com.pickong.collection.adapter.out.persistence.entity.CollectionVersionJpaEntity;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface CollectionVersionJpaRepository extends Repository<CollectionVersionJpaEntity, Long> {
    Optional<CollectionVersionJpaEntity> findFirstByCollectionIdOrderByVersionNoDesc(long collectionId);

    Optional<CollectionVersionJpaEntity> findById(long id);
    CollectionVersionJpaEntity saveAndFlush(CollectionVersionJpaEntity version);
}
