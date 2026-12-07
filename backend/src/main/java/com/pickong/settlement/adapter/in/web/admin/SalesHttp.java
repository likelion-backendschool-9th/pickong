package com.pickong.settlement.adapter.in.web.admin;

import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.DailySales;
import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesIssue;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.collection.application.dto.SalesSlice;
import com.pickong.collection.application.dto.SellerSalesRow;
import com.pickong.settlement.application.dto.AdminSalesGroupPage;
import com.pickong.settlement.application.dto.AdminSalesReport;
import com.pickong.settlement.application.dto.AdminSalesStatement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

final class SalesHttp {
    private static final int PAGE_SIZE = 20;

    private SalesHttp() {
    }

    static Report report(AdminSalesReport report) {
        return new Report(report.from(), report.to(), report.generatedAt(), amounts(report.summary()), amounts(report.previous()),
                report.daily().stream().map(SalesHttp::daily).toList(),
                report.collections().stream().map(SalesHttp::collection).toList(),
                report.sellers().stream().map(SalesHttp::seller).toList(), report.issues());
    }

    static LedgerPage ledger(SalesSlice<SalesLedgerLine> page, int pageNumber) {
        return new LedgerPage(page.items().stream().map(SalesHttp::ledgerLine).toList(), page.total(), hasNext(page, pageNumber));
    }

    static GroupPage<CollectionSales> collections(AdminSalesGroupPage<CollectionSalesRow> page, int pageNumber) {
        return new GroupPage<>(page.page().items().stream().map(SalesHttp::collection).toList(), page.page().total(),
                hasNext(page.page(), pageNumber), amounts(page.totals()));
    }

    static GroupPage<SellerSales> sellers(AdminSalesGroupPage<SellerSalesRow> page, int pageNumber) {
        return new GroupPage<>(page.page().items().stream().map(SalesHttp::seller).toList(), page.page().total(),
                hasNext(page.page(), pageNumber), amounts(page.totals()));
    }

    static Statement statement(AdminSalesStatement statement) {
        return new Statement(statement.year(), statement.generatedAt(),
                statement.months().stream().map(month -> new Monthly(month.month(), month.closed(), amounts(month.amounts()))).toList(),
                amounts(statement.total()));
    }

    private static boolean hasNext(SalesSlice<?> page, int pageNumber) {
        return (long) pageNumber * PAGE_SIZE + page.items().size() < page.total();
    }

    private static Amounts amounts(SalesAmounts amounts) {
        return new Amounts(amounts.salesCount(), amounts.gross(), amounts.refundCount(), amounts.refund(), amounts.net(),
                amounts.fee(), amounts.refundedFee(), amounts.netFee(), amounts.creatorShare());
    }

    private static Daily daily(DailySales day) {
        Amounts amounts = amounts(day.amounts());
        return new Daily(day.date(), amounts.salesCount(), amounts.gross(), amounts.refundCount(), amounts.refund(), amounts.net(),
                amounts.fee(), amounts.refundedFee(), amounts.netFee(), amounts.creatorShare());
    }

    private static CollectionSales collection(CollectionSalesRow row) {
        Amounts amounts = amounts(row.amounts());
        return new CollectionSales(row.collectionId(), row.title(), row.sellerUsername(), amounts.salesCount(), amounts.gross(),
                amounts.refundCount(), amounts.refund(), amounts.net(), amounts.fee(), amounts.refundedFee(), amounts.netFee(),
                amounts.creatorShare());
    }

    private static SellerSales seller(SellerSalesRow row) {
        Amounts amounts = amounts(row.amounts());
        return new SellerSales(row.sellerId(), row.sellerUsername(), amounts.salesCount(), amounts.gross(), amounts.refundCount(),
                amounts.refund(), amounts.net(), amounts.fee(), amounts.refundedFee(), amounts.netFee(), amounts.creatorShare());
    }

    private static Ledger ledgerLine(SalesLedgerLine line) {
        return new Ledger(line.type(), line.occurredAt(), line.purchaseId(), line.orderId(), line.collectionTitle(),
                line.sellerUsername(), line.method(), line.amount(), line.feeRate(), line.fee(), line.creatorShare());
    }

    record Amounts(long salesCount, long gross, long refundCount, long refund, long net, long fee, long refundedFee,
            long netFee, long creatorShare) {
    }

    record Daily(LocalDate date, long salesCount, long gross, long refundCount, long refund, long net, long fee,
            long refundedFee, long netFee, long creatorShare) {
    }

    record CollectionSales(String collectionId, String title, String sellerUsername, long salesCount, long gross,
            long refundCount, long refund, long net, long fee, long refundedFee, long netFee, long creatorShare) {
    }

    record SellerSales(String sellerId, String sellerUsername, long salesCount, long gross, long refundCount, long refund,
            long net, long fee, long refundedFee, long netFee, long creatorShare) {
    }

    record Report(LocalDate from, LocalDate to, OffsetDateTime generatedAt, Amounts summary, Amounts previous, List<Daily> daily,
            List<CollectionSales> collections, List<SellerSales> sellers, List<SalesIssue> issues) {
    }

    record Ledger(String type, OffsetDateTime occurredAt, String purchaseId, String orderId, String collectionTitle,
            String sellerUsername, String method, long amount, BigDecimal feeRate, long fee, long creatorShare) {
    }

    record LedgerPage(List<Ledger> items, long total, boolean hasNext) {
    }

    record GroupPage<T>(List<T> items, long total, boolean hasNext, Amounts totals) {
    }

    record Monthly(String month, boolean closed, long salesCount, long gross, long refundCount, long refund, long net, long fee,
            long refundedFee, long netFee, long creatorShare) {
        Monthly(String month, boolean closed, Amounts amounts) {
            this(month, closed, amounts.salesCount(), amounts.gross(), amounts.refundCount(), amounts.refund(), amounts.net(),
                    amounts.fee(), amounts.refundedFee(), amounts.netFee(), amounts.creatorShare());
        }
    }

    record Statement(int year, OffsetDateTime generatedAt, List<Monthly> months, Amounts total) {
    }
}
