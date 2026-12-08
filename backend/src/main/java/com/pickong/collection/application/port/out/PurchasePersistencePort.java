package com.pickong.collection.application.port.out;

import com.pickong.collection.domain.model.CollectionPurchase;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface PurchasePersistencePort {
    Optional<CollectionPurchase> findById(long purchaseId);

    List<CollectionPurchase> lockUnsettledSales(long sellerId, OffsetDateTime purchasedBefore);

    List<Long> candidateSellers(OffsetDateTime cutoff, long after, int limit);

    int linkSettlement(long settlementId, List<Long> purchaseIds);

    Optional<CollectionPurchase> findByPaymentId(long paymentId);

    Optional<CollectionPurchase> findByPaymentIdForUpdate(long paymentId);

    boolean existsActive(long userId, long collectionId);

    /** 이 사용자의 해당 컬렉션 ACTIVE 구매 ID. 없거나 환불된 기록만 있으면 비어 있습니다. */
    Optional<Long> findActivePurchaseId(long userId, long collectionId);

    /** 별점과 환불이 같은 구매 행을 잠그도록 ACTIVE 구매를 행 잠금으로 읽습니다. */
    Optional<CollectionPurchase> findActiveForUpdate(long userId, long collectionId);

    CollectionPurchase insert(CollectionPurchase purchase);

    CollectionPurchase refund(CollectionPurchase purchase, OffsetDateTime refundedAt);

    Optional<CollectionPurchase> findOwned(long userId, long purchaseId);

    /** 같은 구매 행을 잠그는 권한 회수와 최초 열람을 직렬화합니다. */
    Optional<CollectionPurchase> findOwnedForUpdate(long userId, long purchaseId);

    List<CollectionPurchase> listOwned(long userId);

    /** 첫 열람 시각이 비어 있을 때만 기록합니다. 기록했으면 true. */
    /** 호출자가 구매 행을 잠근 트랜잭션에서 최초 열람 시각을 저장합니다. */
    void recordFirstView(CollectionPurchase viewedPurchase);
}
