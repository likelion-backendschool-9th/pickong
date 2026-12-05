package com.pickong.collection.application.port.out;

import com.pickong.collection.domain.model.CollectionPurchase;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface PurchasePersistencePort {
    Optional<CollectionPurchase> findByPaymentId(long paymentId);

    Optional<CollectionPurchase> findByPaymentIdForUpdate(long paymentId);

    boolean existsActive(long userId, long collectionId);

    /** 이 사용자의 해당 컬렉션 ACTIVE 구매 ID. 없거나 환불된 기록만 있으면 비어 있습니다. */
    Optional<Long> findActivePurchaseId(long userId, long collectionId);

    CollectionPurchase insert(CollectionPurchase purchase);

    CollectionPurchase refund(CollectionPurchase purchase, OffsetDateTime refundedAt);

    Optional<CollectionPurchase> findOwned(long userId, long purchaseId);

    List<CollectionPurchase> listOwned(long userId);

    /** 첫 열람 시각이 비어 있을 때만 기록합니다. 기록했으면 true. */
    boolean markFirstViewedIfAbsent(long purchaseId, long userId, OffsetDateTime viewedAt);
}
