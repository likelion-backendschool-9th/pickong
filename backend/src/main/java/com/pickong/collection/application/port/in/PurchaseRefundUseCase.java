package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.PurchaseRefund;
import com.pickong.collection.application.dto.RefundCollectionSummary;
import com.pickong.collection.domain.model.CollectionPurchase;
import java.util.Optional;

public interface PurchaseRefundUseCase {
    PurchaseRefund request(long buyerId, long purchaseId, String reason, String detail);

    PurchaseRefund get(long buyerId, long purchaseId);

    PurchaseRefund describe(CollectionPurchase purchase);

    Optional<CollectionPurchase> findPurchase(long purchaseId);

    Optional<CollectionPurchase> findPurchaseByPayment(long paymentId);

    Optional<CollectionPurchase> lockPurchaseByPayment(long paymentId);

    RefundCollectionSummary collectionSummary(CollectionPurchase purchase);
}
