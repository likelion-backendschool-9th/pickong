package com.pickong.creator.adapter.in.web;

import com.pickong.creator.application.port.in.PayoutAccountUseCase.PayoutAccountView;
import java.time.OffsetDateTime;

public record PayoutAccountResponse(String bank, String accountNumberMasked, String holder, OffsetDateTime updatedAt) {

    static PayoutAccountResponse from(PayoutAccountView view) {
        return new PayoutAccountResponse(view.bank(), view.accountNumberMasked(), view.holder(), view.updatedAt());
    }
}
