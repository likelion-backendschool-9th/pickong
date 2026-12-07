package com.pickong.collection.adapter.out.persistence.entity;

import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.vo.PurchaseStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * collection_purchases 테이블 JPA 엔티티.
 * 유료 컬렉션 구매 이력을 저장한다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "collection_purchases")
public class CollectionPurchaseJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "collection_id", nullable = false)
    private Long collectionId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "seller_id", nullable = false)
    private Long sellerId;

    @Column(name = "payment_id", nullable = false)
    private Long paymentId;

    @Column(name = "collection_version_id", nullable = false)
    private Long collectionVersionId;

    @Column(name = "amount", nullable = false)
    private int amount;

    /** 수수료율. 0.30~0.35. FeeRate VO. */
    @Column(name = "fee_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal feeRate;

    @Column(name = "fee_amount", nullable = false)
    private int feeAmount;

    /** 구매 상태. 값 목록: ACTIVE, REFUNDED */
    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "first_viewed_at")
    private OffsetDateTime firstViewedAt;

    @Column(name = "settlement_id")
    private Long settlementId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public static CollectionPurchaseJpaEntity from(CollectionPurchase purchase) {
        CollectionPurchaseJpaEntity entity = new CollectionPurchaseJpaEntity();
        entity.id = purchase.getId();
        entity.collectionId = purchase.getCollectionId();
        entity.userId = purchase.getUserId();
        entity.sellerId = purchase.getSellerId();
        entity.paymentId = purchase.getPaymentId();
        entity.collectionVersionId = purchase.getCollectionVersionId();
        entity.amount = purchase.getAmount();
        entity.feeRate = purchase.getFeeRate();
        entity.feeAmount = purchase.getFeeAmount();
        entity.status = purchase.getStatus().name();
        entity.firstViewedAt = purchase.getFirstViewedAt();
        entity.settlementId = purchase.getSettlementId();
        entity.createdAt = purchase.getCreatedAt();
        entity.updatedAt = purchase.getUpdatedAt();
        return entity;
    }

    public CollectionPurchase toDomain() {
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
                .status(PurchaseStatus.valueOf(status))
                .firstViewedAt(firstViewedAt)
                .settlementId(settlementId)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .build();
    }

    public void refund(OffsetDateTime refundedAt) {
        this.status = PurchaseStatus.REFUNDED.name();
        this.updatedAt = refundedAt;
    }

    public void recordFirstView(OffsetDateTime viewedAt) {
        this.firstViewedAt = viewedAt;
        this.updatedAt = viewedAt;
    }
}
