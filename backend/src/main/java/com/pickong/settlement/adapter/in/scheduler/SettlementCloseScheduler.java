package com.pickong.settlement.adapter.in.scheduler;

import com.pickong.settlement.application.port.in.SettlementAutoCloseUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SettlementCloseScheduler {
    private final SettlementAutoCloseUseCase close;

    public SettlementCloseScheduler(SettlementAutoCloseUseCase close) {
        this.close = close;
    }

    @Scheduled(cron = "${pickong.settlement.auto-close-cron:0 0 * * * *}", zone = "${pickong.settlement.zone:Asia/Seoul}")
    public void close() {
        close.closePreviousMonth();
    }
}
