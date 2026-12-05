package com.pickong.payment.adapter.in.scheduler;

import com.pickong.payment.application.port.in.PaymentRecoveryUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 오래 APPROVING인 결제를 조회합니다. 구매 권한은 복구 유스케이스가 기존 승인 경로로만 만듭니다. */
@Component
public class PaymentRecoveryScheduler {
    private final PaymentRecoveryUseCase recovery;

    public PaymentRecoveryScheduler(PaymentRecoveryUseCase recovery) {
        this.recovery = recovery;
    }

    @Scheduled(fixedDelayString = "${pickong.payment.recovery.interval-ms:60000}",
            initialDelayString = "${pickong.payment.recovery.initial-delay-ms:60000}")
    public void recoverApproving() {
        recovery.recoverApproving();
    }
}
