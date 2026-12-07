package com.pickong.collection.adapter.in.payment;

import com.pickong.collection.application.dto.GrantPurchaseCommand;
import com.pickong.collection.application.port.in.PurchaseGrantUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.payment.application.port.out.PaymentPurposeHandler;
import com.pickong.payment.domain.vo.PaymentPurpose;
import org.springframework.stereotype.Component;

/** 컬렉션 결제 준비와 승인 이후 구매 권한 부여. PG 호출은 하지 않습니다. */
@Component
public class CollectionPaymentHandler implements PaymentPurposeHandler {
    private final PurchaseGrantUseCase grants;

    public CollectionPaymentHandler(PurchaseGrantUseCase grants) {
        this.grants = grants;
    }

    @Override
    public PaymentPurpose purpose() {
        return PaymentPurpose.COLLECTION;
    }

    @Override
    public long resolveTarget(String rawTarget) {
        return grants.resolveTarget(rawTarget);
    }

    @Override
    public String presentTarget(long targetId) {
        return grants.presentTarget(targetId);
    }

    @Override
    public Long grantedReferenceId(long paymentId) {
        return grants.grantedReferenceId(paymentId);
    }

    @Override
    public Preparation prepare(long userId, long targetId) {
        var preparation = grants.prepare(userId, targetId);
        return new Preparation(preparation.amount(), preparation.orderName());
    }

    @Override
    public void onApproved(PaidOrder paidOrder) {
        if (paidOrder == null || paidOrder.purpose() != PaymentPurpose.COLLECTION) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        grants.grant(new GrantPurchaseCommand(paidOrder.paymentId(), paidOrder.userId(), paidOrder.targetId(),
                paidOrder.amount(), paidOrder.approvedAt()));
    }

    @Override
    public void onRefunded(long paymentId) {
        grants.refundByPayment(paymentId);
    }
}
