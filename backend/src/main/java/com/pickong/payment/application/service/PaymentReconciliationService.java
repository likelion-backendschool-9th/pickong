package com.pickong.payment.application.service;

import static com.pickong.payment.domain.model.Payment.GRANT_FAILED;

import com.pickong.common.error.BusinessException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.pickong.payment.application.port.in.PaymentRecoveryUseCase;
import com.pickong.payment.application.port.out.GatewayInquiry;
import com.pickong.payment.application.port.out.PaymentGatewayPort;
import com.pickong.payment.application.port.out.PaymentPersistencePort;
import com.pickong.payment.domain.model.Payment;
import com.pickong.payment.domain.vo.PaymentStatus;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 웹훅 본문은 조회 대상을 고르는 데만 쓰고, 상태 변경은 조회 결과가 저장 값과 맞을 때만 합니다. */
@Service
public class PaymentReconciliationService implements PaymentRecoveryUseCase {
    private static final Logger log = LoggerFactory.getLogger(PaymentReconciliationService.class);
    private static final String PAYMENT_STATUS_CHANGED = "PAYMENT_STATUS_CHANGED";
    // 취소 중인 다른 인스턴스가 PG 연결 및 응답 대기를 마칠 시간을 둡니다.
    private static final long MIN_COMPENSATION_RETRY_AGE_SECONDS = 15;

    private final PaymentPersistencePort payments;
    private final PaymentGatewayPort gateway;
    private final PaymentApprovalSteps steps;
    private final PaymentCompensationService compensation;
    private final PaymentRecoveryProperties recovery;
    private final JsonMapper json;
    private final Clock clock;

    public PaymentReconciliationService(PaymentPersistencePort payments, PaymentGatewayPort gateway,
            PaymentApprovalSteps steps, PaymentCompensationService compensation, PaymentRecoveryProperties recovery,
            JsonMapper json, Clock clock) {
        this.payments = payments;
        this.gateway = gateway;
        this.steps = steps;
        this.compensation = compensation;
        this.recovery = recovery;
        this.json = json;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int recoverApproving() {
        OffsetDateTime now = now();
        OffsetDateTime before = now.minusSeconds(recovery.minAgeSeconds());
        OffsetDateTime retryBefore = now.minusSeconds(Math.max(recovery.minAgeSeconds(), MIN_COMPENSATION_RETRY_AGE_SECONDS));
        List<String> orderIds = payments.findApprovingOrderIds(before, recovery.batchSize());
        int changed = 0;
        for (String orderId : orderIds) {
            try {
                if (reconcile(orderId, null, null, retryBefore)) {
                    changed++;
                }
            } catch (RuntimeException exception) {
                String cause = errorCode(exception);
                log.warn("결제 복구 실패. orderId={}, cause={}", orderId, cause);
                recordRecoveryFailure(orderId, "RECOVERY_FAILED", "결제 복구 처리 실패: " + cause);
            }
        }
        if (changed > 0) {
            log.info("APPROVING 결제 {}건의 조회 결과를 반영했습니다.", changed);
        }
        return changed;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void acceptWebhook(byte[] rawBody) {
        JsonNode root = read(rawBody);
        if (root == null || !PAYMENT_STATUS_CHANGED.equals(text(root, "eventType"))) {
            return;
        }
        JsonNode data = root.get("data");
        if (data == null || !data.isObject()) {
            return;
        }
        String hintedOrderId = text(data, "orderId");
        String hintedPaymentKey = text(data, "paymentKey");
        if (hintedOrderId == null && hintedPaymentKey == null) {
            return;
        }
        if (hintedOrderId != null) {
            reconcile(hintedOrderId, hintedOrderId, hintedPaymentKey, null);
        }
    }

    private boolean reconcile(String orderId, String hintedOrderId, String hintedPaymentKey, OffsetDateTime retryBefore) {
        Payment payment = payments.findByOrderId(orderId).orElse(null);
        if (payment == null || (payment.getStatus() != PaymentStatus.APPROVING && payment.getStatus() != PaymentStatus.APPROVED)) {
            return false;
        }
        GatewayInquiry inquiry = inquire(payment);
        if (inquiry == null || !inquiry.found() || inquiry.failureCode() != null) {
            if (retryBefore != null) {
                recordRecoveryFailure(orderId, "INQUIRY_FAILED", "PG 조회 결과를 확인할 수 없습니다.");
            }
            return false;
        }
        if (conflicts(hintedOrderId, inquiry.orderId()) || conflicts(hintedPaymentKey, inquiry.paymentKey())) {
            steps.noteUnresolved(orderId, "WEBHOOK_INQUIRY_MISMATCH");
            return false;
        }
        boolean matchingDone = payment.getStatus() == PaymentStatus.APPROVING && "DONE".equals(inquiry.tossStatus())
                && inquiry.approvedAt() != null
                && payment.matchesGatewayPayment(inquiry.orderId(), inquiry.paymentKey(), inquiry.amount());
        if (matchingDone && payment.hasPendingCompensation()) {
            return retryBefore != null && compensation.retry(payment, retryBefore);
        }
        try {
            if (retryBefore != null && ("READY".equals(inquiry.tossStatus()) || "IN_PROGRESS".equals(inquiry.tossStatus()))) {
                recordRecoveryFailure(orderId, "RECOVERY_PENDING", "PG 결제 상태가 아직 확정되지 않았습니다.");
                return false;
            }
            return steps.applyInquiry(orderId, inquiry);
        } catch (RuntimeException exception) {
            if (!matchingDone) {
                throw exception;
            }
            log.warn("승인 복구 중 구매 권한 부여 실패. orderId={}, cause={}", orderId, errorCode(exception));
            return compensation.compensate(payment, GRANT_FAILED);
        }
    }

    private static String errorCode(RuntimeException exception) {
        return exception instanceof BusinessException business ? business.getErrorCode().getCode()
                : exception.getClass().getSimpleName();
    }

    private void recordRecoveryFailure(String orderId, String code, String message) {
        try {
            steps.noteRecoveryFailure(orderId, code, message);
        } catch (RuntimeException exception) {
            log.warn("결제 복구 기록 실패. orderId={}, type={}", orderId, exception.getClass().getSimpleName());
        }
    }

    private GatewayInquiry inquire(Payment payment) {
        try {
            if (payment.getPaymentKey() != null && !payment.getPaymentKey().isBlank()) {
                return gateway.inquireByPaymentKey(payment.getPaymentKey());
            }
            return gateway.inquireByOrderId(payment.getOrderId());
        } catch (RuntimeException exception) {
            return GatewayInquiry.unknown("TOSS_UNREACHABLE");
        }
    }

    private static boolean conflicts(String hinted, String actual) {
        return hinted != null && actual != null && !hinted.equals(actual);
    }

    private JsonNode read(byte[] rawBody) {
        if (rawBody == null || rawBody.length == 0) {
            return null;
        }
        try {
            return json.readTree(rawBody);
        } catch (Exception exception) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) {
            return null;
        }
        String value = node.get(field).asText();
        return value.isBlank() ? null : value;
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
