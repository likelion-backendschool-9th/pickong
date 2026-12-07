package com.pickong.payment.adapter.in.web.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ConfirmPaymentRequest(@NotBlank String orderId, @NotBlank String paymentKey, @NotNull @Positive Integer amount) {
}
