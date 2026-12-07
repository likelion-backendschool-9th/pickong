package com.pickong.payment.adapter.out.external.pg;

import com.pickong.payment.application.dto.PaymentMode;
import com.pickong.payment.application.port.out.PaymentModePort;
import org.springframework.stereotype.Component;

@Component
public class TossPaymentModeAdapter implements PaymentModePort {

    private final TossPaymentProperties properties;

    public TossPaymentModeAdapter(TossPaymentProperties properties) {
        this.properties = properties;
    }

    @Override
    public PaymentMode current() {
        return TossKeyPolicy.mode(properties.secretKey());
    }
}
