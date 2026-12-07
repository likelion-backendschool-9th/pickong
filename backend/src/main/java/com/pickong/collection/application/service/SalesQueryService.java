package com.pickong.collection.application.service;

import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.DailySales;
import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesIssue;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.collection.application.dto.SalesSlice;
import com.pickong.collection.application.dto.SellerSalesRow;
import com.pickong.collection.application.port.in.SalesQueryUseCase;
import com.pickong.collection.application.port.out.SalesQueryPort;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SalesQueryService implements SalesQueryUseCase {
    private final SalesQueryPort sales;

    public SalesQueryService(SalesQueryPort sales) {
        this.sales = sales;
    }

    @Override
    public SalesAmounts amounts(LocalDate from, LocalDate to) {
        return sales.amounts(from, to);
    }

    @Override
    public List<DailySales> daily(LocalDate from, LocalDate to) {
        return sales.daily(from, to);
    }

    @Override
    public SalesSlice<CollectionSalesRow> collections(LocalDate from, LocalDate to, int limit, int offset) {
        return sales.collections(from, to, limit, offset);
    }

    @Override
    public SalesSlice<SellerSalesRow> sellers(LocalDate from, LocalDate to, int limit, int offset) {
        return sales.sellers(from, to, limit, offset);
    }

    @Override
    public SalesSlice<SalesLedgerLine> ledger(LocalDate from, LocalDate to, String type, int limit, int offset) {
        return sales.ledger(from, to, type, limit, offset);
    }

    @Override
    public List<SalesAmounts> months(int year, int lastMonth) {
        return sales.months(year, lastMonth);
    }

    @Override
    public List<SalesIssue> issues() {
        return sales.issues();
    }
}
