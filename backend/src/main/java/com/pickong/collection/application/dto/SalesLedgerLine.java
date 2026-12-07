package com.pickong.collection.application.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** 원장 한 줄. 환불은 amount, fee, creatorShare가 음수이고 feeRate는 저장된 율 그대로임. */
public record SalesLedgerLine(String type, OffsetDateTime occurredAt, String purchaseId, String orderId,
        String collectionTitle, String sellerUsername, String method, long amount, BigDecimal feeRate, long fee,
        long creatorShare) {
}
