package com.pickong.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.pickong.payment.application.port.out.GatewayInquiry;
import com.pickong.payment.application.port.out.PaymentPersistencePort;
import com.pickong.payment.application.port.out.PaymentPurposeHandler;
import com.pickong.payment.application.port.out.RefundPersistencePort;
import com.pickong.payment.domain.model.Payment;
import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentInquiryApplyTest {
    private static final OffsetDateTime APPROVED_AT = OffsetDateTime.parse("2026-12-04T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-04T03:00:00Z"), ZoneOffset.UTC);

    @Mock
    private PaymentPersistencePort payments;
    @Mock
    private PaymentPurposeHandler collections;

    private PaymentApprovalSteps steps;

    @BeforeEach
    void setUp() {
        given(collections.purpose()).willReturn(PaymentPurpose.COLLECTION);
        steps = new PaymentApprovalSteps(payments, List.of(collections), CLOCK, org.mockito.Mockito.mock(RefundPersistencePort.class));
    }

    @Test
    void completesAMatchingDonePaymentOnce() {
        given(payments.findByOrderIdForUpdate("order-1")).willReturn(Optional.of(approving()));
        given(payments.update(any())).willAnswer(invocation -> invocation.getArgument(0));

        steps.applyInquiry("order-1", done("order-1", "pay", 500, 500));
        verify(collections).onApproved(any());

        given(payments.findByOrderIdForUpdate("order-1")).willReturn(Optional.of(approved()));
        steps.applyInquiry("order-1", done("order-1", "pay", 500, 500));
        verify(collections).onApproved(any());
    }

    @Test
    void keepsApprovingWhenDoneDoesNotMatch() {
        given(payments.findByOrderIdForUpdate("order-1")).willReturn(Optional.of(approving()));
        given(payments.update(any())).willAnswer(invocation -> invocation.getArgument(0));

        steps.applyInquiry("order-1", done("other-order", "pay", 500, 500));
        steps.applyInquiry("order-1", done("order-1", "other-key", 500, 500));
        steps.applyInquiry("order-1", done("order-1", "pay", 900, 900));

        assertThat(saved().getStatus()).isEqualTo(PaymentStatus.APPROVING);
        assertThat(saved().getFailedCode()).isEqualTo("INQUIRY_MISMATCH");
        verify(collections, never()).onApproved(any());
    }

    @Test
    void keepsApprovingForReadyInProgressAndUnknown() {
        given(payments.findByOrderIdForUpdate("order-1")).willReturn(Optional.of(approving()));
        steps.applyInquiry("order-1", inquiry("READY", "order-1", "pay", 500, 500));
        steps.applyInquiry("order-1", inquiry("IN_PROGRESS", "order-1", "pay", 500, 500));
        steps.applyInquiry("order-1", GatewayInquiry.unknown("TOSS_UNREACHABLE"));
        verify(payments, never()).update(any());
        verify(collections, never()).onApproved(any());
    }

    @Test
    void failsAbortedAndExpiredWhenTheIdentityMatches() {
        given(payments.findByOrderIdForUpdate("order-1")).willReturn(Optional.of(approving()));
        given(payments.update(any())).willAnswer(invocation -> invocation.getArgument(0));

        steps.applyInquiry("order-1", inquiry("ABORTED", "order-1", "pay", 500, 500));
        assertThat(saved().getStatus()).isEqualTo(PaymentStatus.FAILED);
        steps.applyInquiry("order-1", inquiry("EXPIRED", "order-1", "pay", 500, 500));
        assertThat(saved().getStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(collections, never()).onApproved(any());
        verify(collections, never()).onRefunded(anyLong());
    }

    @Test
    void refundsOnlyAConfirmedFullCancel() {
        given(payments.findByOrderIdForUpdate("order-1")).willReturn(Optional.of(approved()));
        given(collections.grantedReferenceId(4L)).willReturn(15L);
        given(payments.update(any())).willAnswer(invocation -> invocation.getArgument(0));

        steps.applyInquiry("order-1", inquiry("CANCELED", "order-1", "pay", 500, 200));
        verify(collections, never()).onRefunded(anyLong());
        assertThat(saved().getStatus()).isEqualTo(PaymentStatus.APPROVED);

        steps.applyInquiry("order-1", inquiry("CANCELED", "order-1", "pay", 500, 0));
        verify(collections).onRefunded(4L);
    }

    private Payment saved() {
        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(payments, org.mockito.Mockito.atLeastOnce()).update(captor.capture());
        return captor.getValue();
    }

    private static GatewayInquiry done(String orderId, String paymentKey, int amount, int balance) {
        return inquiry("DONE", orderId, paymentKey, amount, balance);
    }

    private static GatewayInquiry inquiry(String status, String orderId, String paymentKey, int amount, int balance) {
        return GatewayInquiry.found(status, paymentKey, orderId, amount, balance,
                "DONE".equals(status) ? APPROVED_AT : null, "카드");
    }

    private static Payment approving() {
        return payment(PaymentStatus.APPROVING);
    }

    private static Payment approved() {
        return Payment.builder()
                .id(4L)
                .orderId("order-1")
                .userId(2L)
                .purpose(PaymentPurpose.COLLECTION)
                .targetId(9L)
                .amount(500)
                .status(PaymentStatus.APPROVED)
                .paymentKey("pay")
                .approvedAt(APPROVED_AT)
                .createdAt(APPROVED_AT)
                .updatedAt(APPROVED_AT)
                .build();
    }

    private static Payment payment(PaymentStatus status) {
        return Payment.builder()
                .id(4L)
                .orderId("order-1")
                .userId(2L)
                .purpose(PaymentPurpose.COLLECTION)
                .targetId(9L)
                .amount(500)
                .status(status)
                .paymentKey("pay")
                .createdAt(APPROVED_AT)
                .updatedAt(APPROVED_AT)
                .build();
    }
}
