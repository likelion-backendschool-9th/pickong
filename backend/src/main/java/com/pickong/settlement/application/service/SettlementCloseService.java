package com.pickong.settlement.application.service;

import static com.pickong.common.error.CommonErrorCode.FORBIDDEN;
import static com.pickong.settlement.domain.SettlementErrorCode.SETTLEMENT_PERIOD_OPEN;
import static com.pickong.settlement.domain.SettlementErrorCode.SETTLEMENT_PERIOD_OUT_OF_ORDER;
import static com.pickong.settlement.domain.SettlementErrorCode.SETTLEMENT_ZONE_REQUIRED;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.collection.application.port.in.PurchaseSettlementUseCase;
import com.pickong.collection.application.port.in.PurchaseSettlementUseCase.Sale;
import com.pickong.common.error.BusinessException;
import com.pickong.admin.application.port.in.AdminFinancialAccessUseCase;
import com.pickong.settlement.application.port.in.SettlementCloseUseCase;
import com.pickong.settlement.application.port.out.SettlementPersistencePort;
import com.pickong.settlement.domain.model.Settlement;
import com.pickong.user.application.port.in.UserQueryUseCase;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettlementCloseService implements SettlementCloseUseCase {
    private static final long MINIMUM_SHARE = 100_000;

    private final SettlementPersistencePort settlements;
    private final PurchaseSettlementUseCase purchases;
    private final UserQueryUseCase users;
    private final AdminFinancialAccessUseCase admins;
    private final AdminActionLogUseCase audit;
    private final Clock clock;
    private final ZoneId zone;

    public SettlementCloseService(SettlementPersistencePort settlements, PurchaseSettlementUseCase purchases,
            UserQueryUseCase users, AdminFinancialAccessUseCase admins, AdminActionLogUseCase audit, Clock clock,
            @Value("${pickong.settlement.zone:Asia/Seoul}") String zone) {
        this.settlements = settlements;
        this.purchases = purchases;
        this.users = users;
        this.admins = admins;
        this.audit = audit;
        this.clock = clock;
        this.zone = zone.isBlank() ? null : ZoneId.of(zone);
    }

    @Override
    @Transactional
    public Optional<Settlement> close(long adminId, String sellerUsername, YearMonth period) {
        if (!admins.lockSettlementCloseAccess(adminId)) throw new BusinessException(FORBIDDEN);
        if (zone == null) throw new BusinessException(SETTLEMENT_ZONE_REQUIRED);
        return closeSeller(adminId, users.findIdByUsername(sellerUsername), period);
    }

    @Override
    @Transactional
    public void closeAutomatically(long sellerId, YearMonth period) {
        closeSeller(null, sellerId, period);
    }

    private Optional<Settlement> closeSeller(Long adminId, long sellerId, YearMonth period) {
        if (zone == null) throw new BusinessException(SETTLEMENT_ZONE_REQUIRED);
        OffsetDateTime now = OffsetDateTime.now(clock);
        OffsetDateTime cutoff = period.plusMonths(1).atDay(1).atStartOfDay(zone).toOffsetDateTime();
        if (now.isBefore(cutoff)) throw new BusinessException(SETTLEMENT_PERIOD_OPEN);
        settlements.lockSellerClose(sellerId);
        var existing = settlements.find(sellerId, period);
        if (existing.isPresent()) return existing;

        var sales = purchases.lockEligibleSales(sellerId, cutoff);
        if (settlements.latest(sellerId).filter(s -> YearMonth.of(s.getPeriodYear(), s.getPeriodMonth()).isAfter(period)).isPresent()) {
            throw new BusinessException(SETTLEMENT_PERIOD_OUT_OF_ORDER);
        }

        long total = sales.stream().mapToLong(Sale::amount).sum();
        long fee = sales.stream().mapToLong(Sale::fee).sum();
        if (total - fee < MINIMUM_SHARE) return Optional.empty();

        boolean created = settlements.insert(Settlement.close(sellerId, period, total, fee, now));
        Settlement result = settlements.find(sellerId, period).orElseThrow();
        if (created) {
            purchases.linkSettlement(result.getId(), sales);
            settlements.appendEvent(result.getId(), adminId, "CLOSE", null, result.getStatus().name(), period.toString(), now);
            if (adminId != null) {
                audit.record(new AdminActionLogEntry(adminId, "CLOSE_SETTLEMENT", "SETTLEMENT", result.getId(),
                        period.toString(), null, null, now));
            }
        }
        return Optional.of(result);
    }
}
