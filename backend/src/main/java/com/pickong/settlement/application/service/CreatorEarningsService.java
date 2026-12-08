package com.pickong.settlement.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.creator.application.port.in.SellerQueryUseCase;
import com.pickong.settlement.domain.SettlementErrorCode;
import com.pickong.settlement.application.dto.SettlementRead;
import com.pickong.settlement.application.dto.SettlementRead.*;
import com.pickong.settlement.application.port.in.CreatorEarningsUseCase;
import com.pickong.settlement.application.port.out.SettlementReadPort;
import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreatorEarningsService implements CreatorEarningsUseCase {
    private final SellerQueryUseCase sellers;
    private final SettlementReadPort queries;
    private final Clock clock;
    private final ZoneId zone;

    public CreatorEarningsService(SellerQueryUseCase sellers, SettlementReadPort queries, Clock clock,
            @Value("${pickong.settlement.zone:Asia/Seoul}") String zone) {
        this.sellers = sellers;
        this.queries = queries;
        this.clock = clock;
        this.zone = ZoneId.of(zone.isBlank() ? "Asia/Seoul" : zone);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MemberEarnings earnings(long userId, int page, int settlementPage) {
        var seller = sellers.readEligibility(userId);
        if (!seller.canSell()) throw new BusinessException(SettlementErrorCode.NOT_CREATOR);
        var cutoff = YearMonth.now(clock.withZone(zone)).plusMonths(1).atDay(1).atStartOfDay(zone).toOffsetDateTime();
        var payout = queries.accruals(userId, cutoff, 0).stream().findFirst()
                .orElseGet(() -> new Accrual(null, 100_000, 0, 0, 0, 0, 0, false));
        var summary = queries.memberTotals(userId, payout.share() + payout.pendingShare(), seller.feeRate());
        return new MemberEarnings(summary, payout,
                Page.of(queries.sales(userId, null, SettlementRead.offset(page)).stream().map(MemberSale::from).toList()),
                Page.of(queries.memberSettlements(userId, SettlementRead.offset(settlementPage)).stream()
                        .map(MemberEntry::from).toList()));
    }
}
