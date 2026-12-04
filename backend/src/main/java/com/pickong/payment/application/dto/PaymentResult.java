package com.pickong.payment.application.dto;

import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import java.time.OffsetDateTime;

public record PaymentResult(String orderId, int amount, PaymentStatus status, PaymentPurpose purpose, String targetId,
        String orderName, String paymentKey, OffsetDateTime approvedAt) {
}
