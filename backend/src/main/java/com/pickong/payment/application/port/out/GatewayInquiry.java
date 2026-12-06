package com.pickong.payment.application.port.out;

import java.time.OffsetDateTime;

/**
 * PG 조회 결과. 구매 권한은 만들지 않습니다. 호출자가 주문번호, 금액, 결제 키, 상태를 확인한 뒤에만 기존 승인 완료 경로를 씁니다.
 */
public record GatewayInquiry(boolean found, String tossStatus, String paymentKey, String orderId, Integer amount,
        Integer balanceAmount, OffsetDateTime approvedAt, String method, String failureCode, String cancelKey) {

    public static GatewayInquiry unknown(String code) {
        return new GatewayInquiry(false, null, null, null, null, null, null, null, code, null);
    }

    public static GatewayInquiry found(String tossStatus, String paymentKey, String orderId, Integer amount,
            Integer balanceAmount, OffsetDateTime approvedAt, String method) {
        return new GatewayInquiry(true, tossStatus, paymentKey, orderId, amount, balanceAmount, approvedAt, method, null, null);
    }

    public boolean isFullCancellation() {
        return found && failureCode == null && "CANCELED".equals(tossStatus)
                && balanceAmount != null && balanceAmount == 0;
    }
}
