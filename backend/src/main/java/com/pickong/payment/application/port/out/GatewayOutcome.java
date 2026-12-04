package com.pickong.payment.application.port.out;

/** PG 호출 결과. 성공, 거절, 결과를 알 수 없음만 구분합니다. */
public enum GatewayOutcome {
    SUCCEEDED,
    REJECTED,
    UNKNOWN
}
