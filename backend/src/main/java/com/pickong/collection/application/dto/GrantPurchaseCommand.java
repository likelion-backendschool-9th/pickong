package com.pickong.collection.application.dto;

import java.time.OffsetDateTime;

/** 결제 모듈의 엔티티를 들고 오지 않는 구매 부여 입력. 금액은 서버가 저장한 결제 금액입니다. */
public record GrantPurchaseCommand(long paymentId, long buyerId, long collectionId, int amount,
        OffsetDateTime purchasedAt) {
}
