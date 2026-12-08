package com.pickong.collection.domain.policy;

import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.vo.PurchaseStatus;
import java.time.OffsetDateTime;

public final class RefundWindowPolicy {
    public static final int WINDOW_HOURS = 168;

    private RefundWindowPolicy() {
    }

    public static OffsetDateTime deadline(CollectionPurchase purchase) {
        return purchase.getCreatedAt().plusHours(WINDOW_HOURS);
    }

    public static boolean canRequest(CollectionPurchase purchase, OffsetDateTime requestedAt) {
        return purchase.getStatus() == PurchaseStatus.ACTIVE && purchase.getFirstViewedAt() == null
                && purchase.getSettlementId() == null && requestedAt.isBefore(deadline(purchase));
    }
}
