package com.pickong.collection.adapter.in.web.response;

import com.pickong.collection.application.dto.PurchaseRefund;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.vo.PurchaseStatus;
import com.pickong.payment.domain.model.Refund;
import com.pickong.payment.domain.vo.RefundStatus;
import java.time.OffsetDateTime;

public record PurchaseRefundResponse(String id, int amount, OffsetDateTime purchasedAt, OffsetDateTime firstViewedAt,
        OffsetDateTime refundDeadline, boolean refundable, boolean settled, String status, RefundStatus processingStatus,
        RefundDetails refund) {
    public static PurchaseRefundResponse from(PurchaseRefund result) {
        CollectionPurchase purchase = result.purchase();
        Refund refund = result.refund();
        return new PurchaseRefundResponse(Long.toString(purchase.getId()), purchase.getAmount(), purchase.getCreatedAt(),
                purchase.getFirstViewedAt(), result.refundDeadline(), result.refundable(), purchase.getSettlementId() != null,
                displayStatus(purchase, refund), refund == null ? null : refund.getStatus(),
                refund == null ? null : RefundDetails.from(refund));
    }

    private static String displayStatus(CollectionPurchase purchase, Refund refund) {
        if (purchase.getStatus() == PurchaseStatus.REFUNDED) return "REFUNDED";
        if (refund == null) return "PAID";
        return switch (refund.getStatus()) {
            case REQUESTED, PROCESSING, CANCEL_UNKNOWN -> "REFUND_REQUESTED";
            case REJECTED -> "REFUND_REJECTED";
            case COMPLETED -> "REFUNDED";
        };
    }

    public record RefundDetails(String reason, String detail, OffsetDateTime requestedAt, OffsetDateTime processedAt,
            String rejectReason) {
        static RefundDetails from(Refund refund) {
            return new RefundDetails(refund.getReason(), refund.getDetail(), refund.getCreatedAt(),
                    refund.getProcessedAt(), refund.getRejectReason());
        }
    }
}
