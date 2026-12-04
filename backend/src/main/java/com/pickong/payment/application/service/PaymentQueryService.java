package com.pickong.payment.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.payment.application.dto.PaymentResult;
import com.pickong.payment.application.port.in.PaymentQueryUseCase;
import com.pickong.payment.application.port.out.PaymentPersistencePort;
import com.pickong.payment.application.port.out.PaymentPurposeHandler;
import com.pickong.payment.domain.model.Payment;
import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentQueryService implements PaymentQueryUseCase {
    private final PaymentPersistencePort payments;
    private final Map<PaymentPurpose, PaymentPurposeHandler> handlers;

    public PaymentQueryService(PaymentPersistencePort payments, List<PaymentPurposeHandler> handlers) {
        this.payments = payments;
        this.handlers = handlers.stream().collect(Collectors.toMap(PaymentPurposeHandler::purpose, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentResult> myPayments(long userId) {
        if (userId <= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return payments.listOwned(userId).stream().map(this::toResult).toList();
    }

    private PaymentResult toResult(Payment payment) {
        PaymentPurposeHandler handler = handlers.get(payment.getPurpose());
        String targetId = handler == null ? Long.toString(payment.getTargetId()) : handler.presentTarget(payment.getTargetId());
        Long purchaseId = payment.getStatus() == PaymentStatus.APPROVED && handler != null
                ? handler.grantedReferenceId(payment.getId()) : null;
        return new PaymentResult(payment.getOrderId(), payment.getAmount(), payment.getStatus(), payment.getPurpose(),
                targetId, null, payment.getPaymentKey(), payment.getApprovedAt(), purchaseId);
    }
}
