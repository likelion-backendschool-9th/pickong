package com.pickong.payment.application.service;

import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_FAILED;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_RESULT_UNKNOWN;
import static com.pickong.payment.domain.model.Payment.GRANT_FAILED;
import static com.pickong.payment.domain.model.Payment.PG_RESPONSE_MISMATCH;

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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** PG 호출은 트랜잭션 밖에서 하고, 승인 저장과 구매 권한 부여는 같은 트랜잭션에 맡깁니다. */
@Service
public class PaymentService implements PaymentUseCase {
    private final PaymentApprovalSteps steps;
    private final PaymentGatewayPort gateway;
    private final PaymentCompensationService compensation;

    public PaymentService(PaymentApprovalSteps steps, PaymentGatewayPort gateway,
            PaymentCompensationService compensation) {
        this.steps = steps;
        this.gateway = gateway;
        this.compensation = compensation;
    }

    @Override
    public PaymentResult prepare(long userId, PaymentPurpose purpose, String targetId) {
        if (userId <= 0 || purpose == null || targetId == null || targetId.isBlank()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return steps.prepare(userId, purpose, targetId);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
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
        if (!start.payment().matchesGatewayPayment(approval.orderId(), approval.paymentKey(), approval.amount())) {
            compensation.compensate(start.payment(), PG_RESPONSE_MISMATCH);
            throw new BusinessException(PAYMENT_AMOUNT_MISMATCH);
        }
        PaymentResult completed;
        try {
            completed = steps.complete(orderId, approval);
        } catch (RuntimeException exception) {
            compensation.compensate(start.payment(), GRANT_FAILED);
            throw exception;
        }
        return steps.withGrantedReference(completed);
    }

    private GatewayApproval requestApproval(String orderId, String paymentKey, int amount) {
        try {
            GatewayApproval approval = gateway.approve(orderId, paymentKey, amount);
            return approval == null ? GatewayApproval.unknown() : approval;
        } catch (RuntimeException exception) {
            return GatewayApproval.unknown();
        }
    }
}
