package com.pickong.payment.application.port.out;

import com.pickong.payment.domain.model.Refund;
import com.pickong.payment.domain.vo.RefundStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface RefundPersistencePort {
    Optional<Refund> findByPaymentId(long paymentId);

    boolean insertRequested(Refund refund);

    Optional<Refund> findByPaymentIdForUpdate(long paymentId);

    long countByStatuses(List<RefundStatus> statuses);

    List<Refund> findByStatuses(List<RefundStatus> statuses);

    List<Long> findRecoveryPaymentIds(OffsetDateTime before, int limit);

    void update(Refund refund);
}
