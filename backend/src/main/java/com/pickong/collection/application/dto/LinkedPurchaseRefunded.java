package com.pickong.collection.application.dto;

/** 전액 취소로 정산에 연결된 구매 권한이 회수됐습니다. */
public record LinkedPurchaseRefunded(long purchaseId, long settlementId) {
}
