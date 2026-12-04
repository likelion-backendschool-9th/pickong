package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.GrantPurchaseCommand;
import com.pickong.collection.domain.model.CollectionPurchase;

public interface PurchaseGrantUseCase {
    CollectionPurchase grant(GrantPurchaseCommand command);

    CollectionPurchase refundByPayment(long paymentId);
}
