package com.pickong.collection.application.dto;

import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.payment.domain.model.Refund;
import java.time.OffsetDateTime;

public record PurchaseRefund(CollectionPurchase purchase, OffsetDateTime refundDeadline, boolean refundable,
        Refund refund) {
}
