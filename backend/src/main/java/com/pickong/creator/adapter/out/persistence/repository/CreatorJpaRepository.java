package com.pickong.creator.adapter.out.persistence.repository;

import com.pickong.creator.adapter.out.persistence.entity.CreatorJpaEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreatorJpaRepository extends JpaRepository<CreatorJpaEntity, Long> {
    boolean existsByUserId(long userId);

    Optional<CreatorJpaEntity> findByUserId(long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CreatorJpaEntity c WHERE c.userId = :userId")
    Optional<CreatorJpaEntity> findByUserIdForUpdate(@Param("userId") long userId);

    Optional<CreatorJpaEntity> findByApprovedApplicationId(long applicationId);
}
