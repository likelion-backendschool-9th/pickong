package com.pickong.payment.application.port.in;

import com.pickong.payment.application.dto.PaymentMode;

/** 지금 실행의 결제 모드. 키 값은 밖으로 나가지 않음 */
public interface PaymentModeUseCase {

    PaymentMode current();
}
