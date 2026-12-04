package com.pickong.payment.adapter.out.external.pg;

import com.pickong.payment.application.port.out.GatewayApproval;
import com.pickong.payment.application.port.out.GatewayCancellation;
import com.pickong.payment.application.port.out.PaymentGatewayPort;
import org.springframework.stereotype.Component;

/** PG 사업자가 정해지기 전에는 승인을 성공으로 처리하지 않습니다. 테스트는 이 빈을 대체합니다. */
@Component
public class UnconfiguredPaymentGatewayAdapter implements PaymentGatewayPort {
    @Override
    public GatewayApproval approve(String orderId, String paymentKey, int amount) {
        return GatewayApproval.rejected("PG_NOT_CONFIGURED", "결제 사업자가 설정되지 않았어요.");
    }

    @Override
    public GatewayCancellation cancel(String paymentKey, String orderId, int amount) {
        return GatewayCancellation.unknown("PG_NOT_CONFIGURED");
    }
}
