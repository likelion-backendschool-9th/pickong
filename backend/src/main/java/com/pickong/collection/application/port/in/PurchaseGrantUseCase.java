package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.GrantPurchaseCommand;
import com.pickong.collection.domain.model.CollectionPurchase;

public interface PurchaseGrantUseCase {
    long resolveTarget(String rawTarget);

    String presentTarget(long targetId);

    Preparation prepare(long buyerId, long collectionId);

    Long grantedReferenceId(long paymentId);

    CollectionPurchase grant(GrantPurchaseCommand command);

    CollectionPurchase refundByPayment(long paymentId);

    record Preparation(int amount, String orderName) {
    }
}
