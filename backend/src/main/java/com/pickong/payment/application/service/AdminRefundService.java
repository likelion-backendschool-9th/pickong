package com.pickong.payment.application.service;

import static com.pickong.collection.domain.CollectionErrorCode.PURCHASE_NOT_FOUND;
import static com.pickong.common.error.CommonErrorCode.FORBIDDEN;

import com.pickong.admin.application.port.in.AdminFinancialAccessUseCase;
import com.pickong.collection.application.port.in.PurchaseRefundUseCase;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.policy.RefundWindowPolicy;
import com.pickong.collection.domain.vo.PurchaseStatus;
import com.pickong.common.error.BusinessException;
import com.pickong.payment.application.dto.AdminRefund;
import com.pickong.payment.application.port.in.AdminRefundUseCase;
import com.pickong.payment.application.port.in.RefundRecoveryUseCase;
import com.pickong.payment.application.port.out.GatewayInquiry;
import com.pickong.payment.application.port.out.PaymentGatewayPort;
import com.pickong.payment.application.port.out.PaymentPersistencePort;
import com.pickong.payment.application.port.out.RefundPersistencePort;
import com.pickong.payment.application.service.RefundProcessingSteps.Claim;
import com.pickong.payment.domain.model.Payment;
import com.pickong.payment.domain.model.Refund;
import com.pickong.payment.domain.vo.RefundStatus;
import com.pickong.user.application.dto.MyProfile;
import com.pickong.user.application.port.in.UserQueryUseCase;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminRefundService implements AdminRefundUseCase, RefundRecoveryUseCase {
    private static final Logger log = LoggerFactory.getLogger(AdminRefundService.class);
    private static final List<RefundStatus> PENDING_STATUSES =
            List.of(RefundStatus.REQUESTED, RefundStatus.PROCESSING, RefundStatus.CANCEL_UNKNOWN);
    private static final long MIN_CLAIM_AGE_SECONDS = 60;
    private static final long IDEMPOTENCY_WINDOW_DAYS = 15;

    private final RefundProcessingSteps steps;
    private final RefundPersistencePort refunds;
    private final PaymentPersistencePort payments;
    private final PurchaseRefundUseCase purchases;
    private final AdminFinancialAccessUseCase admins;
    private final UserQueryUseCase users;
    private final PaymentGatewayPort gateway;
    private final PaymentRecoveryProperties recovery;
    private final Clock clock;

    public AdminRefundService(RefundProcessingSteps steps, RefundPersistencePort refunds, PaymentPersistencePort payments,
            PurchaseRefundUseCase purchases, AdminFinancialAccessUseCase admins, UserQueryUseCase users,
            PaymentGatewayPort gateway, PaymentRecoveryProperties recovery, Clock clock) {
        this.steps = steps;
        this.refunds = refunds;
        this.payments = payments;
        this.purchases = purchases;
        this.admins = admins;
        this.users = users;
        this.gateway = gateway;
        this.recovery = recovery;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminRefund> list(long adminId, Group group) {
        if (!admins.isActive(adminId)) {
            throw new BusinessException(FORBIDDEN);
        }
        List<RefundStatus> statuses = group == Group.PENDING
                ? PENDING_STATUSES
                : List.of(RefundStatus.REJECTED, RefundStatus.COMPLETED);
        return refunds.findByStatuses(statuses).stream().map(refund -> {
            CollectionPurchase purchase = purchases.findPurchaseByPayment(refund.getPaymentId())
                    .orElseThrow(() -> new BusinessException(PURCHASE_NOT_FOUND));
            return view(purchase, refund);
        }).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countPending(long adminId) {
        if (!admins.isActive(adminId)) throw new BusinessException(FORBIDDEN);
        return refunds.countByStatuses(PENDING_STATUSES);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AdminRefund review(long adminId, long purchaseId, boolean approve, String rejectReason) {
        steps.review(adminId, purchaseId, approve, rejectReason).ifPresent(this::process);
        CollectionPurchase purchase = purchases.findPurchase(purchaseId)
                .orElseThrow(() -> new BusinessException(PURCHASE_NOT_FOUND));
        Refund refund = refunds.findByPaymentId(purchase.getPaymentId())
                .orElseThrow(() -> new BusinessException(PURCHASE_NOT_FOUND));
        return view(purchase, refund);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int recoverRefunds() {
        OffsetDateTime before = now().minusSeconds(Math.max(MIN_CLAIM_AGE_SECONDS, recovery.minAgeSeconds()));
        int completed = 0;
        for (long paymentId : refunds.findRecoveryPaymentIds(before, recovery.batchSize())) {
            try {
                var claim = steps.claimForRecovery(paymentId, before);
                if (claim.isPresent() && process(claim.get())) {
                    completed++;
                }
            } catch (RuntimeException exception) {
                log.warn("환불 복구 선점 실패. paymentId={}, cause={}", paymentId, exception.getClass().getSimpleName());
            }
        }
        return completed;
    }

    private boolean process(Claim claim) {
        Payment payment = claim.payment();
        try {
            GatewayInquiry inquiry = gateway.inquireByPaymentKey(payment.getPaymentKey());
            if (matches(payment, inquiry)) {
                if (inquiry.isFullCancellation() && steps.confirm(claim, inquiry)) {
                    return true;
                }
                if (canRetry(claim, inquiry) && steps.canSendCancellation(claim)) {
                    GatewayInquiry cancellation = gateway.cancelRefund(payment.getPaymentKey(), payment.getAmount(),
                            claim.refund().getId());
                    if (matches(payment, cancellation) && cancellation.isFullCancellation()
                            && steps.confirm(claim, cancellation)) {
                        return true;
                    }
                }
            }
        } catch (RuntimeException exception) {
            log.warn("환불 상태 확인 실패. refundId={}, cause={}", claim.refund().getId(), exception.getClass().getSimpleName());
        }
        try {
            steps.markUncertain(claim);
        } catch (RuntimeException exception) {
            log.warn("환불 상태 기록 실패. refundId={}, cause={}", claim.refund().getId(), exception.getClass().getSimpleName());
        }
        return false;
    }

    private boolean canRetry(Claim claim, GatewayInquiry inquiry) {
        // 처리 선점 시각은 최초 PG 취소 요청 시각보다 같거나 이르므로 보수적으로 제한합니다.
        return "DONE".equals(inquiry.tossStatus()) && Integer.valueOf(claim.payment().getAmount()).equals(inquiry.balanceAmount())
                && now().isBefore(claim.refund().getProcessedAt().plusDays(IDEMPOTENCY_WINDOW_DAYS));
    }

    private static boolean matches(Payment payment, GatewayInquiry inquiry) {
        return inquiry != null && inquiry.found() && inquiry.failureCode() == null
                && payment.matchesGatewayPayment(inquiry.orderId(), inquiry.paymentKey(), inquiry.amount());
    }

    private AdminRefund view(CollectionPurchase purchase, Refund refund) {
        Payment payment = payments.findById(refund.getPaymentId()).orElseThrow();
        MyProfile buyer = users.getMe(purchase.getUserId());
        MyProfile seller = users.getMe(purchase.getSellerId());
        return new AdminRefund(purchase.getId(), purchases.collectionSummary(purchase), seller.name(),
                new AdminRefund.Buyer(buyer.username(), buyer.name()), payment.getAmount(), purchase.getCreatedAt(),
                purchase.getFirstViewedAt(), purchase.getSettlementId(), RefundWindowPolicy.deadline(purchase),
                payment.getMethod(), purchase.getStatus() == PurchaseStatus.REFUNDED,
                refund.getStatus() == RefundStatus.REQUESTED ? RefundProcessingSteps.blockedReason(purchase, refund) : null,
                refund);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
