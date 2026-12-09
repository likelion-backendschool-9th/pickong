package com.pickong.payment.adapter.out.persistence.repository;

import com.pickong.payment.adapter.out.persistence.entity.RefundJpaEntity;
import com.pickong.payment.domain.vo.RefundStatus;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefundJpaRepository extends JpaRepository<RefundJpaEntity, Long> {
    Optional<RefundJpaEntity> findByPaymentId(long paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RefundJpaEntity r WHERE r.paymentId = :paymentId")
    Optional<RefundJpaEntity> findByPaymentIdForUpdate(@Param("paymentId") long paymentId);

    long countByStatusIn(List<RefundStatus> statuses);

    List<RefundJpaEntity> findByStatusInOrderByCreatedAtDescIdDesc(List<RefundStatus> statuses);

    @Query(value = """
            SELECT payment_id FROM refunds
            WHERE status IN ('PROCESSING', 'CANCEL_UNKNOWN') AND updated_at <= :before
            ORDER BY updated_at, id
            """, nativeQuery = true)
    List<Long> findRecoveryPaymentIds(@Param("before") OffsetDateTime before, Pageable page);

    @Modifying
    @Query(value = """
            INSERT INTO refunds (payment_id, requested_by, reason, detail, status, created_at, updated_at)
            VALUES (:paymentId, :buyerId, :reason, :detail, 'REQUESTED', :requestedAt, :requestedAt)
            ON CONFLICT ON CONSTRAINT ux_refunds_payment DO NOTHING
            """, nativeQuery = true)
    int insertRequested(@Param("paymentId") long paymentId, @Param("buyerId") long buyerId,
            @Param("reason") String reason, @Param("detail") String detail,
            @Param("requestedAt") OffsetDateTime requestedAt);
}
