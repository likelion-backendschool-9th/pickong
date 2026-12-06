package com.pickong.payment.application.dto;

import com.pickong.collection.application.dto.RefundCollectionSummary;
import com.pickong.payment.domain.model.Refund;
import java.time.OffsetDateTime;

public record AdminRefund(long purchaseId, RefundCollectionSummary collection, String ownerNickname,
        Buyer buyer, int amount, OffsetDateTime purchasedAt, OffsetDateTime viewedAt, Long settlementId,
        OffsetDateTime refundDeadline, String paymentMethod, boolean purchaseRefunded, String blockedReason, Refund refund) {
    public record Buyer(String username, String nickname) {
    }
}
