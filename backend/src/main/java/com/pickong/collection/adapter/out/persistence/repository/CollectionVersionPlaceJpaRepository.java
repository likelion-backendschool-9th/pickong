package com.pickong.collection.adapter.out.persistence.repository;

import com.pickong.collection.adapter.out.persistence.entity.CollectionVersionPlaceJpaEntity;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface CollectionVersionPlaceJpaRepository extends Repository<CollectionVersionPlaceJpaEntity, Long> {
    List<CollectionVersionPlaceJpaEntity> findByVersionIdOrderByPositionAsc(long versionId);
    List<CollectionVersionPlaceJpaEntity> saveAllAndFlush(Iterable<CollectionVersionPlaceJpaEntity> places);
}
