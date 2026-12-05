package com.pickong.payment.application.port.out;

/**
 * 토스페이먼츠 승인 · 조회 · 전액 취소. 조회 결과만으로 구매 권한을 만들지 않습니다.
 */
public interface PaymentGatewayPort {
    GatewayApproval approve(String orderId, String paymentKey, int amount);

    /** 전액 취소. {@code reason}은 PG에 전달할 취소 사유이고, {@code amount}는 취소 금액으로 보내지 않습니다. */
    GatewayCancellation cancel(String paymentKey, String orderId, int amount, String reason);

    GatewayInquiry inquireByPaymentKey(String paymentKey);

    GatewayInquiry inquireByOrderId(String orderId);
}
