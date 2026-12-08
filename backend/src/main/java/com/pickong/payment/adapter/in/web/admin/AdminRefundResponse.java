package com.pickong.payment.adapter.in.web.admin;

import com.pickong.payment.application.dto.AdminRefund;
import com.pickong.payment.domain.model.Refund;
import com.pickong.payment.domain.vo.RefundStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminRefundResponse(String id, CollectionView collection, AdminRefund.Buyer buyer, int amount,
        String method, CardView card, OffsetDateTime purchasedAt, String status, RefundStatus processingStatus,
        OffsetDateTime refundDeadline, OffsetDateTime viewedAt, String settlementId, String blockedReason,
        String processedBy, RefundView refund) {

    public static AdminRefundResponse from(AdminRefund item) {
        Refund refund = item.refund();
        CollectionView collection = new CollectionView(item.collection().id(), item.collection().title(), null,
                item.ownerNickname());
        return new AdminRefundResponse(Long.toString(item.purchaseId()), collection, item.buyer(), item.amount(),
                "카드".equals(item.paymentMethod()) ? "CARD" : item.paymentMethod(), null, item.purchasedAt(), displayStatus(item), refund.getStatus(),
                item.refundDeadline(), item.viewedAt(), stringId(item.settlementId()), item.blockedReason(),
                stringId(refund.getHandledBy()), new RefundView(refund.getReason(), refund.getDetail(),
                        refund.getCreatedAt(), refund.getProcessedAt(), refund.getRejectReason()));
    }

    private static String displayStatus(AdminRefund item) {
        if (item.purchaseRefunded()) return "REFUNDED";
        return switch (item.refund().getStatus()) {
            case REQUESTED, PROCESSING, CANCEL_UNKNOWN -> "REFUND_REQUESTED";
            case REJECTED -> "REFUND_REJECTED";
            case COMPLETED -> "REFUNDED";
        };
    }

    private static String stringId(Long id) {
        return id == null ? null : id.toString();
    }

    public record CollectionView(UUID id, String title, String coverImageUrl, String ownerNickname) {
    }

    public record CardView(String company, int installment) {
    }

    public record RefundView(String reason, String detail, OffsetDateTime requestedAt, OffsetDateTime processedAt,
            String rejectReason) {
    }
}
