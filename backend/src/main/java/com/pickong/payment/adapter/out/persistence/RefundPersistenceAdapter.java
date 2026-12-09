package com.pickong.payment.adapter.out.persistence;

import com.pickong.payment.adapter.out.persistence.entity.RefundJpaEntity;
import com.pickong.payment.adapter.out.persistence.repository.RefundJpaRepository;
import com.pickong.payment.application.port.out.RefundPersistencePort;
import com.pickong.payment.domain.model.Refund;
import com.pickong.payment.domain.vo.RefundStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class RefundPersistenceAdapter implements RefundPersistencePort {
    private final RefundJpaRepository refunds;

    @PersistenceContext
    private EntityManager entityManager;

    public RefundPersistenceAdapter(RefundJpaRepository refunds) {
        this.refunds = refunds;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Refund> findByPaymentId(long paymentId) {
        return refunds.findByPaymentId(paymentId).map(this::refresh);
    }

    @Override
    public boolean insertRequested(Refund refund) {
        return refunds.insertRequested(refund.getPaymentId(), refund.getRequestedBy(), refund.getReason(),
                refund.getDetail(), refund.getCreatedAt()) == 1;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Refund> findByPaymentIdForUpdate(long paymentId) {
        return refunds.findByPaymentIdForUpdate(paymentId).map(this::refresh);
    }

    @Override
    public long countByStatuses(List<RefundStatus> statuses) {
        return refunds.countByStatusIn(statuses);
    }

    @Override
    public List<Refund> findByStatuses(List<RefundStatus> statuses) {
        return refunds.findByStatusInOrderByCreatedAtDescIdDesc(statuses).stream()
                .map(RefundJpaEntity::toDomain).toList();
    }

    @Override
    public List<Long> findRecoveryPaymentIds(OffsetDateTime before, int limit) {
        return refunds.findRecoveryPaymentIds(before, PageRequest.of(0, limit));
    }

    @Override
    public void update(Refund refund) {
        RefundJpaEntity entity = refunds.findById(refund.getId()).orElseThrow();
        entity.apply(refund);
        refunds.flush();
    }

    private Refund refresh(RefundJpaEntity entity) {
        // 같은 요청의 앞선 트랜잭션에서 읽은 상태가 남아 있어도 현재 DB 상태를 사용합니다.
        entityManager.refresh(entity);
        return entity.toDomain();
    }
}
