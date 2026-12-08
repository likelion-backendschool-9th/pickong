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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT p FROM CollectionPurchaseJpaEntity p
            WHERE p.userId = :userId AND p.collectionId = :collectionId AND p.status = 'ACTIVE'
            """)
    Optional<CollectionPurchaseJpaEntity> findActiveForUpdate(@Param("userId") long userId,
            @Param("collectionId") long collectionId);

    Optional<CollectionPurchaseJpaEntity> findByIdAndUserId(long id, long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM CollectionPurchaseJpaEntity p WHERE p.id = :id AND p.userId = :userId")
    Optional<CollectionPurchaseJpaEntity> findOwnedForUpdate(@Param("id") long id, @Param("userId") long userId);

    List<CollectionPurchaseJpaEntity> findByUserIdOrderByCreatedAtDescIdDesc(long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT p FROM CollectionPurchaseJpaEntity p
            WHERE p.sellerId = :sellerId AND p.status = 'ACTIVE' AND p.settlementId IS NULL
                AND p.createdAt <= :purchasedBefore
            ORDER BY p.id
            """)
    List<CollectionPurchaseJpaEntity> lockUnsettledSales(@Param("sellerId") long sellerId,
            @Param("purchasedBefore") OffsetDateTime purchasedBefore);

    @Query(value = """
            SELECT DISTINCT seller_id FROM collection_purchases
             WHERE seller_id > :after AND status = 'ACTIVE' AND settlement_id IS NULL AND created_at <= :cutoff
             ORDER BY seller_id LIMIT :limit
            """, nativeQuery = true)
    List<Long> candidateSellers(OffsetDateTime cutoff, long after, int limit);

    @Modifying
    @Query("""
            UPDATE CollectionPurchaseJpaEntity p SET p.settlementId = :settlementId
            WHERE p.id IN :purchaseIds AND p.settlementId IS NULL AND p.status = 'ACTIVE'
            """)
    int linkSettlement(@Param("settlementId") long settlementId, @Param("purchaseIds") List<Long> purchaseIds);
}
