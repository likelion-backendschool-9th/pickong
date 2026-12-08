package com.pickong.collection.adapter.out.persistence;

import com.pickong.collection.adapter.out.persistence.entity.CollectionPurchaseJpaEntity;
import com.pickong.collection.adapter.out.persistence.repository.CollectionPurchaseJpaRepository;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.vo.PurchaseStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PurchasePersistenceAdapter implements PurchasePersistencePort {
    private final CollectionPurchaseJpaRepository purchases;
    @PersistenceContext
    private EntityManager entityManager;

    public PurchasePersistenceAdapter(CollectionPurchaseJpaRepository purchases) {
        this.purchases = purchases;
    }

    @Override
    public List<CollectionPurchase> lockUnsettledSales(long sellerId, OffsetDateTime purchasedBefore) {
        return purchases.lockUnsettledSales(sellerId, purchasedBefore).stream().map(this::refreshLockedPurchase).toList();
    }

    @Override
    public List<Long> candidateSellers(OffsetDateTime cutoff, long after, int limit) {
        return purchases.candidateSellers(cutoff, after, limit);
    }

    @Override
    public int linkSettlement(long settlementId, List<Long> purchaseIds) {
        return purchases.linkSettlement(settlementId, purchaseIds);
    }

    @Override
    public Optional<CollectionPurchase> findById(long purchaseId) {
        return purchases.findById(purchaseId).map(CollectionPurchaseJpaEntity::toDomain);
    }

    @Override
    public Optional<CollectionPurchase> findByPaymentId(long paymentId) {
        return purchases.findByPaymentId(paymentId).map(CollectionPurchaseJpaEntity::toDomain);
    }

    @Override
    public Optional<CollectionPurchase> findByPaymentIdForUpdate(long paymentId) {
        return purchases.findByPaymentIdForUpdate(paymentId).map(this::refreshLockedPurchase);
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
    public Optional<CollectionPurchase> findActiveForUpdate(long userId, long collectionId) {
        return purchases.findActiveForUpdate(userId, collectionId).map(this::refreshLockedPurchase);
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
    public Optional<CollectionPurchase> findOwnedForUpdate(long userId, long purchaseId) {
        return purchases.findOwnedForUpdate(purchaseId, userId).map(this::refreshLockedPurchase);
    }

    @Override
    public List<CollectionPurchase> listOwned(long userId) {
        return purchases.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(CollectionPurchaseJpaEntity::toDomain).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordFirstView(CollectionPurchase viewedPurchase) {
        CollectionPurchaseJpaEntity entity = purchases.findById(viewedPurchase.getId())
                .orElseThrow(() -> new IllegalStateException("열람할 구매가 없습니다."));
        entity.recordFirstView(viewedPurchase.getFirstViewedAt());
        purchases.flush();
    }

    private CollectionPurchase refreshLockedPurchase(CollectionPurchaseJpaEntity entity) {
        // 앞서 조회한 엔티티가 있어도 행 잠금을 얻은 시점의 상태와 열람 시각을 사용합니다.
        entityManager.refresh(entity);
        return entity.toDomain();
    }
}
