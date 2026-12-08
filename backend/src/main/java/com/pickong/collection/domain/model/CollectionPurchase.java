package com.pickong.collection.domain.model;

import com.pickong.collection.domain.vo.PurchaseStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 컬렉션 구매 애그리거트 (Collection과 별도, collectionId로만 참조). 금액 · 수수료율 · 수수료, ACTIVE/REFUNDED, 첫 열람, 버전, 결제, 정산.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class CollectionPurchase {
    private Long id;
    private Long collectionId;
    private Long userId;
    private Long sellerId;
    private Long paymentId;
    private Long collectionVersionId;
    private int amount;
    private BigDecimal feeRate;
    private int feeAmount;
    private PurchaseStatus status;
    private OffsetDateTime firstViewedAt;
    private Long settlementId;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public static CollectionPurchase grant(long collectionId, long userId, long sellerId, long paymentId,
            long collectionVersionId, int amount, BigDecimal feeRate, int feeAmount, OffsetDateTime purchasedAt) {
        return CollectionPurchase.builder()
                .collectionId(collectionId)
                .userId(userId)
                .sellerId(sellerId)
                .paymentId(paymentId)
                .collectionVersionId(collectionVersionId)
                .amount(amount)
                .feeRate(feeRate)
                .feeAmount(feeAmount)
                .status(PurchaseStatus.ACTIVE)
                .createdAt(purchasedAt)
                .updatedAt(purchasedAt)
                .build();
    }

    /** 환불해도 금액 · 수수료 · 버전은 바꾸지 않습니다. 이미 환불된 행은 그대로 반환합니다. */
    public CollectionPurchase refund(OffsetDateTime refundedAt) {
        if (status == PurchaseStatus.REFUNDED) {
            return this;
        }
        return copy(PurchaseStatus.REFUNDED, firstViewedAt, refundedAt);
    }

    public CollectionPurchase viewed(OffsetDateTime viewedAt) {
        if (firstViewedAt != null) {
            return this;
        }
        return copy(status, viewedAt, viewedAt);
    }

    private CollectionPurchase copy(PurchaseStatus nextStatus, OffsetDateTime viewedAt, OffsetDateTime updatedAt) {
        return CollectionPurchase.builder()
                .id(id)
                .collectionId(collectionId)
                .userId(userId)
                .sellerId(sellerId)
                .paymentId(paymentId)
                .collectionVersionId(collectionVersionId)
                .amount(amount)
                .feeRate(feeRate)
                .feeAmount(feeAmount)
                .status(nextStatus)
                .firstViewedAt(viewedAt)
                .settlementId(settlementId)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .build();
    }
}
