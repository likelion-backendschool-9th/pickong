package com.pickong.creator.application.port.in;

import java.time.OffsetDateTime;

/** 로그인한 회원 본인의 정산 계좌. 계좌번호 원문은 응답에 넣지 않습니다. */
public interface PayoutAccountUseCase {

    record SaveCommand(String bank, String accountNumber, String holder) {
    }

    record PayoutAccountView(String bank, String accountNumberMasked, String holder, OffsetDateTime updatedAt) {
    }

    PayoutAccountView get(long userId);

    PayoutAccountView save(long userId, SaveCommand command);
}
