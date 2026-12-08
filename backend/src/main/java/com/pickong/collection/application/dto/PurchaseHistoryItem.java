package com.pickong.collection.application.dto;

import com.pickong.collection.domain.vo.PurchaseStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 구매 내역. 제목은 구매 당시 버전이고, collectionPublicId는 컬렉션 행의 공개 UUID입니다.
 * 판매자 표시 이름은 구매 시점에 저장하지 않으므로 sellerId만 구매 당시 판매자를 가리킵니다.
 */
public record PurchaseHistoryItem(long id, UUID collectionPublicId, String title, Long sellerId, int amount,
        BigDecimal feeRate, int feeAmount, PurchaseStatus status, OffsetDateTime firstViewedAt,
        OffsetDateTime purchasedAt, PurchaseRefund refundInfo) {
}
