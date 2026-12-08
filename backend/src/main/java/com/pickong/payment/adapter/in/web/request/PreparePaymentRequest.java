package com.pickong.payment.adapter.in.web.request;

import com.pickong.payment.domain.vo.PaymentPurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PreparePaymentRequest(@NotNull PaymentPurpose purpose, @NotBlank String targetId) {
}
