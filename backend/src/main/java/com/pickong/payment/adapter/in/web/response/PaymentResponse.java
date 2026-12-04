package com.pickong.payment.adapter.in.web.response;

import com.pickong.payment.application.dto.PaymentResult;
import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import java.time.OffsetDateTime;

public record PaymentResponse(String orderId, int amount, PaymentStatus status, PaymentPurpose purpose, String targetId,
        String orderName, String paymentKey, OffsetDateTime approvedAt) {
    public static PaymentResponse from(PaymentResult result) {
        return new PaymentResponse(result.orderId(), result.amount(), result.status(), result.purpose(), result.targetId(),
                result.orderName(), result.paymentKey(), result.approvedAt());
    }
}
