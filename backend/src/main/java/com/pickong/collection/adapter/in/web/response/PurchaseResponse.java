package com.pickong.collection.adapter.in.web.response;

import com.pickong.collection.application.dto.PurchaseHistoryItem;
import com.pickong.collection.domain.vo.PurchaseStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record PurchaseResponse(long id, UUID collectionId, int amount, BigDecimal feeRate, int feeAmount,
        PurchaseStatus status, OffsetDateTime firstViewedAt, OffsetDateTime purchasedAt) {
    public static PurchaseResponse from(PurchaseHistoryItem purchase) {
        return new PurchaseResponse(purchase.id(), purchase.collectionPublicId(), purchase.amount(),
                purchase.feeRate(), purchase.feeAmount(), purchase.status(), purchase.firstViewedAt(),
                purchase.purchasedAt());
    }
}
