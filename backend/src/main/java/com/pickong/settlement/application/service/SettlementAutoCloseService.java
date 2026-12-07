package com.pickong.settlement.application.service;

import com.pickong.collection.application.port.in.PurchaseSettlementUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.settlement.application.port.in.SettlementAutoCloseUseCase;
import com.pickong.settlement.application.port.in.SettlementCloseUseCase;
import com.pickong.settlement.application.port.out.SettlementPersistencePort;
import com.pickong.settlement.domain.SettlementErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SettlementAutoCloseService implements SettlementAutoCloseUseCase {
    private static final Logger log = LoggerFactory.getLogger(SettlementAutoCloseService.class);
    private static final int BATCH_SIZE = 100;
    private final PurchaseSettlementUseCase purchases;
    private final SettlementCloseUseCase close;
    private final SettlementPersistencePort settlements;
    private final Clock clock;
    private final ZoneId zone;

    public SettlementAutoCloseService(PurchaseSettlementUseCase purchases, SettlementCloseUseCase close,
            SettlementPersistencePort settlements, Clock clock, @Value("${pickong.settlement.zone:Asia/Seoul}") String zone) {
        this.purchases = purchases;
        this.close = close;
        this.settlements = settlements;
        this.clock = clock;
        this.zone = zone.isBlank() ? null : ZoneId.of(zone);
    }

    @Override
    public void closePreviousMonth() {
        if (zone == null) return;
        var month = YearMonth.now(clock.withZone(zone));
        var period = month.minusMonths(1);
        if (settlements.autoRunComplete(period)) return;

        var cutoff = month.atDay(1).atStartOfDay(zone).toOffsetDateTime();
        long after = 0;
        boolean failed = false;
        while (true) {
            var sellers = purchases.candidateSellers(cutoff, after, BATCH_SIZE);
            if (sellers.isEmpty()) break;
            for (long seller : sellers) {
                try {
                    close.closeAutomatically(seller, period);
                } catch (RuntimeException failure) {
                    if (failure instanceof BusinessException business
                            && business.getErrorCode() == SettlementErrorCode.SETTLEMENT_PERIOD_OUT_OF_ORDER) continue;
                    failed = true;
                    log.warn("자동 정산 마감 실패. period={}, sellerId={}, error={}", period, seller,
                            failure.getClass().getSimpleName());
                }
            }
            after = sellers.getLast();
        }
        if (!failed) settlements.completeAutoRun(period, OffsetDateTime.now(clock));
    }
}
