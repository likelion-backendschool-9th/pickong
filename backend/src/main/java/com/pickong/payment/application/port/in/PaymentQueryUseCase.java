package com.pickong.payment.application.port.in;

import com.pickong.payment.application.dto.PaymentResult;
import java.util.List;

public interface PaymentQueryUseCase {
    List<PaymentResult> myPayments(long userId);
}
