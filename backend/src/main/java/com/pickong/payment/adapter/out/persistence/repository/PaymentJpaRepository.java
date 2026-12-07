package com.pickong.payment.adapter.out.persistence.repository;

import com.pickong.payment.adapter.out.persistence.entity.PaymentJpaEntity;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentJpaRepository extends JpaRepository<PaymentJpaEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentJpaEntity p WHERE p.id = :id")
    Optional<PaymentJpaEntity> findByIdForUpdate(@Param("id") long id);

    Optional<PaymentJpaEntity> findByOrderId(String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentJpaEntity p WHERE p.orderId = :orderId")
    Optional<PaymentJpaEntity> findByOrderIdForUpdate(@Param("orderId") String orderId);

    List<PaymentJpaEntity> findByUserIdOrderByCreatedAtDescIdDesc(long userId);

    @Query("""
            SELECT p.orderId FROM PaymentJpaEntity p
            WHERE p.status = 'APPROVING' AND p.updatedAt <= :updatedBefore
            ORDER BY p.updatedAt ASC, p.id ASC
            """)
    List<String> findApprovingOrderIds(@Param("updatedBefore") OffsetDateTime updatedBefore, Pageable pageable);
}
