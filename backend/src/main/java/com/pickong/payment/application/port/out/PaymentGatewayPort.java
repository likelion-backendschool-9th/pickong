package com.pickong.payment.application.port.out;

/**
 * 외부 PG 승인 · 보상 취소. 구현은 PG 명세가 확정된 뒤에만 운영 코드에 둡니다.
 * 호출자는 주문 번호를 멱등 키로 넘깁니다.
 */
public interface PaymentGatewayPort {
    GatewayApproval approve(String orderId, String paymentKey, int amount);

    GatewayCancellation cancel(String paymentKey, String orderId, int amount);
}
