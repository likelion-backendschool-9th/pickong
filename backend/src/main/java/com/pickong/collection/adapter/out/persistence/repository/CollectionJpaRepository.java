package com.pickong.collection.adapter.out.persistence.repository;

import com.pickong.collection.adapter.out.persistence.entity.CollectionJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CollectionJpaRepository extends JpaRepository<CollectionJpaEntity, Long> {
}
