package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.DailySales;
import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesIssue;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.collection.application.dto.SalesSlice;
import com.pickong.collection.application.dto.SellerSalesRow;
import com.pickong.collection.application.dto.SellerSalesHistory;
import java.time.LocalDate;
import java.util.List;

/** 구매 원장 조회. 권한과 감사 기록은 호출하는 모듈이 맡음. */
public interface SalesQueryUseCase {
    SalesAmounts amounts(LocalDate from, LocalDate to);

    List<DailySales> daily(LocalDate from, LocalDate to);

    SalesSlice<CollectionSalesRow> collections(LocalDate from, LocalDate to, int limit, int offset);

    SalesSlice<SellerSalesRow> sellers(LocalDate from, LocalDate to, int limit, int offset);

    SalesSlice<SalesLedgerLine> ledger(LocalDate from, LocalDate to, String type, int limit, int offset);

    List<SalesAmounts> months(int year, int lastMonth);

    List<SalesIssue> issues();

    SellerSalesHistory sellerHistory(long sellerId, SellerSalesHistory.Unit unit, int offset, int limit);
}
