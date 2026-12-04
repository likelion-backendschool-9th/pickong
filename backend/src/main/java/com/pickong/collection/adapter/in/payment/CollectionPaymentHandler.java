package com.pickong.collection.adapter.in.payment;

import com.pickong.collection.application.dto.GrantPurchaseCommand;
import com.pickong.collection.application.port.in.PurchaseGrantUseCase;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.payment.application.port.out.PaymentPurposeHandler;
import com.pickong.payment.domain.vo.PaymentPurpose;
import org.springframework.stereotype.Component;

/** 결제 모듈이 컬렉션 구매를 맡기는 입구. 결제 준비와 PG 승인은 여기서 하지 않습니다. */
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
    public Preparation prepare(long userId, long targetId) {
        throw new BusinessException(CollectionErrorCode.COLLECTION_PURCHASE_PREPARE_UNAVAILABLE);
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
