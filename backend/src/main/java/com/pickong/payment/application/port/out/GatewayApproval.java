package com.pickong.payment.application.port.out;

import java.time.OffsetDateTime;

/**
 * PG 승인 결과. 원문 응답은 담지 않습니다.
 * {@code orderId}는 멱등 키로 보낸 주문 번호가 응답과 같은지 대조하는 값입니다.
 */
public record GatewayApproval(GatewayOutcome outcome, String paymentKey, String orderId, Integer amount,
        OffsetDateTime approvedAt, String method, String failureCode, String failureMessage) {

    public static GatewayApproval succeeded(String paymentKey, String orderId, int amount, OffsetDateTime approvedAt,
            String method) {
        return new GatewayApproval(GatewayOutcome.SUCCEEDED, paymentKey, orderId, amount, approvedAt, method, null, null);
    }

    public static GatewayApproval rejected(String code, String message) {
        return new GatewayApproval(GatewayOutcome.REJECTED, null, null, null, null, null, code, message);
    }

    public static GatewayApproval unknown() {
        return new GatewayApproval(GatewayOutcome.UNKNOWN, null, null, null, null, null, null, null);
    }
}
