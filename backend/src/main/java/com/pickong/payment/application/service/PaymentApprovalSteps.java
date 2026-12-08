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
import com.pickong.payment.application.port.out.GatewayInquiry;
import com.pickong.payment.application.port.out.PaymentPersistencePort;
import com.pickong.payment.application.port.out.PaymentPurposeHandler;
import com.pickong.payment.application.port.out.RefundPersistencePort;
import com.pickong.payment.application.port.out.PaymentPurposeHandler.PaidOrder;
import com.pickong.payment.domain.model.Payment;
import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import com.pickong.payment.domain.vo.RefundStatus;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 결제 상태 전이를 트랜잭션으로 나눕니다. PG 호출은 이 클래스 밖에 둡니다. */
@Service
public class PaymentApprovalSteps {
    private final PaymentPersistencePort payments;
    private final Map<PaymentPurpose, PaymentPurposeHandler> handlers;
    private final Clock clock;
    private final RefundPersistencePort refunds;

    public PaymentApprovalSteps(PaymentPersistencePort payments, List<PaymentPurposeHandler> handlers, Clock clock,
            RefundPersistencePort refunds) {
        this.payments = payments;
        this.handlers = handlers.stream()
                .collect(Collectors.toMap(PaymentPurposeHandler::purpose, Function.identity()));
        this.clock = clock;
        this.refunds = refunds;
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
    public ApprovalStart begin(long userId, String orderId, int requestedAmount, String paymentKey) {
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
        if (paymentKey == null || paymentKey.isBlank() || paymentKey.length() > 200) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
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
        return ApprovalStart.started(payments.update(payment.approving(paymentKey, now())));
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
        if (payment.hasPendingCompensation()) {
            throw new BusinessException(PAYMENT_IN_PROGRESS);
        }
        if (approval.paymentKey() == null || approval.paymentKey().isBlank()
                || approval.approvedAt() == null
                || !payment.matchesGatewayPayment(approval.orderId(), approval.paymentKey(), approval.amount())) {
            throw new BusinessException(PAYMENT_AMOUNT_MISMATCH);
        }
        Payment approved = payments.update(payment.approved(approval.paymentKey(), approval.method(),
                approval.approvedAt(), now()));
        handler.onApproved(new PaidOrder(approved.getId(), approved.getOrderId(), approved.getUserId(),
                approved.getPurpose(), approved.getTargetId(), approved.getAmount(), approved.getApprovedAt()));
        return result(approved, handler.presentTarget(approved.getTargetId()), null);
    }

    /**
     * 조회 결과로만 상태를 바꿉니다. 구매 생성은 {@link #complete}만 하고, 전액 취소가 확인된 뒤에만 환불합니다.
     */
    @Transactional
    public boolean applyInquiry(String orderId, GatewayInquiry inquiry) {
        if (inquiry == null || !inquiry.found() || inquiry.failureCode() != null) {
            return false;
        }
        Payment payment = locked(orderId);
        if (payment.getStatus() != PaymentStatus.APPROVING && payment.getStatus() != PaymentStatus.APPROVED) {
            return false;
        }
        boolean identity = payment.matchesGatewayPayment(inquiry.orderId(), inquiry.paymentKey(), inquiry.amount());
        return switch (inquiry.tossStatus() == null ? "" : inquiry.tossStatus()) {
            case "DONE" -> applyDone(payment, inquiry, identity);
            case "ABORTED", "EXPIRED" -> applyFailed(payment, inquiry.tossStatus(), identity);
            case "CANCELED" -> applyCanceled(payment, inquiry, identity);
            case "READY", "IN_PROGRESS" -> false;
            default -> payment.getStatus() == PaymentStatus.APPROVING
                    && note(payment, "INQUIRY_UNRESOLVED", "조회 상태를 확정할 수 없습니다.");
        };
    }

    private boolean applyDone(Payment payment, GatewayInquiry inquiry, boolean identity) {
        if (!identity || inquiry.approvedAt() == null) {
            return note(payment, "INQUIRY_MISMATCH", "조회 결과의 주문번호, 결제 키, 금액이 결제와 다릅니다.");
        }
        if (payment.getStatus() != PaymentStatus.APPROVING || payment.hasPendingCompensation()) {
            return false;
        }
        complete(payment.getOrderId(), GatewayApproval.succeeded(inquiry.paymentKey(), inquiry.orderId(), inquiry.amount(),
                inquiry.approvedAt(), inquiry.method()));
        return true;
    }

    private boolean applyFailed(Payment payment, String tossStatus, boolean identity) {
        if (payment.getStatus() != PaymentStatus.APPROVING) {
            return false;
        }
        if (!identity) {
            return note(payment, "INQUIRY_MISMATCH", "실패한 조회의 식별 정보가 결제와 다릅니다.");
        }
        if (payment.hasPendingCompensation()) {
            return note(payment, "INQUIRY_UNRESOLVED", "PG 전액 취소가 아직 확인되지 않았습니다.");
        }
        payments.update(payment.failed(tossStatus, "PG 조회에서 결제 실패가 확인됐습니다.", now()));
        return true;
    }

    private boolean applyCanceled(Payment payment, GatewayInquiry inquiry, boolean identity) {
        if (!identity || !inquiry.isFullCancellation()) {
            return note(payment, "CANCEL_NOT_FULL", "전액 취소가 확인되지 않아 구매 권한을 유지합니다.");
        }
        PaymentPurposeHandler handler = handler(payment.getPurpose());
        if (handler.grantedReferenceId(payment.getId()) != null) {
            handler.onRefunded(payment.getId());
        }
        if (payment.getStatus() == PaymentStatus.APPROVING) {
            String code = payment.hasPendingCompensation() ? payment.getFailedCode() : "CANCELED";
            payments.update(payment.failed(code, "PG 조회에서 전액 취소가 확인됐습니다.", now()));
            return true;
        }
        return refunds.findByPaymentIdForUpdate(payment.getId())
                .filter(refund -> refund.getStatus() == RefundStatus.REQUESTED || refund.getStatus().inProgress())
                .map(refund -> {
                    refunds.update(refund.complete(inquiry.cancelKey(), now()));
                    return true;
                }).orElse(false);
    }

    @Transactional
    public void noteUnresolved(String orderId, String code) {
        Payment payment = locked(orderId);
        if (payment.getStatus() != PaymentStatus.APPROVING && payment.getStatus() != PaymentStatus.APPROVED) {
            return;
        }
        note(payment, code, "웹훅과 조회 결과가 다릅니다.");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void noteRecoveryFailure(String orderId, String code, String message) {
        Payment payment = locked(orderId);
        if (payment.getStatus() == PaymentStatus.APPROVING) {
            note(payment, code, message);
        }
    }

    /** 승인 완료와 같은 행 잠금을 사용하고, PG 호출 전에 보상 사유를 커밋합니다. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean claimCompensation(Payment observed, String reason, OffsetDateTime retryBefore) {
        Payment payment = locked(observed.getOrderId());
        if (payment.getStatus() != PaymentStatus.APPROVING
                || !payment.matchesGatewayPayment(observed.getOrderId(), observed.getPaymentKey(), observed.getAmount())) {
            return false;
        }
        if (retryBefore == null ? payment.hasPendingCompensation()
                : !payment.hasPendingCompensation() || !reason.equals(payment.getFailedCode())
                        || !payment.getUpdatedAt().isEqual(observed.getUpdatedAt())
                        || payment.getUpdatedAt().isAfter(retryBefore)) {
            return false;
        }
        if (handler(payment.getPurpose()).grantedReferenceId(payment.getId()) != null) {
            return false;
        }
        note(payment, reason, "PG 전액 취소를 확인 중입니다.");
        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean finishCompensation(String orderId) {
        Payment payment = locked(orderId);
        if (!payment.hasPendingCompensation()) {
            return false;
        }
        payments.update(payment.failed(payment.getFailedCode(), "PG 승인을 취소했습니다.", now()));
        return true;
    }

    @Transactional
    public void markFailed(String orderId, String code, String message) {
        Payment payment = locked(orderId);
        if (payment.getStatus() == PaymentStatus.APPROVED || payment.getStatus() == PaymentStatus.FAILED
                || payment.hasPendingCompensation()) {
            return;
        }
        payments.update(payment.failed(limit(code), limit(message), now()));
    }

    private boolean note(Payment payment, String code, String message) {
        String savedCode = payment.hasPendingCompensation() ? payment.getFailedCode() : limit(code);
        OffsetDateTime timestamp = now();
        if (!timestamp.isAfter(payment.getUpdatedAt())) {
            timestamp = payment.getUpdatedAt().plusNanos(1_000);
        }
        payments.update(payment.note(savedCode, message, timestamp));
        return !Objects.equals(savedCode, payment.getFailedCode());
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
                targetId, orderName, payment.getPaymentKey(), payment.getApprovedAt(), null);
    }

    /** 승인 응답에 목적 모듈이 만든 참조 ID를 붙입니다. 컬렉션은 구매 ID입니다. */
    @Transactional(readOnly = true)
    public PaymentResult withGrantedReference(PaymentResult result) {
        if (result.status() != PaymentStatus.APPROVED) {
            return result;
        }
        Payment payment = payments.findByOrderId(result.orderId()).orElse(null);
        if (payment == null) {
            return result;
        }
        PaymentPurposeHandler handler = handlers.get(payment.getPurpose());
        Long purchaseId = handler == null ? null : handler.grantedReferenceId(payment.getId());
        return result.withPurchaseId(purchaseId);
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
