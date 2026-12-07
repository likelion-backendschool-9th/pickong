package com.pickong.settlement.application.port.in;

import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.collection.application.dto.SalesSlice;
import com.pickong.collection.application.dto.SellerSalesRow;
import com.pickong.settlement.application.dto.AdminSalesGroupPage;
import com.pickong.settlement.application.dto.AdminSalesReport;
import com.pickong.settlement.application.dto.AdminSalesStatement;
import java.time.LocalDate;

/** 회사 매출 조회. 정산 마감과 지급은 다루지 않습니다. */
public interface AdminSalesUseCase {
    AdminSalesReport report(long adminId, LocalDate from, LocalDate to);

    SalesSlice<SalesLedgerLine> ledger(long adminId, LocalDate from, LocalDate to, String type, int page);

    AdminSalesGroupPage<CollectionSalesRow> collections(long adminId, LocalDate from, LocalDate to, int page);

    AdminSalesGroupPage<SellerSalesRow> sellers(long adminId, LocalDate from, LocalDate to, int page);

    AdminSalesStatement statement(long adminId, int year);

    String ledgerCsv(long adminId, LocalDate from, LocalDate to);

    String statementCsv(long adminId, int year);
}
