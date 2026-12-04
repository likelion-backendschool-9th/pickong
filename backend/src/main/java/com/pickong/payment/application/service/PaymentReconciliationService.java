package com.pickong.payment.application.service;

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

/** 웹훅 본문은 조회 대상을 고르는 데만 쓰고, 상태 변경은 조회 결과가 저장 값과 맞을 때만 합니다. */
@Service
public class PaymentReconciliationService implements PaymentRecoveryUseCase {
    private static final Logger log = LoggerFactory.getLogger(PaymentReconciliationService.class);
    private static final String PAYMENT_STATUS_CHANGED = "PAYMENT_STATUS_CHANGED";

    private final PaymentPersistencePort payments;
    private final PaymentGatewayPort gateway;
    private final PaymentApprovalSteps steps;
    private final PaymentRecoveryProperties recovery;
    private final JsonMapper json;
    private final Clock clock;

    public PaymentReconciliationService(PaymentPersistencePort payments, PaymentGatewayPort gateway,
            PaymentApprovalSteps steps, PaymentRecoveryProperties recovery, JsonMapper json, Clock clock) {
        this.payments = payments;
        this.gateway = gateway;
        this.steps = steps;
        this.recovery = recovery;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public int recoverApproving() {
        OffsetDateTime before = now().minusSeconds(recovery.minAgeSeconds());
        List<String> orderIds = payments.findApprovingOrderIds(before, recovery.batchSize());
        int changed = 0;
        for (String orderId : orderIds) {
            if (reconcile(orderId, null, null)) {
                changed++;
            }
        }
        if (changed > 0) {
            log.info("APPROVING 결제 {}건의 조회 결과를 반영했습니다.", changed);
        }
        return changed;
    }

    @Override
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
        Payment payment = hintedOrderId == null ? null : payments.findByOrderId(hintedOrderId).orElse(null);
        if (payment == null || (payment.getStatus() != PaymentStatus.APPROVING && payment.getStatus() != PaymentStatus.APPROVED)) {
            return;
        }
        reconcile(payment.getOrderId(), hintedOrderId, hintedPaymentKey);
    }

    private boolean reconcile(String orderId, String hintedOrderId, String hintedPaymentKey) {
        Payment payment = payments.findByOrderId(orderId).orElse(null);
        if (payment == null || (payment.getStatus() != PaymentStatus.APPROVING && payment.getStatus() != PaymentStatus.APPROVED)) {
            return false;
        }
        GatewayInquiry inquiry = inquire(payment);
        if (inquiry == null || !inquiry.found() || inquiry.failureCode() != null) {
            return false;
        }
        if (conflicts(hintedOrderId, inquiry.orderId()) || conflicts(hintedPaymentKey, inquiry.paymentKey())) {
            steps.noteUnresolved(orderId, "WEBHOOK_INQUIRY_MISMATCH");
            return false;
        }
        PaymentStatus before = payment.getStatus();
        steps.applyInquiry(orderId, inquiry);
        Payment after = payments.findByOrderId(orderId).orElse(payment);
        return after.getStatus() != before || (after.getFailedCode() != null && !after.getFailedCode().equals(payment.getFailedCode()));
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
