package com.pickong.creator.adapter.out.persistence.repository;

import com.pickong.creator.adapter.out.persistence.entity.CreatorJpaEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreatorJpaRepository extends JpaRepository<CreatorJpaEntity, Long> {
    boolean existsByUserId(long userId);

    Optional<CreatorJpaEntity> findByUserId(long userId);

    Optional<CreatorJpaEntity> findByApprovedApplicationId(long applicationId);
}
