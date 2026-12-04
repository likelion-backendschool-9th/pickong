package com.pickong.payment.application.service;

import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_COMPENSATION_UNKNOWN;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_FAILED;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_RESULT_UNKNOWN;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.payment.application.dto.ApprovalStart;
import com.pickong.payment.application.dto.PaymentResult;
import com.pickong.payment.application.port.in.PaymentUseCase;
import com.pickong.payment.application.port.out.GatewayApproval;
import com.pickong.payment.application.port.out.GatewayOutcome;
import com.pickong.payment.application.port.out.PaymentGatewayPort;
import com.pickong.payment.domain.vo.PaymentPurpose;
import org.springframework.stereotype.Service;

/** PG 호출은 트랜잭션 밖에서 하고, 승인 저장과 구매 권한 부여는 같은 트랜잭션에 맡깁니다. */
@Service
public class PaymentService implements PaymentUseCase {
    private final PaymentApprovalSteps steps;
    private final PaymentGatewayPort gateway;

    public PaymentService(PaymentApprovalSteps steps, PaymentGatewayPort gateway) {
        this.steps = steps;
        this.gateway = gateway;
    }

    @Override
    public PaymentResult prepare(long userId, PaymentPurpose purpose, String targetId) {
        if (userId <= 0 || purpose == null || targetId == null || targetId.isBlank()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return steps.prepare(userId, purpose, targetId);
    }

    @Override
    public PaymentResult confirm(long userId, String orderId, String paymentKey, int amount) {
        if (paymentKey == null || paymentKey.isBlank()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        ApprovalStart start = steps.begin(userId, orderId, amount, paymentKey);
        if (start.alreadyApproved()) {
            return steps.withGrantedReference(start.result());
        }
        GatewayApproval approval = requestApproval(orderId, paymentKey, amount);
        if (approval.outcome() == GatewayOutcome.UNKNOWN) {
            throw new BusinessException(PAYMENT_RESULT_UNKNOWN);
        }
        if (approval.outcome() == GatewayOutcome.REJECTED) {
            steps.markFailed(orderId, approval.failureCode(), approval.failureMessage());
            throw new BusinessException(PAYMENT_FAILED);
        }
        if (!orderId.equals(approval.orderId()) || approval.amount() == null || approval.amount() != amount
                || approval.paymentKey() == null || !approval.paymentKey().equals(paymentKey)) {
            compensate(paymentKey, orderId, amount, "PG_RESPONSE_MISMATCH");
            throw new BusinessException(PAYMENT_AMOUNT_MISMATCH);
        }
        try {
            return steps.withGrantedReference(steps.complete(orderId, approval));
        } catch (RuntimeException exception) {
            compensate(paymentKey, orderId, amount, "GRANT_FAILED");
            if (exception instanceof BusinessException business) {
                throw business;
            }
            throw exception;
        }
    }

    private GatewayApproval requestApproval(String orderId, String paymentKey, int amount) {
        try {
            GatewayApproval approval = gateway.approve(orderId, paymentKey, amount);
            return approval == null ? GatewayApproval.unknown() : approval;
        } catch (RuntimeException exception) {
            return GatewayApproval.unknown();
        }
    }

    private void compensate(String paymentKey, String orderId, int amount, String reason) {
        GatewayOutcome outcome;
        try {
            var cancellation = gateway.cancel(paymentKey, orderId, amount, reason);
            outcome = cancellation == null ? GatewayOutcome.UNKNOWN : cancellation.outcome();
        } catch (RuntimeException exception) {
            outcome = GatewayOutcome.UNKNOWN;
        }
        if (outcome == GatewayOutcome.SUCCEEDED) {
            steps.markFailed(orderId, reason, "PG 승인을 취소했습니다.");
            return;
        }
        throw new BusinessException(PAYMENT_COMPENSATION_UNKNOWN);
    }
}
