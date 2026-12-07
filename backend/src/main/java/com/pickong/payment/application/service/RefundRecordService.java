package com.pickong.payment.application.service;

import com.pickong.payment.application.port.in.RefundRecordUseCase;
import com.pickong.payment.application.port.out.PaymentPersistencePort;
import com.pickong.payment.application.port.out.RefundPersistencePort;
import com.pickong.payment.domain.model.Payment;
import com.pickong.payment.domain.model.Refund;
import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefundRecordService implements RefundRecordUseCase {
    private final PaymentPersistencePort payments;
    private final RefundPersistencePort refunds;

    public RefundRecordService(PaymentPersistencePort payments, RefundPersistencePort refunds) {
        this.payments = payments;
        this.refunds = refunds;
    }

    @Override
    public Optional<Refund> findByPaymentId(long paymentId) {
        return refunds.findByPaymentId(paymentId);
    }

    @Override
    public boolean isApprovedCollectionPayment(long paymentId, long buyerId) {
        return payments.findById(paymentId).filter(payment -> isApprovedForBuyer(payment, buyerId)).isPresent();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean lockApprovedCollectionPayment(long paymentId, long buyerId) {
        return payments.findByIdForUpdate(paymentId).filter(payment -> isApprovedForBuyer(payment, buyerId)).isPresent();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean recordRequest(Refund refund) {
        return refunds.insertRequested(refund);
    }

    private static boolean isApprovedForBuyer(Payment payment, long buyerId) {
        return payment.getUserId() == buyerId && payment.getPurpose() == PaymentPurpose.COLLECTION
                && payment.getStatus() == PaymentStatus.APPROVED;
    }
}
