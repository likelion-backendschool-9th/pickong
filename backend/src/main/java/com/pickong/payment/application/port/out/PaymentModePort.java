package com.pickong.payment.application.port.out;

import com.pickong.payment.application.dto.PaymentMode;

public interface PaymentModePort {

    PaymentMode current();
}
