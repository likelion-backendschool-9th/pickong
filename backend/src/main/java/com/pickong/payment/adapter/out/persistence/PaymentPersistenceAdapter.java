package com.pickong.payment.adapter.out.persistence;

import com.pickong.payment.adapter.out.persistence.entity.PaymentJpaEntity;
import com.pickong.payment.adapter.out.persistence.repository.PaymentJpaRepository;
import com.pickong.payment.application.port.out.PaymentPersistencePort;
import com.pickong.payment.domain.model.Payment;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PaymentPersistenceAdapter implements PaymentPersistencePort {
    private final PaymentJpaRepository payments;

    public PaymentPersistenceAdapter(PaymentJpaRepository payments) {
        this.payments = payments;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Payment insert(Payment payment) {
        if (payment.getId() != null) {
            throw new IllegalArgumentException("신규 결제만 추가할 수 있습니다.");
        }
        return payments.saveAndFlush(PaymentJpaEntity.from(payment)).toDomain();
    }

    @Override
    public Optional<Payment> findById(long id) {
        return payments.findById(id).map(PaymentJpaEntity::toDomain);
    }

    @Override
    public Optional<Payment> findByIdForUpdate(long id) {
        return payments.findByIdForUpdate(id).map(PaymentJpaEntity::toDomain);
    }

    @Override
    public Optional<Payment> findByOrderId(String orderId) {
        return payments.findByOrderId(orderId).map(PaymentJpaEntity::toDomain);
    }

    @Override
    public Optional<Payment> findByOrderIdForUpdate(String orderId) {
        return payments.findByOrderIdForUpdate(orderId).map(PaymentJpaEntity::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Payment update(Payment payment) {
        PaymentJpaEntity entity = payments.findById(payment.getId())
                .orElseThrow(() -> new IllegalStateException("수정할 결제가 없습니다."));
        entity.apply(payment);
        return payments.saveAndFlush(entity).toDomain();
    }

    @Override
    public List<Payment> listOwned(long userId) {
        return payments.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream().map(PaymentJpaEntity::toDomain).toList();
    }

    @Override
    public List<String> findApprovingOrderIds(OffsetDateTime updatedBefore, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return payments.findApprovingOrderIds(updatedBefore, PageRequest.of(0, limit));
    }
}
