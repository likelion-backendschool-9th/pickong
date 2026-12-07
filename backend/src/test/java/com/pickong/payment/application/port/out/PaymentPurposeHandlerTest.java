package com.pickong.payment.application.port.out;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.payment.application.port.out.PaymentPurposeHandler.Preparation;
import com.pickong.payment.domain.vo.PaymentPurpose;
import org.junit.jupiter.api.Test;

class PaymentPurposeHandlerTest {

    @Test
    void aPurposeWithoutAGrantDoesNotReturnAPurchaseId() {
        PaymentPurposeHandler handler = new PaymentPurposeHandler() {
            @Override
            public PaymentPurpose purpose() {
                return PaymentPurpose.COLLECTION;
            }

            @Override
            public Preparation prepare(long userId, long targetId) {
                return new Preparation(1, "other");
            }

            @Override
            public void onApproved(PaidOrder paidOrder) {
            }

            @Override
            public void onRefunded(long paymentId) {
            }
        };

        assertThat(handler.grantedReferenceId(9L)).isNull();
    }
}
