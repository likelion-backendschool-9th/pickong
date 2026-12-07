package com.pickong.payment.application.dto;

import com.pickong.payment.domain.model.Payment;

/** 승인 시작 결과. 이미 승인된 주문은 PG를 다시 호출하지 않습니다. */
public record ApprovalStart(boolean alreadyApproved, PaymentResult result, Payment payment) {
    public static ApprovalStart done(PaymentResult result) {
        return new ApprovalStart(true, result, null);
    }

    public static ApprovalStart started(Payment payment) {
        return new ApprovalStart(false, null, payment);
    }
}
