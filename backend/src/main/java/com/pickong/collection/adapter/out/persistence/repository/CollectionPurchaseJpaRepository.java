package com.pickong.collection.adapter.out.persistence.repository;

import com.pickong.collection.adapter.out.persistence.entity.CollectionPurchaseJpaEntity;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CollectionPurchaseJpaRepository extends JpaRepository<CollectionPurchaseJpaEntity, Long> {
    Optional<CollectionPurchaseJpaEntity> findByPaymentId(long paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM CollectionPurchaseJpaEntity p WHERE p.paymentId = :paymentId")
    Optional<CollectionPurchaseJpaEntity> findByPaymentIdForUpdate(@Param("paymentId") long paymentId);

    boolean existsByUserIdAndCollectionIdAndStatus(long userId, long collectionId, String status);

    @Query("""
            SELECT p.id FROM CollectionPurchaseJpaEntity p
            WHERE p.userId = :userId AND p.collectionId = :collectionId AND p.status = 'ACTIVE'
            """)
    Optional<Long> findActiveId(@Param("userId") long userId, @Param("collectionId") long collectionId);

    Optional<CollectionPurchaseJpaEntity> findByIdAndUserId(long id, long userId);

    List<CollectionPurchaseJpaEntity> findByUserIdOrderByCreatedAtDescIdDesc(long userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE CollectionPurchaseJpaEntity p
               SET p.firstViewedAt = :viewedAt, p.updatedAt = :viewedAt
             WHERE p.id = :id AND p.userId = :userId AND p.status = 'ACTIVE' AND p.firstViewedAt IS NULL
            """)
    int markFirstViewedIfAbsent(@Param("id") long id, @Param("userId") long userId,
            @Param("viewedAt") OffsetDateTime viewedAt);
}
