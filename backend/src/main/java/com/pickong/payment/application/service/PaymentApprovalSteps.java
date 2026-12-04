package com.pickong.payment.application.service;

import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_IN_PROGRESS;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_NOT_FOUND;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_NOT_READY;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_OWNER_MISMATCH;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_PRICE_CHANGED;

import com.pickong.payment.application.dto.ApprovalStart;
import com.pickong.payment.application.dto.PaymentResult;
import com.pickong.payment.application.port.out.GatewayApproval;
import com.pickong.payment.application.port.out.PaymentPersistencePort;
import com.pickong.payment.application.port.out.PaymentPurposeHandler;
import com.pickong.payment.application.port.out.PaymentPurposeHandler.PaidOrder;
import com.pickong.payment.domain.model.Payment;
import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 결제 상태 전이를 트랜잭션으로 나눕니다. PG 호출은 이 클래스 밖에 둡니다. */
@Service
public class PaymentApprovalSteps {
    private final PaymentPersistencePort payments;
    private final Map<PaymentPurpose, PaymentPurposeHandler> handlers;
    private final Clock clock;

    public PaymentApprovalSteps(PaymentPersistencePort payments, List<PaymentPurposeHandler> handlers, Clock clock) {
        this.payments = payments;
        this.handlers = handlers.stream()
                .collect(Collectors.toMap(PaymentPurposeHandler::purpose, Function.identity()));
        this.clock = clock;
    }

    @Transactional
    public PaymentResult prepare(long userId, PaymentPurpose purpose, String rawTarget) {
        PaymentPurposeHandler handler = handler(purpose);
        long targetId = handler.resolveTarget(rawTarget);
        var preparation = handler.prepare(userId, targetId);
        if (preparation.amount() <= 0 || preparation.orderName() == null || preparation.orderName().isBlank()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        String orderId = "p" + UUID.randomUUID().toString().replace("-", "");
        Payment saved = payments.insert(Payment.ready(orderId, userId, purpose, targetId, preparation.amount(), now()));
        return result(saved, handler.presentTarget(targetId), preparation.orderName());
    }

    @Transactional
    public ApprovalStart begin(long userId, String orderId, int requestedAmount) {
        Payment payment = locked(orderId);
        PaymentPurposeHandler handler = handler(payment.getPurpose());
        if (payment.getUserId() != userId) {
            throw new BusinessException(PAYMENT_OWNER_MISMATCH);
        }
        if (payment.getStatus() == PaymentStatus.APPROVED) {
            return ApprovalStart.done(result(payment, handler.presentTarget(payment.getTargetId()), null));
        }
        if (payment.getStatus() == PaymentStatus.APPROVING) {
            throw new BusinessException(PAYMENT_IN_PROGRESS);
        }
        if (payment.getStatus() != PaymentStatus.READY) {
            throw new BusinessException(PAYMENT_NOT_READY);
        }
        if (payment.getAmount() != requestedAmount) {
            throw new BusinessException(PAYMENT_AMOUNT_MISMATCH);
        }
        var preparation = handler.prepare(userId, payment.getTargetId());
        if (preparation.amount() != payment.getAmount()) {
            throw new BusinessException(PAYMENT_PRICE_CHANGED);
        }
        return ApprovalStart.started(payments.update(payment.approving(now())));
    }

    @Transactional
    public PaymentResult complete(String orderId, GatewayApproval approval) {
        Payment payment = locked(orderId);
        PaymentPurposeHandler handler = handler(payment.getPurpose());
        if (payment.getStatus() == PaymentStatus.APPROVED) {
            return result(payment, handler.presentTarget(payment.getTargetId()), null);
        }
        if (payment.getStatus() != PaymentStatus.APPROVING) {
            throw new BusinessException(PAYMENT_NOT_READY);
        }
        if (approval.paymentKey() == null || approval.paymentKey().isBlank()
                || approval.approvedAt() == null || approval.amount() == null
                || !orderId.equals(approval.orderId()) || approval.amount() != payment.getAmount()) {
            throw new BusinessException(PAYMENT_AMOUNT_MISMATCH);
        }
        Payment approved = payments.update(payment.approved(approval.paymentKey(), approval.method(),
                approval.approvedAt(), now()));
        handler.onApproved(new PaidOrder(approved.getId(), approved.getOrderId(), approved.getUserId(),
                approved.getPurpose(), approved.getTargetId(), approved.getAmount(), approved.getApprovedAt()));
        return result(approved, handler.presentTarget(approved.getTargetId()), null);
    }

    @Transactional
    public void markFailed(String orderId, String code, String message) {
        Payment payment = locked(orderId);
        if (payment.getStatus() == PaymentStatus.APPROVED || payment.getStatus() == PaymentStatus.FAILED) {
            return;
        }
        payments.update(payment.failed(limit(code), limit(message), now()));
    }

    private Payment locked(String orderId) {
        if (orderId == null || orderId.isBlank()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return payments.findByOrderIdForUpdate(orderId).orElseThrow(() -> new BusinessException(PAYMENT_NOT_FOUND));
    }

    private PaymentPurposeHandler handler(PaymentPurpose purpose) {
        PaymentPurposeHandler handler = purpose == null ? null : handlers.get(purpose);
        if (handler == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return handler;
    }

    private static PaymentResult result(Payment payment, String targetId, String orderName) {
        return new PaymentResult(payment.getOrderId(), payment.getAmount(), payment.getStatus(), payment.getPurpose(),
                targetId, orderName, payment.getPaymentKey(), payment.getApprovedAt());
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private static String limit(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 255 ? value : value.substring(0, 255);
    }
}
