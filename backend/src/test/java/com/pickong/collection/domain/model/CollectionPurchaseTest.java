package com.pickong.collection.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.collection.domain.vo.PurchaseStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class CollectionPurchaseTest {

    private static final OffsetDateTime BOUGHT = OffsetDateTime.parse("2026-12-04T10:00:00+09:00");
    private static final OffsetDateTime LATER = BOUGHT.plusDays(1);

    @Test
    void refundKeepsAmountFeeAndVersion() {
        CollectionPurchase bought = purchase(null);
        CollectionPurchase refunded = bought.refund(LATER);

        assertThat(refunded.getStatus()).isEqualTo(PurchaseStatus.REFUNDED);
        assertThat(refunded.getAmount()).isEqualTo(bought.getAmount());
        assertThat(refunded.getFeeRate()).isEqualByComparingTo(bought.getFeeRate());
        assertThat(refunded.getFeeAmount()).isEqualTo(bought.getFeeAmount());
        assertThat(refunded.getCollectionVersionId()).isEqualTo(bought.getCollectionVersionId());
        assertThat(refunded.refund(LATER.plusHours(1))).isSameAs(refunded);
    }

    @Test
    void recordsTheFirstViewOnlyOnce() {
        CollectionPurchase viewed = purchase(null).viewed(LATER);
        assertThat(viewed.getFirstViewedAt()).isEqualTo(LATER);
        assertThat(viewed.viewed(LATER.plusHours(2)).getFirstViewedAt()).isEqualTo(LATER);
    }

    private static CollectionPurchase purchase(OffsetDateTime viewedAt) {
        return CollectionPurchase.builder()
                .id(1L)
                .collectionId(20L)
                .userId(2L)
                .paymentId(30L)
                .collectionVersionId(77L)
                .amount(1500)
                .feeRate(new BigDecimal("0.333"))
                .feeAmount(500)
                .status(PurchaseStatus.ACTIVE)
                .firstViewedAt(viewedAt)
                .createdAt(BOUGHT)
                .updatedAt(BOUGHT)
                .build();
    }
}
