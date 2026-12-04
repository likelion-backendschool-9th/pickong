package com.pickong.payment.application.port.in;

/** APPROVING 복구와 서명된 웹훅 반영. 조회 전에는 구매 권한을 만들지 않습니다. */
public interface PaymentRecoveryUseCase {
    int recoverApproving();

    void acceptWebhook(byte[] rawBody);
}
