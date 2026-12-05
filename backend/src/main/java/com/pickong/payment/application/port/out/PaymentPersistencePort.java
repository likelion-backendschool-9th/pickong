package com.pickong.payment.application.port.out;

import com.pickong.payment.domain.model.Payment;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface PaymentPersistencePort {
    Payment insert(Payment payment);

    Optional<Payment> findByOrderId(String orderId);

    Optional<Payment> findByOrderIdForUpdate(String orderId);

    Payment update(Payment payment);

    List<Payment> listOwned(long userId);

    List<String> findApprovingOrderIds(OffsetDateTime updatedBefore, int limit);
}
