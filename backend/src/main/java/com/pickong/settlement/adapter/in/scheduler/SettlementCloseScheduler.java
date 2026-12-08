package com.pickong.settlement.adapter.in.scheduler;

import com.pickong.settlement.application.port.in.SettlementAutoCloseUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 직전 월 자동 마감. 기본은 서울 시간 매시 정각이고, 그 달 완료 행이 있으면 바로 돌아감 */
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
