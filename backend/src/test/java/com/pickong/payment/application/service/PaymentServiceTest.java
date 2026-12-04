package com.pickong.payment.application.service;

import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_COMPENSATION_UNKNOWN;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_FAILED;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_IN_PROGRESS;
import static com.pickong.payment.domain.PaymentErrorCode.PAYMENT_RESULT_UNKNOWN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.common.error.BusinessException;
import com.pickong.payment.application.dto.ApprovalStart;
import com.pickong.payment.application.dto.PaymentResult;
import com.pickong.payment.application.port.out.GatewayApproval;
import com.pickong.payment.application.port.out.GatewayCancellation;
import com.pickong.payment.application.port.out.PaymentGatewayPort;
import com.pickong.payment.domain.model.Payment;
import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final OffsetDateTime APPROVED_AT = OffsetDateTime.parse("2026-12-04T12:00:00Z");
    private static final PaymentResult DONE = new PaymentResult("order-1", 500, PaymentStatus.APPROVED,
            PaymentPurpose.COLLECTION, "public", null, "pay-key", APPROVED_AT, 15L);

    @Mock PaymentApprovalSteps steps;
    @Mock PaymentGatewayPort gateway;

    private PaymentService service;

    @BeforeEach
    void setUp() {
        service = new PaymentService(steps, gateway);
    }

    @Test
    void confirmsAndReturnsTheApprovedPayment() {
        approving();
        given(gateway.approve("order-1", "pay-key", 500))
                .willReturn(GatewayApproval.succeeded("pay-key", "order-1", 500, APPROVED_AT, "CARD"));
        given(steps.complete("order-1", GatewayApproval.succeeded("pay-key", "order-1", 500, APPROVED_AT, "CARD")))
                .willReturn(DONE);
        given(steps.withGrantedReference(DONE)).willReturn(DONE);

        assertThat(service.confirm(2L, "order-1", "pay-key", 500)).isEqualTo(DONE);
        verify(gateway, never()).cancel(anyString(), anyString(), anyInt(), any());
    }

    @Test
    void returnsAnExistingApprovalWithoutCallingTheGateway() {
        given(steps.begin(2L, "order-1", 500, "pay-key")).willReturn(ApprovalStart.done(DONE));
        given(steps.withGrantedReference(DONE)).willReturn(DONE);
        assertThat(service.confirm(2L, "order-1", "pay-key", 500)).isEqualTo(DONE);
        verify(gateway, never()).approve(anyString(), anyString(), anyInt());
    }

    @Test
    void doesNotCallTheGatewayWhenApprovalIsAlreadyInProgress() {
        given(steps.begin(2L, "order-1", 500, "pay-key")).willThrow(new BusinessException(PAYMENT_IN_PROGRESS));
        assertCode(PAYMENT_IN_PROGRESS, () -> service.confirm(2L, "order-1", "pay-key", 500));
        verify(gateway, never()).approve(anyString(), anyString(), anyInt());
    }

    @Test
    void marksARejectedApprovalFailed() {
        approving();
        given(gateway.approve("order-1", "pay-key", 500)).willReturn(GatewayApproval.rejected("CARD", "거절"));
        assertCode(PAYMENT_FAILED, () -> service.confirm(2L, "order-1", "pay-key", 500));
        verify(steps).markFailed("order-1", "CARD", "거절");
        verify(steps, never()).complete(anyString(), any());
    }

    @Test
    void leavesAnUnknownApprovalInProgress() {
        approving();
        given(gateway.approve("order-1", "pay-key", 500)).willThrow(new IllegalStateException("timeout"));
        assertCode(PAYMENT_RESULT_UNKNOWN, () -> service.confirm(2L, "order-1", "pay-key", 500));
        verify(steps, never()).markFailed(anyString(), any(), any());
        verify(steps, never()).complete(anyString(), any());
    }

    @Test
    void cancelsWhenTheGatewayAmountDiffers() {
        approving();
        given(gateway.approve("order-1", "pay-key", 500))
                .willReturn(GatewayApproval.succeeded("pay-key", "order-1", 900, APPROVED_AT, "CARD"));
        given(gateway.cancel("pay-key", "order-1", 500, "PG_RESPONSE_MISMATCH")).willReturn(GatewayCancellation.succeeded());
        assertCode(PAYMENT_AMOUNT_MISMATCH, () -> service.confirm(2L, "order-1", "pay-key", 500));
        verify(steps).markFailed("order-1", "PG_RESPONSE_MISMATCH", "PG 승인을 취소했습니다.");
        verify(steps, never()).complete(anyString(), any());
    }

    @Test
    void cancelsWhenThePurchaseGrantFails() {
        approving();
        var approval = GatewayApproval.succeeded("pay-key", "order-1", 500, APPROVED_AT, "CARD");
        given(gateway.approve("order-1", "pay-key", 500)).willReturn(approval);
        given(steps.complete("order-1", approval)).willThrow(new BusinessException(CollectionErrorCode.ALREADY_PURCHASED));
        given(gateway.cancel("pay-key", "order-1", 500, "GRANT_FAILED")).willReturn(GatewayCancellation.succeeded());
        assertCode(CollectionErrorCode.ALREADY_PURCHASED, () -> service.confirm(2L, "order-1", "pay-key", 500));
        verify(steps).markFailed("order-1", "GRANT_FAILED", "PG 승인을 취소했습니다.");
    }

    @Test
    void keepsApprovingWhenCompensationIsUnknown() {
        approving();
        var approval = GatewayApproval.succeeded("pay-key", "order-1", 500, APPROVED_AT, "CARD");
        given(gateway.approve("order-1", "pay-key", 500)).willReturn(approval);
        given(steps.complete("order-1", approval)).willThrow(new BusinessException(CollectionErrorCode.ALREADY_PURCHASED));
        given(gateway.cancel("pay-key", "order-1", 500, "GRANT_FAILED")).willReturn(GatewayCancellation.unknown("TIMEOUT"));
        assertCode(PAYMENT_COMPENSATION_UNKNOWN, () -> service.confirm(2L, "order-1", "pay-key", 500));
        verify(steps, never()).markFailed(anyString(), any(), any());
    }

    private void approving() {
        given(steps.begin(2L, "order-1", 500, "pay-key")).willReturn(ApprovalStart.started(Payment.ready(
                "order-1", 2L, PaymentPurpose.COLLECTION, 20L, 500, APPROVED_AT).approving("pay-key", APPROVED_AT)));
    }

    private static void assertCode(com.pickong.common.error.ErrorCode code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(code);
    }
}
