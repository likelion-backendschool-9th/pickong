package com.pickong.payment.application.port.in;

import com.pickong.payment.application.dto.PaymentResult;
import com.pickong.payment.domain.vo.PaymentPurpose;
import java.util.List;

public interface PaymentUseCase {
    PaymentResult prepare(long userId, PaymentPurpose purpose, String targetId);

    PaymentResult confirm(long userId, String orderId, String paymentKey, int amount);
}
