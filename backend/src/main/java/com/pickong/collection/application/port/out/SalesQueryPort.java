package com.pickong.collection.application.port.out;

import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.DailySales;
import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesIssue;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.collection.application.dto.SalesSlice;
import com.pickong.collection.application.dto.SellerSalesRow;
import com.pickong.collection.application.dto.SellerSalesHistory;
import java.time.Instant;
import java.util.List;

/** {@code from}은 포함, {@code to}는 제외. 한국 시간 하루의 시작 시각. */
public interface SalesQueryPort {
    SalesAmounts amounts(Instant from, Instant to);

    List<DailySales> daily(Instant from, Instant to);

    SalesSlice<CollectionSalesRow> collections(Instant from, Instant to, int limit, int offset);

    SalesSlice<SellerSalesRow> sellers(Instant from, Instant to, int limit, int offset);

    SalesSlice<SalesLedgerLine> ledger(Instant from, Instant to, String type, int limit, int offset);

    List<SalesAmounts> months(Instant from, Instant to, int lastMonth);

    List<SalesIssue> issues();

    SellerSalesHistory sellerHistory(long sellerId, SellerSalesHistory.Unit unit, int offset, int limit);
}
