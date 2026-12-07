package com.pickong.collection.adapter.out.persistence.query;

import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.DailySales;
import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesIssue;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.collection.application.dto.SalesSlice;
import com.pickong.collection.application.dto.SellerSalesRow;
import com.pickong.collection.application.port.out.SalesQueryPort;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 매출 줄은 collection_purchases입니다. 주문번호와 결제 수단, 확인 필요 결제는 연결된 payments 행만 읽습니다.
 * 삭제되거나 숨겨진 컬렉션과 탈퇴한 판매자도 빼지 않습니다.
 */
@Repository
public class SalesQueryAdapter implements SalesQueryPort {
    private static final String LINES = """
            SELECT line_type, occurred_at, sale_date, purchase_id, order_id, collection_public_id, title,
                   seller_public_id, seller_username, method, amount, fee_rate, fee, share
              FROM (
                SELECT 'SALE' AS line_type, cp.created_at AS occurred_at,
                       (cp.created_at AT TIME ZONE 'Asia/Seoul')::date AS sale_date,
                       cp.id AS purchase_id, pay.order_id, c.public_id::text AS collection_public_id, c.title,
                       u.public_id::text AS seller_public_id,
                       CASE WHEN u.status = 'WITHDRAWN' OR u.deleted_at IS NOT NULL THEN NULL ELSE u.username END AS seller_username,
                       pay.method, cp.amount AS amount, cp.fee_rate, cp.fee_amount AS fee,
                       (cp.amount - cp.fee_amount) AS share
                  FROM collection_purchases cp
                  JOIN payments pay ON pay.id = cp.payment_id
                  JOIN collections c ON c.id = cp.collection_id
                  JOIN users u ON u.id = cp.seller_id
                UNION ALL
                SELECT 'REFUND', cp.updated_at,
                       (cp.updated_at AT TIME ZONE 'Asia/Seoul')::date,
                       cp.id, pay.order_id, c.public_id::text, c.title, u.public_id::text,
                       CASE WHEN u.status = 'WITHDRAWN' OR u.deleted_at IS NOT NULL THEN NULL ELSE u.username END,
                       pay.method, -cp.amount, cp.fee_rate, -cp.fee_amount, -(cp.amount - cp.fee_amount)
                  FROM collection_purchases cp
                  JOIN payments pay ON pay.id = cp.payment_id
                  JOIN collections c ON c.id = cp.collection_id
                  JOIN users u ON u.id = cp.seller_id
                 WHERE cp.status = 'REFUNDED'
              ) sales_lines
            """;

    private static final String AMOUNT_COLUMNS = """
            count(*) FILTER (WHERE line_type = 'SALE') AS sales_count,
            coalesce(sum(amount) FILTER (WHERE line_type = 'SALE'), 0) AS gross,
            count(*) FILTER (WHERE line_type = 'REFUND') AS refund_count,
            coalesce(sum(-amount) FILTER (WHERE line_type = 'REFUND'), 0) AS refund,
            coalesce(sum(amount), 0) AS net,
            coalesce(sum(fee) FILTER (WHERE line_type = 'SALE'), 0) AS fee,
            coalesce(sum(-fee) FILTER (WHERE line_type = 'REFUND'), 0) AS refunded_fee,
            coalesce(sum(fee), 0) AS net_fee,
            coalesce(sum(share), 0) AS creator_share
            """;

    private final JdbcTemplate jdbc;

    public SalesQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public SalesAmounts amounts(LocalDate from, LocalDate to) {
        return jdbc.queryForObject("""
                SELECT %s FROM (%s) lines WHERE sale_date BETWEEN ? AND ?
                """.formatted(AMOUNT_COLUMNS, LINES), (rs, row) -> amounts(rs), date(from), date(to));
    }

