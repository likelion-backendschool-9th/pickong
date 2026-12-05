package com.pickong.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import tools.jackson.databind.json.JsonMapper;
import com.pickong.payment.application.port.out.GatewayInquiry;
import com.pickong.payment.application.port.out.PaymentGatewayPort;
import com.pickong.payment.application.port.out.PaymentPersistencePort;
import com.pickong.payment.domain.model.Payment;
import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentReconciliationServiceTest {
    private static final OffsetDateTime AT = OffsetDateTime.parse("2026-12-04T12:00:00Z");

    @Mock
    private PaymentPersistencePort payments;
    @Mock
    private PaymentGatewayPort gateway;
    @Mock
    private PaymentApprovalSteps steps;

    private PaymentReconciliationService recovery;

    @BeforeEach
    void setUp() {
        recovery = new PaymentReconciliationService(payments, gateway, steps, new PaymentCompensationService(steps, gateway),
                new PaymentRecoveryProperties(60_000, 60_000, 0, 20), JsonMapper.builder().build(),
                Clock.fixed(Instant.parse("2026-12-04T03:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void doesNotApplyAnInquiryThatDisagreesWithTheWebhook() {
        given(payments.findByOrderId("order-1")).willReturn(Optional.of(approving()));
        given(gateway.inquireByPaymentKey("pay")).willReturn(
                GatewayInquiry.found("DONE", "other-key", "order-1", 500, 500, AT, "카드"));

        recovery.acceptWebhook(event("order-1", "pay"));

        verify(steps).noteUnresolved("order-1", "WEBHOOK_INQUIRY_MISMATCH");
        verify(steps, never()).applyInquiry(eq("order-1"), any());
    }

    @Test
    void asksTheExistingApprovalPathWhenTheInquiryAgrees() {
        given(payments.findByOrderId("order-1")).willReturn(Optional.of(approving()));
        GatewayInquiry inquiry = GatewayInquiry.found("IN_PROGRESS", "pay", "order-1", 500, 500, null, null);
        given(gateway.inquireByPaymentKey("pay")).willReturn(inquiry);

        recovery.acceptWebhook(event("order-1", "pay"));

        verify(steps).applyInquiry("order-1", inquiry);
    }

    @Test
    void leavesThePaymentAloneWhenInquiryFails() {
        given(payments.findByOrderId("order-1")).willReturn(Optional.of(approving()));
        given(gateway.inquireByPaymentKey("pay")).willReturn(GatewayInquiry.unknown("TOSS_UNREACHABLE"));

        recovery.acceptWebhook(event("order-1", "pay"));

        verify(steps, never()).applyInquiry(any(), any());
        verify(steps, never()).noteUnresolved(any(), any());
    }

    @Test
    void stillProcessesTheNextOrderWhenRecoveryAndItsFailureRecordBothFail() {
        String secondOrder = "order-2";
        var second = Payment.ready(secondOrder, 2L, PaymentPurpose.COLLECTION, 10L, 500, AT).approving("pay-2", AT);
        var secondInquiry = GatewayInquiry.found("DONE", "pay-2", secondOrder, 500, 500, AT, "카드");
        given(payments.findApprovingOrderIds(any(), eq(20))).willReturn(List.of("order-1", secondOrder));
        given(payments.findByOrderId("order-1")).willThrow(new IllegalStateException());
        doThrow(new IllegalStateException()).when(steps).noteRecoveryFailure(eq("order-1"), eq("RECOVERY_FAILED"), any());
        given(payments.findByOrderId(secondOrder)).willReturn(Optional.of(second));
        given(gateway.inquireByPaymentKey("pay-2")).willReturn(secondInquiry);
        given(steps.applyInquiry(secondOrder, secondInquiry)).willReturn(true);

        assertThat(recovery.recoverApproving()).isEqualTo(1);

        verify(steps).applyInquiry(secondOrder, secondInquiry);
    }
    private static byte[] event(String orderId, String paymentKey) {
        return ("{\"eventType\":\"PAYMENT_STATUS_CHANGED\",\"data\":{\"orderId\":\"" + orderId
                + "\",\"paymentKey\":\"" + paymentKey + "\",\"status\":\"DONE\",\"totalAmount\":1}}")
                .getBytes(StandardCharsets.UTF_8);
    }

    private static Payment approving() {
        return Payment.builder()
                .id(4L)
                .orderId("order-1")
                .userId(2L)
                .purpose(PaymentPurpose.COLLECTION)
                .targetId(9L)
                .amount(500)
                .status(PaymentStatus.APPROVING)
                .paymentKey("pay")
                .createdAt(AT)
                .updatedAt(AT)
                .build();
    }
}
