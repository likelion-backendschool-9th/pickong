package com.pickong.collection.adapter.out.persistence;

import com.pickong.collection.adapter.out.persistence.entity.CollectionPurchaseJpaEntity;
import com.pickong.collection.adapter.out.persistence.repository.CollectionPurchaseJpaRepository;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.vo.PurchaseStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PurchasePersistenceAdapter implements PurchasePersistencePort {
    private final CollectionPurchaseJpaRepository purchases;

    public PurchasePersistenceAdapter(CollectionPurchaseJpaRepository purchases) {
        this.purchases = purchases;
    }

    @Override
    public Optional<CollectionPurchase> findByPaymentId(long paymentId) {
        return purchases.findByPaymentId(paymentId).map(CollectionPurchaseJpaEntity::toDomain);
    }

    @Override
    public Optional<CollectionPurchase> findByPaymentIdForUpdate(long paymentId) {
        return purchases.findByPaymentIdForUpdate(paymentId).map(CollectionPurchaseJpaEntity::toDomain);
    }

    @Override
    public boolean existsActive(long userId, long collectionId) {
        return purchases.existsByUserIdAndCollectionIdAndStatus(userId, collectionId, PurchaseStatus.ACTIVE.name());
    }

    @Override
    public Optional<Long> findActivePurchaseId(long userId, long collectionId) {
        return purchases.findActiveId(userId, collectionId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public CollectionPurchase insert(CollectionPurchase purchase) {
        if (purchase.getId() != null) {
            throw new IllegalArgumentException("신규 구매만 추가할 수 있습니다.");
        }
        return purchases.saveAndFlush(CollectionPurchaseJpaEntity.from(purchase)).toDomain();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public CollectionPurchase refund(CollectionPurchase purchase, OffsetDateTime refundedAt) {
        CollectionPurchaseJpaEntity entity = purchases.findById(purchase.getId())
                .orElseThrow(() -> new IllegalStateException("환불할 구매가 없습니다."));
        if (!PurchaseStatus.REFUNDED.name().equals(entity.toDomain().getStatus().name())) {
            entity.refund(refundedAt);
            purchases.saveAndFlush(entity);
        }
        return purchases.findById(purchase.getId()).orElseThrow().toDomain();
    }

    @Override
    public Optional<CollectionPurchase> findOwned(long userId, long purchaseId) {
        return purchases.findByIdAndUserId(purchaseId, userId).map(CollectionPurchaseJpaEntity::toDomain);
    }

    @Override
    public List<CollectionPurchase> listOwned(long userId) {
        return purchases.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(CollectionPurchaseJpaEntity::toDomain).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean markFirstViewedIfAbsent(long purchaseId, long userId, OffsetDateTime viewedAt) {
        return purchases.markFirstViewedIfAbsent(purchaseId, userId, viewedAt) == 1;
    }
}
