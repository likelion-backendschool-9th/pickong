package com.pickong.payment.adapter.in.scheduler;

import com.pickong.common.scheduling.JobName;
import com.pickong.payment.application.port.in.PaymentRecoveryUseCase;
import com.pickong.payment.application.port.in.RefundRecoveryUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 오래 APPROVING인 결제를 조회합니다. 구매 권한은 복구 유스케이스가 기존 승인 경로로만 만듭니다. */
@Component
public class PaymentRecoveryScheduler {
    private final PaymentRecoveryUseCase recovery;
    private final RefundRecoveryUseCase refunds;

    public PaymentRecoveryScheduler(PaymentRecoveryUseCase recovery, RefundRecoveryUseCase refunds) {
        this.recovery = recovery;
        this.refunds = refunds;
    }

    @JobName("결제 승인 복구")
    @Scheduled(fixedDelayString = "${pickong.payment.recovery.interval-ms:60000}",
            initialDelayString = "${pickong.payment.recovery.initial-delay-ms:60000}")
    public void recoverApproving() {
        recovery.recoverApproving();
    }

    @JobName("환불 복구")
    @Scheduled(fixedDelayString = "${pickong.payment.recovery.interval-ms:60000}",
            initialDelayString = "${pickong.payment.recovery.initial-delay-ms:60000}")
    public void recoverRefunds() {
        refunds.recoverRefunds();
    }
}
