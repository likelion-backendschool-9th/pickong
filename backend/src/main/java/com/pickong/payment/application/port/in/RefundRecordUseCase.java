package com.pickong.payment.application.port.in;

import com.pickong.payment.domain.model.Refund;
import java.util.Optional;

public interface RefundRecordUseCase {
    Optional<Refund> findByPaymentId(long paymentId);

    boolean isApprovedCollectionPayment(long paymentId, long buyerId);

    boolean lockApprovedCollectionPayment(long paymentId, long buyerId);

    boolean recordRequest(Refund refund);
}
