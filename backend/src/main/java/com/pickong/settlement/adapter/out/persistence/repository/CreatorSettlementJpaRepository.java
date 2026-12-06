package com.pickong.settlement.adapter.out.persistence.repository;

import com.pickong.settlement.adapter.out.persistence.entity.CreatorSettlementJpaEntity;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CreatorSettlementJpaRepository extends JpaRepository<CreatorSettlementJpaEntity, Long> {
    Optional<CreatorSettlementJpaEntity> findByCreatorIdAndPeriodYearAndPeriodMonth(long creatorId, int year, int month);

    Optional<CreatorSettlementJpaEntity> findFirstByCreatorIdOrderByPeriodYearDescPeriodMonthDesc(long creatorId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM CreatorSettlementJpaEntity s WHERE s.id = :id")
    Optional<CreatorSettlementJpaEntity> lock(long id);

    @Modifying
    @Query(value = """
            INSERT INTO creator_settlements (creator_id, period_year, period_month, total_sales, total_fee, net_amount,
                status, created_at, updated_at)
            VALUES (:sellerId, :year, :month, :sales, :fee, :netAmount, 'PENDING', :now, :now)
            ON CONFLICT ON CONSTRAINT ux_creator_settlements_month DO NOTHING
            """, nativeQuery = true)
    int insert(long sellerId, int year, int month, long sales, long fee, long netAmount, OffsetDateTime now);

    @Modifying
    @Query(value = """
            INSERT INTO settlement_cancellation_adjustments (purchase_id, settlement_id, disposition, recorded_at)
            SELECT id, settlement_id, :disposition, :now FROM collection_purchases
            WHERE id = :purchaseId AND settlement_id = :settlementId AND status = 'REFUNDED'
            ON CONFLICT (purchase_id) DO NOTHING
            """, nativeQuery = true)
    int recordCancellation(long purchaseId, long settlementId, String disposition, OffsetDateTime now);
}
