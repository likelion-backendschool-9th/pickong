package com.pickong.settlement.domain;

import com.pickong.common.error.ErrorCode;
import lombok.Getter;

@Getter
public enum SettlementErrorCode implements ErrorCode {
    SETTLEMENT_ZONE_REQUIRED(503, "정산 기준 시간대를 설정한 뒤 마감할 수 있어요."),
    SETTLEMENT_PERIOD_OPEN(409, "아직 마감할 수 없는 정산 대상 월이에요."),
    SETTLEMENT_PERIOD_OUT_OF_ORDER(409, "이 판매자의 더 최근 정산이 이미 마감됐어요.");

    private final int status;
    private final String message;

    SettlementErrorCode(int status, String message) {
        this.status = status;
        this.message = message;
    }
}
