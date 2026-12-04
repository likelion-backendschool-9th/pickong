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
        if (approval.paymentKey() == null || approval.paymentKey().isBlank()
                || approval.approvedAt() == null || approval.amount() == null
                || !orderId.equals(approval.orderId()) || approval.amount() != payment.getAmount()
                || payment.getPaymentKey() == null || !payment.getPaymentKey().equals(approval.paymentKey())) {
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
    public void applyInquiry(String orderId, GatewayInquiry inquiry) {
        if (inquiry == null || !inquiry.found() || inquiry.failureCode() != null) {
            return;
        }
        Payment payment = locked(orderId);
        if (payment.getStatus() != PaymentStatus.APPROVING && payment.getStatus() != PaymentStatus.APPROVED) {
            return;
        }
        boolean identity = orderId.equals(inquiry.orderId())
                && payment.getPaymentKey() != null
                && payment.getPaymentKey().equals(inquiry.paymentKey())
                && inquiry.amount() != null
                && inquiry.amount() == payment.getAmount();
        switch (inquiry.tossStatus() == null ? "" : inquiry.tossStatus()) {
            case "DONE" -> applyDone(payment, inquiry, identity);
            case "ABORTED", "EXPIRED" -> applyFailed(payment, inquiry.tossStatus(), identity);
            case "CANCELED" -> applyCanceled(payment, inquiry, identity);
            case "READY", "IN_PROGRESS" -> {
                // 아직 승인 결과가 아닙니다.
            }
            default -> {
                if (payment.getStatus() == PaymentStatus.APPROVING) {
                    payments.update(payment.note("INQUIRY_UNRESOLVED", "조회 상태를 확정할 수 없습니다.", now()));
                }
            }
        }
    }

    private void applyDone(Payment payment, GatewayInquiry inquiry, boolean identity) {
        if (!identity || inquiry.approvedAt() == null) {
            payments.update(payment.note("INQUIRY_MISMATCH", "조회 결과의 주문번호, 결제 키, 금액이 결제와 다릅니다.", now()));
            return;
        }
        if (payment.getStatus() != PaymentStatus.APPROVING) {
            return;
        }
        complete(payment.getOrderId(), GatewayApproval.succeeded(inquiry.paymentKey(), inquiry.orderId(), inquiry.amount(),
                inquiry.approvedAt(), inquiry.method()));
    }

    private void applyFailed(Payment payment, String tossStatus, boolean identity) {
        if (payment.getStatus() != PaymentStatus.APPROVING) {
            return;
        }
        if (!identity) {
            payments.update(payment.note("INQUIRY_MISMATCH", "실패한 조회의 식별 정보가 결제와 다릅니다.", now()));
            return;
        }
        markFailed(payment.getOrderId(), tossStatus, "PG 조회에서 결제 실패가 확인됐습니다.");
    }

    private void applyCanceled(Payment payment, GatewayInquiry inquiry, boolean identity) {
        if (!identity || inquiry.balanceAmount() == null || inquiry.balanceAmount() != 0) {
            payments.update(payment.note("CANCEL_NOT_FULL", "전액 취소가 확인되지 않아 구매 권한을 유지합니다.", now()));
            return;
        }
        PaymentPurposeHandler handler = handler(payment.getPurpose());
        if (handler.grantedReferenceId(payment.getId()) != null) {
            handler.onRefunded(payment.getId());
        }
        if (payment.getStatus() == PaymentStatus.APPROVING) {
            markFailed(payment.getOrderId(), "CANCELED", "PG 조회에서 전액 취소가 확인됐습니다.");
        }
    }

    @Transactional
    public void noteUnresolved(String orderId, String code) {
        Payment payment = locked(orderId);
        if (payment.getStatus() != PaymentStatus.APPROVING && payment.getStatus() != PaymentStatus.APPROVED) {
            return;
        }
        payments.update(payment.note(limit(code), "웹훅과 조회 결과가 다릅니다.", now()));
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
