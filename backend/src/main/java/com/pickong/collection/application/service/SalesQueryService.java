package com.pickong.collection.application.service;

import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.DailySales;
import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesIssue;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.collection.application.dto.SalesSlice;
import com.pickong.collection.application.dto.SellerSalesRow;
import com.pickong.collection.application.dto.SellerSalesHistory;
import com.pickong.collection.application.port.in.SalesQueryUseCase;
import com.pickong.collection.application.port.out.SalesQueryPort;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SalesQueryService implements SalesQueryUseCase {
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final SalesQueryPort sales;

    public SalesQueryService(SalesQueryPort sales) {
        this.sales = sales;
    }

    @Override
    public SalesAmounts amounts(LocalDate from, LocalDate to) {
        return sales.amounts(start(from), start(to.plusDays(1)));
    }

    @Override
    public List<DailySales> daily(LocalDate from, LocalDate to) {
        return sales.daily(start(from), start(to.plusDays(1)));
    }

    @Override
    public SalesSlice<CollectionSalesRow> collections(LocalDate from, LocalDate to, int limit, int offset) {
        return sales.collections(start(from), start(to.plusDays(1)), limit, offset);
    }

    @Override
    public SalesSlice<SellerSalesRow> sellers(LocalDate from, LocalDate to, int limit, int offset) {
        return sales.sellers(start(from), start(to.plusDays(1)), limit, offset);
    }

    @Override
    public SalesSlice<SalesLedgerLine> ledger(LocalDate from, LocalDate to, String type, int limit, int offset) {
        return sales.ledger(start(from), start(to.plusDays(1)), type, limit, offset);
    }

    @Override
    public List<SalesAmounts> months(int year, int lastMonth) {
        LocalDate from = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year, lastMonth, 1).plusMonths(1);
        return sales.months(start(from), start(end), lastMonth);
    }

    /** 그 날 0시(한국 시간). 끝 시각은 다음 날 0시라 마지막 날을 포함함 */
    private static Instant start(LocalDate day) {
        return day.atStartOfDay(KOREA).toInstant();
    }

    @Override
    public List<SalesIssue> issues() {
        return sales.issues();
    }
    @Override
    public SellerSalesHistory sellerHistory(long sellerId, SellerSalesHistory.Unit unit, int offset, int limit) {
        return sales.sellerHistory(sellerId, unit, offset, limit);
    }
}