    @Override
    public List<DailySales> daily(LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT d.day::date AS sale_date, %s
                  FROM generate_series(CAST(? AS date), CAST(? AS date), INTERVAL '1 day') AS d(day)
                  LEFT JOIN (%s) lines ON lines.sale_date = d.day::date
                 GROUP BY d.day
                 ORDER BY d.day
                """.formatted(AMOUNT_COLUMNS, LINES), (rs, row) -> new DailySales(rs.getDate("sale_date").toLocalDate(), amounts(rs)),
                date(from), date(to));
    }

    @Override
    public SalesSlice<CollectionSalesRow> collections(LocalDate from, LocalDate to, int limit, int offset) {
        Long total = jdbc.queryForObject("""
                SELECT count(*) FROM (
                    SELECT collection_public_id, seller_public_id FROM (%s) lines
                     WHERE sale_date BETWEEN ? AND ?
                     GROUP BY collection_public_id, seller_public_id
                ) groups
                """.formatted(LINES), Long.class, date(from), date(to));
        List<CollectionSalesRow> items = jdbc.query("""
                SELECT collection_public_id, max(title) AS title, max(seller_username) AS seller_username, %s
                  FROM (%s) lines
                 WHERE sale_date BETWEEN ? AND ?
                 GROUP BY collection_public_id, seller_public_id
                 ORDER BY net DESC, collection_public_id
                 LIMIT ? OFFSET ?
                """.formatted(AMOUNT_COLUMNS, LINES), (rs, row) -> new CollectionSalesRow(
                rs.getString("collection_public_id"), rs.getString("title"), rs.getString("seller_username"), amounts(rs)),
                date(from), date(to), limit, offset);
        return new SalesSlice<>(items, total == null ? 0 : total);
    }

    @Override
    public SalesSlice<SellerSalesRow> sellers(LocalDate from, LocalDate to, int limit, int offset) {
        Long total = jdbc.queryForObject("""
                SELECT count(*) FROM (
                    SELECT seller_public_id FROM (%s) lines
                     WHERE sale_date BETWEEN ? AND ?
                     GROUP BY seller_public_id
                ) groups
                """.formatted(LINES), Long.class, date(from), date(to));
        List<SellerSalesRow> items = jdbc.query("""
                SELECT seller_public_id, max(seller_username) AS seller_username, %s
                  FROM (%s) lines
                 WHERE sale_date BETWEEN ? AND ?
                 GROUP BY seller_public_id
                 ORDER BY net DESC, seller_public_id
                 LIMIT ? OFFSET ?
                """.formatted(AMOUNT_COLUMNS, LINES), (rs, row) -> new SellerSalesRow(
                rs.getString("seller_public_id"), rs.getString("seller_username"), amounts(rs)),
                date(from), date(to), limit, offset);
        return new SalesSlice<>(items, total == null ? 0 : total);
    }

    @Override
    public SalesSlice<SalesLedgerLine> ledger(LocalDate from, LocalDate to, String type, int limit, int offset) {
        Long total = jdbc.queryForObject("""
                SELECT count(*) FROM (%s) lines
                 WHERE sale_date BETWEEN ? AND ? AND (? = '' OR line_type = ?)
                """.formatted(LINES), Long.class, date(from), date(to), type, type);
        List<SalesLedgerLine> items = jdbc.query("""
                SELECT * FROM (%s) lines
                 WHERE sale_date BETWEEN ? AND ? AND (? = '' OR line_type = ?)
                 ORDER BY occurred_at DESC, purchase_id DESC, line_type DESC
                 LIMIT ? OFFSET ?
                """.formatted(LINES), (rs, row) -> line(rs), date(from), date(to), type, type, limit, offset);
        return new SalesSlice<>(items, total == null ? 0 : total);
    }

    @Override
    public List<SalesAmounts> months(int year, int lastMonth) {
        List<SalesAmounts> months = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            months.add(SalesAmounts.zero());
        }
        jdbc.query("""
                SELECT EXTRACT(MONTH FROM sale_date)::int AS month, %s
                  FROM (%s) lines
                 WHERE sale_date >= make_date(?, 1, 1)
                   AND sale_date < (make_date(?, ?, 1) + INTERVAL '1 month')::date
                 GROUP BY EXTRACT(MONTH FROM sale_date)
                """.formatted(AMOUNT_COLUMNS, LINES), (org.springframework.jdbc.core.RowCallbackHandler) rs ->
                months.set(rs.getInt("month") - 1, amounts(rs)), year, year, lastMonth);
        return List.copyOf(months.subList(0, lastMonth));
    }

    @Override
    public List<SalesIssue> issues() {
        List<SalesIssue> issues = new ArrayList<>();
        jdbc.query("""
                SELECT pay.order_id, pay.amount, pay.updated_at, pay.failed_code, pay.status,
                       (cp.id IS NOT NULL) AS has_purchase,
                       (cp.id IS NOT NULL AND cp.amount <> pay.amount) AS amount_differs
                  FROM payments pay
                  LEFT JOIN collection_purchases cp ON cp.payment_id = pay.id
                 WHERE pay.purpose = 'COLLECTION' AND pay.status IN ('APPROVING', 'APPROVED')
                   AND (pay.status = 'APPROVING'
                     OR pay.failed_code IN ('CANCEL_NOT_FULL', 'PG_RESPONSE_MISMATCH', 'INQUIRY_MISMATCH', 'WEBHOOK_INQUIRY_MISMATCH')
                     OR cp.id IS NULL
                     OR cp.amount <> pay.amount)
                 ORDER BY pay.updated_at DESC, pay.order_id
                """, (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
            String type = issueType(rs.getString("status"), rs.getString("failed_code"), rs.getBoolean("has_purchase"),
                    rs.getBoolean("amount_differs"));
            if (type != null) {
                issues.add(new SalesIssue(type, rs.getString("order_id"), rs.getLong("amount"),
                        rs.getObject("updated_at", OffsetDateTime.class), rs.getString("failed_code")));
            }
        });
        return List.copyOf(issues);
    }

    /**
     * APPROVING이면서 불일치 코드가 없으면 STUCK_APPROVING입니다.
     * CANCEL_NOT_FULL과 PG_RESPONSE_MISMATCH는 PG_MISMATCH, 조회 식별 불일치와 금액 차이는 AMOUNT_MISMATCH,
     * 승인됐는데 구매 행이 없으면 MISSING_PURCHASE입니다.
     */
    static String issueType(String status, String code, boolean hasPurchase, boolean amountDiffers) {
        if ("CANCEL_NOT_FULL".equals(code) || "PG_RESPONSE_MISMATCH".equals(code)) {
            return "PG_MISMATCH";
        }
        if ("INQUIRY_MISMATCH".equals(code) || "WEBHOOK_INQUIRY_MISMATCH".equals(code) || amountDiffers) {
            return "AMOUNT_MISMATCH";
        }
        if ("APPROVING".equals(status)) {
            return "STUCK_APPROVING";
        }
        if ("APPROVED".equals(status) && !hasPurchase) {
            return "MISSING_PURCHASE";
        }
        return null;
    }

    private static SalesLedgerLine line(ResultSet rs) throws SQLException {
        return new SalesLedgerLine(rs.getString("line_type"), rs.getObject("occurred_at", OffsetDateTime.class),
                Long.toString(rs.getLong("purchase_id")), rs.getString("order_id"), rs.getString("title"),
                rs.getString("seller_username"), rs.getString("method"), rs.getLong("amount"), rs.getBigDecimal("fee_rate"),
                rs.getLong("fee"), rs.getLong("share"));
    }

    private static SalesAmounts amounts(ResultSet rs) throws SQLException {
        return new SalesAmounts(rs.getLong("sales_count"), rs.getLong("gross"), rs.getLong("refund_count"), rs.getLong("refund"),
                rs.getLong("net"), rs.getLong("fee"), rs.getLong("refunded_fee"), rs.getLong("net_fee"), rs.getLong("creator_share"));
    }

    private static Date date(LocalDate day) {
        return Date.valueOf(day);
    }
}
