package com.pickong.collection.adapter.in.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.collection.application.dto.GrantPurchaseCommand;
import com.pickong.collection.application.port.in.PurchaseGrantUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.payment.application.port.out.PaymentPurposeHandler.PaidOrder;
import com.pickong.payment.application.port.out.PaymentPurposeHandler.Preparation;
import com.pickong.payment.domain.vo.PaymentPurpose;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CollectionPaymentHandlerTest {

    @Mock PurchaseGrantUseCase grants;

    private CollectionPaymentHandler handler() {
        return new CollectionPaymentHandler(grants);
    }

    @Test
    void grantsFromAnApprovedCollectionPayment() {
        var handler = handler();
        var approvedAt = OffsetDateTime.parse("2026-12-04T10:00:00Z");
        handler.onApproved(new PaidOrder(30L, "order-1", 2L, PaymentPurpose.COLLECTION, 20L, 1500, approvedAt));

        ArgumentCaptor<GrantPurchaseCommand> command = ArgumentCaptor.forClass(GrantPurchaseCommand.class);
        verify(grants).grant(command.capture());
        org.assertj.core.api.Assertions.assertThat(command.getValue())
                .isEqualTo(new GrantPurchaseCommand(30L, 2L, 20L, 1500, approvedAt));
    }

    @Test
    void looksUpTheTargetAndPurchaseReferenceThroughTheUseCase() {
        String publicId = "00000000-0000-4000-8000-000000000001";
        given(grants.resolveTarget(publicId)).willReturn(20L);
        given(grants.presentTarget(20L)).willReturn(publicId);
        given(grants.grantedReferenceId(30L)).willReturn(40L);
        var handler = handler();

        assertThat(handler.resolveTarget(publicId)).isEqualTo(20L);
        assertThat(handler.presentTarget(20L)).isEqualTo(publicId);
        assertThat(handler.grantedReferenceId(30L)).isEqualTo(40L);
    }

    @Test
    void mapsPurchasePreparationToThePaymentContract() {
        given(grants.prepare(2L, 20L)).willReturn(new PurchaseGrantUseCase.Preparation(1500, "Collection"));

        assertThat(handler().prepare(2L, 20L)).isEqualTo(new Preparation(1500, "Collection"));
    }

    @Test
    void ignoresADifferentPurpose() {
        var handler = handler();
        assertThatThrownBy(() -> handler.onApproved(new PaidOrder(30L, "order-1", 2L, null, 20L, 1500,
                OffsetDateTime.parse("2026-12-04T10:00:00Z"))))
                .isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(CommonErrorCode.INVALID_INPUT);
        verifyNoInteractions(grants);
    }

    @Test
    void refundsByPaymentId() {
        handler().onRefunded(30L);
        verify(grants).refundByPayment(30L);
    }
}
