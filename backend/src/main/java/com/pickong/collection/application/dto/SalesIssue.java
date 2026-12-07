package com.pickong.collection.application.dto;

import java.time.OffsetDateTime;

/** 기간과 관계없이 남아 있는 확인 필요 결제. code는 결제에 저장된 failed_code이고 없으면 null입니다. */
public record SalesIssue(String type, String orderId, long amount, OffsetDateTime occurredAt, String code) {
}
