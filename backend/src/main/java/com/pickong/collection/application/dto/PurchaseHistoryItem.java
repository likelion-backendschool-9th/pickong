package com.pickong.collection.application.dto;

import com.pickong.collection.domain.vo.PurchaseStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** 구매 내역 응답. collectionPublicId는 컬렉션 URL에 쓰는 공개 UUID입니다. */
public record PurchaseHistoryItem(long id, UUID collectionPublicId, int amount, BigDecimal feeRate, int feeAmount,
        PurchaseStatus status, OffsetDateTime firstViewedAt, OffsetDateTime purchasedAt) {
}
