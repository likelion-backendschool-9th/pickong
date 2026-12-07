package com.pickong.payment.application.service;

import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_COMPENSATION_UNKNOWN;

import com.pickong.common.error.BusinessException;
import com.pickong.payment.application.port.out.GatewayCancellation;
import com.pickong.payment.application.port.out.GatewayOutcome;
import com.pickong.payment.application.port.out.PaymentGatewayPort;
import com.pickong.payment.domain.model.Payment;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;

@Service
public class PaymentCompensationService {
    private final PaymentApprovalSteps steps;
    private final PaymentGatewayPort gateway;

    public PaymentCompensationService(PaymentApprovalSteps steps, PaymentGatewayPort gateway) {
        this.steps = steps;
        this.gateway = gateway;
    }

    public boolean compensate(Payment payment, String reason) {
        return cancelIfClaimed(payment, reason, null);
    }

    /** 복구 스케줄러가 일치하는 PG DONE을 다시 조회한 후에만 호출합니다. */
    public boolean retry(Payment payment, OffsetDateTime retryBefore) {
        return cancelIfClaimed(payment, payment.getFailedCode(), retryBefore);
    }

    private boolean cancelIfClaimed(Payment payment, String reason, OffsetDateTime retryBefore) {
        if (!steps.claimCompensation(payment, reason, retryBefore)) {
            return false;
        }
        GatewayCancellation cancellation = requestCancellation(payment, reason);
        if (cancellation != null && cancellation.outcome() == GatewayOutcome.SUCCEEDED) {
            return steps.finishCompensation(payment.getOrderId());
        }
        steps.noteRecoveryFailure(payment.getOrderId(), reason, "PG 전액 취소가 아직 확인되지 않았습니다.");
        throw new BusinessException(PAYMENT_COMPENSATION_UNKNOWN);
    }

    private GatewayCancellation requestCancellation(Payment payment, String reason) {
        try {
            return gateway.cancel(payment.getPaymentKey(), payment.getOrderId(), payment.getAmount(), reason);
        } catch (RuntimeException exception) {
            return GatewayCancellation.unknown("CANCEL_REQUEST_FAILED");
        }
    }
}
