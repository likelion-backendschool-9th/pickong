package com.pickong.settlement.application.service;

import com.pickong.admin.application.port.in.AdminFinancialAccessUseCase;
import com.pickong.collection.application.dto.SellerSalesHistory;
import com.pickong.collection.application.port.in.SalesQueryUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.application.port.in.PayoutAccountUseCase;
import com.pickong.creator.application.port.in.PayoutAccountUseCase.PayoutAccountView;
import com.pickong.creator.domain.CreatorErrorCode;
import com.pickong.settlement.application.dto.SettlementRead;
import com.pickong.settlement.application.dto.SettlementRead.*;
import com.pickong.settlement.application.port.in.AdminSettlementQueryUseCase;
import com.pickong.settlement.application.port.out.SettlementReadPort;
import com.pickong.settlement.domain.SettlementErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AdminSettlementQueryService implements AdminSettlementQueryUseCase {
    private final AdminFinancialAccessUseCase admins;
    private final SettlementReadPort queries;
    private final PayoutAccountUseCase accounts;
    private final SalesQueryUseCase sales;
    private final Clock clock;
    private final ZoneId zone;
    private final TransactionTemplate snapshot;

    public AdminSettlementQueryService(AdminFinancialAccessUseCase admins, SettlementReadPort queries,
            PayoutAccountUseCase accounts, SalesQueryUseCase sales, Clock clock, PlatformTransactionManager manager,
            @Value("${pickong.settlement.zone:Asia/Seoul}") String zone) {
        this.admins = admins;
        this.queries = queries;
        this.accounts = accounts;
        this.sales = sales;
        this.clock = clock;
        this.zone = ZoneId.of(zone.isBlank() ? "Asia/Seoul" : zone);
        this.snapshot = new TransactionTemplate(manager);
        snapshot.setReadOnly(true);
        snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }

    @Override
    @Transactional(readOnly = true)
    public long countAwaitingPayout(long adminId) {
        requireAdmin(adminId);
        return queries.countAwaitingPayout();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Entry> list(long adminId, String status, String keyword, int page) {
        requireAdmin(adminId);
        List<String> statuses = switch (status) {
            case "SCHEDULED" -> List.of("PENDING", "CONFIRMED", "HELD");
            case "DONE" -> List.of("PAID");
            case "PENDING", "CONFIRMED", "HELD", "PAID" -> List.of(status);
            default -> throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        };
        if (keyword.length() > 100) throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        return Page.of(queries.list(statuses, keyword.strip(), SettlementRead.offset(page)));
    }

    @Override
    public Detail detail(long adminId, long id, int salePage, int eventPage) {
        DetailSnapshot data = snapshot.execute(status -> {
            requireAdmin(adminId);
            var row = queries.detail(id).orElseThrow(() -> new BusinessException(SettlementErrorCode.SETTLEMENT_NOT_FOUND));
            return new DetailSnapshot(row.sellerId(), row.entry(),
                    Page.of(queries.sales(null, id, SettlementRead.offset(salePage))),
                    Page.of(queries.events(id, SettlementRead.offset(eventPage))));
        });
        PayoutAccountView account = null;
        boolean unavailable = false;
        if (data.entry().creator() != null) {
            try {
                account = accounts.find(data.sellerId()).orElse(null);
            } catch (BusinessException e) {
                if (e.getErrorCode() != CreatorErrorCode.PAYOUT_ACCOUNT_UNAVAILABLE) throw e;
                unavailable = true;
            }
        }
        Entry result = data.entry();
        if (account != null) {
            var now = OffsetDateTime.now(clock);
            var changed = account.updatedAt();
            var warnings = new Warnings(result.warnings().suspended(),
                    changed.isAfter(now.minusDays(7)) && !changed.isAfter(now) ? changed : null,
                    result.warnings().pendingRefunds());
            result = new Entry(result.id(), result.requestedAt(), result.periodFrom(), result.periodTo(), result.salesCount(),
                    result.salesAmount(), result.fee(), result.preTaxAmount(), result.status(), result.paidAt(), result.holdReason(),
                    result.releasable(), result.creator(), warnings);
        }
        return new Detail(result, account, unavailable, data.sales(), data.events());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Accrual> accruals(long adminId, int page) {
        requireAdmin(adminId);
        return Page.of(queries.accruals(null, nextCutoff(), SettlementRead.offset(page)));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public SellerSales sellerSales(long adminId, UUID id, SellerSalesHistory.Unit unit, int page, int salePage) {
        requireAdmin(adminId);
        long sellerId = queries.sellerId(id).orElseThrow(() -> new BusinessException(SettlementErrorCode.SETTLEMENT_CREATOR_NOT_FOUND));
        var history = sales.sellerHistory(sellerId, unit, SettlementRead.offset(page), SettlementRead.PAGE_SIZE + 1);
        var rows = history.rows().stream().limit(SettlementRead.PAGE_SIZE)
                .map(row -> new SalesPeriod(row.from(), row.to(), row.amounts())).toList();
        return new SellerSales(rows, history.total(), history.rows().size() > SettlementRead.PAGE_SIZE,
                Page.of(queries.sales(sellerId, null, SettlementRead.offset(salePage))));
    }

    private OffsetDateTime nextCutoff() {
        return YearMonth.now(clock.withZone(zone)).plusMonths(1).atDay(1).atStartOfDay(zone).toOffsetDateTime();
    }

    private void requireAdmin(long adminId) {
        if (!admins.isActive(adminId)) throw new BusinessException(CommonErrorCode.FORBIDDEN);
    }

    private record DetailSnapshot(long sellerId, Entry entry, Page<Sale> sales, Page<Event> events) {}
}
