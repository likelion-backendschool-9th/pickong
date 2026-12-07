package com.pickong.collection.application.port.out;

import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.DailySales;
import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesIssue;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.collection.application.dto.SalesSlice;
import com.pickong.collection.application.dto.SellerSalesRow;
import java.time.LocalDate;
import java.util.List;

public interface SalesQueryPort {
    SalesAmounts amounts(LocalDate from, LocalDate to);

    List<DailySales> daily(LocalDate from, LocalDate to);

    SalesSlice<CollectionSalesRow> collections(LocalDate from, LocalDate to, int limit, int offset);

    SalesSlice<SellerSalesRow> sellers(LocalDate from, LocalDate to, int limit, int offset);

    SalesSlice<SalesLedgerLine> ledger(LocalDate from, LocalDate to, String type, int limit, int offset);

    List<SalesAmounts> months(int year, int lastMonth);

    List<SalesIssue> issues();
}
