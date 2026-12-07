package com.pickong.payment.application.service;

import com.pickong.payment.application.dto.PaymentMode;
import com.pickong.payment.application.port.in.PaymentModeUseCase;
import com.pickong.payment.application.port.out.PaymentModePort;
import org.springframework.stereotype.Service;

/** 시크릿은 어댑터에 두고 종류만 올림 */
@Service
public class PaymentModeService implements PaymentModeUseCase {

    private final PaymentModePort keys;

    public PaymentModeService(PaymentModePort keys) {
        this.keys = keys;
    }

    @Override
    public PaymentMode current() {
        return keys.current();
    }
}
