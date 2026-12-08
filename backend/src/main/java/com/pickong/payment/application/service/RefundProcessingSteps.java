package com.pickong.payment.application.service;

import static com.pickong.collection.domain.CollectionErrorCode.PURCHASE_NOT_FOUND;
import static com.pickong.collection.domain.CollectionErrorCode.REFUND_BLOCKED;
import static com.pickong.common.error.CommonErrorCode.FORBIDDEN;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminFinancialAccessUseCase;
import com.pickong.collection.application.port.in.PurchaseRefundUseCase;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.policy.RefundWindowPolicy;
import com.pickong.collection.domain.vo.PurchaseStatus;
import com.pickong.common.error.BusinessException;
import com.pickong.payment.application.port.out.GatewayInquiry;
import com.pickong.payment.application.port.out.PaymentPersistencePort;
import com.pickong.payment.application.port.out.RefundPersistencePort;
import com.pickong.payment.domain.model.Payment;
import com.pickong.payment.domain.model.Refund;
import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import com.pickong.payment.domain.vo.RefundStatus;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefundProcessingSteps {
    private final PaymentPersistencePort payments;
    private final PurchaseRefundUseCase purchases;
    private final RefundPersistencePort refunds;
    private final AdminFinancialAccessUseCase admins;
    private final AdminActionLogUseCase logs;
    private final PaymentApprovalSteps paymentSteps;
    private final Clock clock;

    public RefundProcessingSteps(PaymentPersistencePort payments, PurchaseRefundUseCase purchases,
            RefundPersistencePort refunds, AdminFinancialAccessUseCase admins, AdminActionLogUseCase logs,
            PaymentApprovalSteps paymentSteps, Clock clock) {
        this.payments = payments;
        this.purchases = purchases;
        this.refunds = refunds;
        this.admins = admins;
        this.logs = logs;
        this.paymentSteps = paymentSteps;
        this.clock = clock;
    }

    @Transactional
    public Optional<Claim> review(long adminId, long purchaseId, boolean approve, String rejectReason) {
        if (!admins.lockFinancialWriteAccess(adminId)) {
            throw new BusinessException(FORBIDDEN);
        }
        long paymentId = purchases.findPurchase(purchaseId)
                .orElseThrow(() -> new BusinessException(PURCHASE_NOT_FOUND)).getPaymentId();
        Locked locked = lock(paymentId).orElseThrow(() -> new BusinessException(PURCHASE_NOT_FOUND));
        Refund refund = locked.refund();
        // 결과 불명은 복구 작업만 이어서 하고, 관리자 재승인으로 취소를 다시 보내지 않습니다.
        if (approve && refund.getStatus() == RefundStatus.CANCEL_UNKNOWN) {
            return Optional.empty();
        }
        if (approve && (refund.getStatus() == RefundStatus.PROCESSING || refund.getStatus() == RefundStatus.COMPLETED)) {
            throw new BusinessException(REFUND_BLOCKED);
        }
        if (refund.getStatus() != RefundStatus.REQUESTED) {
            throw new BusinessException(REFUND_BLOCKED);
        }

        OffsetDateTime now = now();
        if (!approve) {
            refunds.update(refund.reject(adminId, rejectReason, now));
            record(adminId, purchaseId, "REJECT_REFUND", rejectReason, now);
            return Optional.empty();
        }
        if (!canCancel(locked.payment(), locked.purchase(), refund)) {
            throw new BusinessException(REFUND_BLOCKED);
        }
        Refund started = refund.begin(adminId, now);
        refunds.update(started);
        record(adminId, purchaseId, "APPROVE_REFUND", refund.getReason(), now);
        return Optional.of(new Claim(locked.payment(), started));
    }

    @Transactional
    public Optional<Claim> claimForRecovery(long paymentId, OffsetDateTime before) {
        return lock(paymentId).filter(rows -> rows.refund().getStatus().inProgress()
                && !rows.refund().getUpdatedAt().isAfter(before)).map(rows -> {
                    Refund claimed = rows.refund().claimAgain(now());
                    refunds.update(claimed);
                    return new Claim(rows.payment(), claimed);
                });
    }

    @Transactional
    public boolean canSendCancellation(Claim claim) {
        return lock(claim.payment().getId()).filter(rows -> current(rows.refund(), claim))
                .map(rows -> canCancel(rows.payment(), rows.purchase(), rows.refund())).orElse(false);
    }

    @Transactional
    public boolean confirm(Claim claim, GatewayInquiry inquiry) {
        return lock(claim.payment().getId()).filter(rows -> current(rows.refund(), claim))
                .filter(rows -> inquiry.isFullCancellation()
                        && rows.payment().matchesGatewayPayment(inquiry.orderId(), inquiry.paymentKey(), inquiry.amount()))
                .map(rows -> paymentSteps.applyInquiry(rows.payment().getOrderId(), inquiry)).orElse(false);
    }

    @Transactional
    public void markUncertain(Claim claim) {
        lock(claim.payment().getId()).filter(rows -> current(rows.refund(), claim))
                .ifPresent(rows -> refunds.update(rows.refund().uncertain(now())));
    }

    public static String blockedReason(CollectionPurchase purchase, Refund refund) {
        if (purchase.getSettlementId() != null) return "SETTLED";
        if (purchase.getFirstViewedAt() != null) return "VIEWED";
        if (!refund.getCreatedAt().isBefore(RefundWindowPolicy.deadline(purchase))) return "EXPIRED";
        return null;
    }

    private static boolean canCancel(Payment payment, CollectionPurchase purchase, Refund refund) {
        return payment.getStatus() == PaymentStatus.APPROVED && payment.getPurpose() == PaymentPurpose.COLLECTION
                && payment.getPaymentKey() != null && !payment.getPaymentKey().isBlank()
                && payment.getUserId().equals(purchase.getUserId()) && payment.getAmount() == purchase.getAmount()
                && refund.getRequestedBy().equals(purchase.getUserId())
                && purchase.getStatus() == PurchaseStatus.ACTIVE && blockedReason(purchase, refund) == null;
    }

    private Optional<Locked> lock(long paymentId) {
        return payments.findByIdForUpdate(paymentId)
                .flatMap(payment -> purchases.lockPurchaseByPayment(paymentId)
                        .flatMap(purchase -> refunds.findByPaymentIdForUpdate(paymentId)
                                .map(refund -> new Locked(payment, purchase, refund))));
    }

    private void record(long adminId, long purchaseId, String action, String reason, OffsetDateTime now) {
        logs.record(new AdminActionLogEntry(adminId, action, "PURCHASE", purchaseId, reason, null, null, now));
    }

    private static boolean current(Refund refund, Claim claim) {
        return refund.getStatus() == RefundStatus.PROCESSING && refund.getId().equals(claim.refund().getId())
                && refund.getUpdatedAt().isEqual(claim.refund().getUpdatedAt());
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    record Claim(Payment payment, Refund refund) {
    }

    private record Locked(Payment payment, CollectionPurchase purchase, Refund refund) {
    }
}
