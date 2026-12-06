package com.pickong.payment.domain;

import com.pickong.common.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PaymentErrorCode implements ErrorCode {
    PAYMENT_NOT_FOUND(404, "결제 주문을 찾을 수 없어요."),
    PAYMENT_OWNER_MISMATCH(403, "내 결제 주문이 아니에요."),
    PAYMENT_AMOUNT_MISMATCH(409, "결제 금액이 주문 금액과 달라요."),
    PAYMENT_PRICE_CHANGED(409, "판매 가격이 바뀌어 결제를 진행할 수 없어요."),
    PAYMENT_IN_PROGRESS(409, "이미 승인을 진행 중인 주문이에요."),
    PAYMENT_NOT_READY(409, "승인할 수 있는 주문이 아니에요."),
    PAYMENT_FAILED(409, "결제 승인이 거절됐어요."),
    PAYMENT_RESULT_UNKNOWN(409, "결제 승인 결과를 확인하지 못했어요."),
    PAYMENT_COMPENSATION_UNKNOWN(409, "결제 승인 취소 결과를 확인하지 못했어요.");

    private final int status;
    private final String message;
}
