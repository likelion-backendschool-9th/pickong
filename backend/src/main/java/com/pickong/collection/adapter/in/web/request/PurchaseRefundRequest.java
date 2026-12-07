package com.pickong.collection.adapter.in.web.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PurchaseRefundRequest(
        @NotNull @Pattern(regexp = "WRONG_PURCHASE|NOT_AS_DESCRIBED|CLOSED_PLACES|DUPLICATE|ETC") String reason,
        @Size(max = 300) String detail) {

    public PurchaseRefundRequest {
        detail = detail == null ? "" : detail;
    }
}
