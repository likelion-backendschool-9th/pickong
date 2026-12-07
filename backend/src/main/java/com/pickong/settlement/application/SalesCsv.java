package com.pickong.settlement.application;

import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.settlement.application.dto.AdminSalesStatement;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** 엑셀에서 한글이 깨지지 않게 BOM을 붙이고, 수식으로 읽힐 수 있는 글자는 따옴표 안에 넣습니다. */
public final class SalesCsv {
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(KOREA);

    private SalesCsv() {
    }

    public static String ledger(List<SalesLedgerLine> lines) {
        List<String> rows = new ArrayList<>();
        rows.add("구분,일시(한국 시간),구매 ID,주문번호,컬렉션,판매자,결제 수단,금액,수수료율,크리에이터 몫,회사 매출");
        for (SalesLedgerLine line : lines) {
            rows.add(String.join(",",
                    "SALE".equals(line.type()) ? "판매" : "환불",
                    TIME.format(line.occurredAt()),
                    line.purchaseId(),
                    text(line.orderId()),
                    text(line.collectionTitle()),
                    text(line.sellerUsername() == null ? "탈퇴한 사용자" : line.sellerUsername()),
                    text(line.method() == null ? "" : line.method()),
                    Long.toString(line.amount()),
                    line.feeRate().toPlainString(),
                    Long.toString(line.creatorShare()),
                    Long.toString(line.fee())));
        }
        return body(rows);
    }

    public static String statement(AdminSalesStatement statement) {
        List<String> rows = new ArrayList<>();
        rows.add("월,판매 건수,총 거래액,환불 건수,환불액,순 거래액,판매 수수료,환불 수수료,크리에이터 몫,회사 매출");
        for (AdminSalesStatement.Month month : statement.months()) {
            rows.add(line(month.closed() ? month.month() : month.month() + " (진행 중)", month.amounts()));
        }
        rows.add(line("연간 합계", statement.total()));
        rows.add("집계 시각(UTC)," + statement.generatedAt());
        rows.add(text("부가세, PG 수수료, 원천징수를 계산하지 않은 금액"));
        return body(rows);
    }

    private static String line(String label, SalesAmounts amounts) {
        return String.join(",", label, Long.toString(amounts.salesCount()), Long.toString(amounts.gross()),
                Long.toString(amounts.refundCount()), Long.toString(amounts.refund()), Long.toString(amounts.net()),
                Long.toString(amounts.fee()), Long.toString(amounts.refundedFee()), Long.toString(amounts.creatorShare()),
                Long.toString(amounts.netFee()));
    }

    static String text(String value) {
        String raw = value;
        if (!raw.isEmpty() && "=+-@\t\r".indexOf(raw.charAt(0)) >= 0) {
            raw = "'" + raw;
        }
        return "\"" + raw.replace("\"", "\"\"") + "\"";
    }

    private static String body(List<String> rows) {
        return "\uFEFF" + String.join("\r\n", rows) + "\r\n";
    }
}
