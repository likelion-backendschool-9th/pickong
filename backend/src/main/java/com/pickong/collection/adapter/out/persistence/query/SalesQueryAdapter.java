package com.pickong.collection.adapter.out.persistence.query;

import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.DailySales;
import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesIssue;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.collection.application.dto.SalesSlice;
import com.pickong.collection.application.dto.SellerSalesRow;
import com.pickong.collection.application.dto.SellerSalesHistory;
import com.pickong.collection.application.port.out.SalesQueryPort;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 매출 줄은 collection_purchases임. 주문번호와 결제 수단, 확인 필요 결제는 연결된 payments 행만 읽음.
 * 환불 시각은 refunds.completed_at임. 구매 행 updated_at은 정산 연결로 바뀔 수 있어 쓰지 않음.
 * 기간은 시각 컬럼에 바로 걸어 created_at, completed_at 인덱스를 탐.
 * 삭제되거나 숨겨진 컬렉션과 탈퇴한 판매자도 빼지 않음.
 */
@Repository
public class SalesQueryAdapter implements SalesQueryPort {
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    /** 판매는 created_at, 환불은 completed_at. 각 자리의 인자는 시작(포함), 끝(제외) */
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
                 WHERE cp.created_at >= ? AND cp.created_at < ?
                UNION ALL
                SELECT 'REFUND', rf.completed_at,
                       (rf.completed_at AT TIME ZONE 'Asia/Seoul')::date,
                       cp.id, pay.order_id, c.public_id::text, c.title, u.public_id::text,
                       CASE WHEN u.status = 'WITHDRAWN' OR u.deleted_at IS NOT NULL THEN NULL ELSE u.username END,
                       pay.method, -cp.amount, cp.fee_rate, -cp.fee_amount, -(cp.amount - cp.fee_amount)
                  FROM collection_purchases cp
                  JOIN refunds rf ON rf.payment_id = cp.payment_id AND rf.status = 'COMPLETED'
                  JOIN payments pay ON pay.id = cp.payment_id
                  JOIN collections c ON c.id = cp.collection_id
                  JOIN users u ON u.id = cp.seller_id
                 WHERE cp.status = 'REFUNDED'
                   AND rf.completed_at >= ? AND rf.completed_at < ?
              ) sales_lines
            """;

    private static final String SELLER_LINES = LINES
            .replace("cp.created_at >= ? AND cp.created_at < ?", "cp.seller_id = ?")
            .replace("rf.completed_at >= ? AND rf.completed_at < ?", "cp.seller_id = ? AND rf.completed_at IS NOT NULL");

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
    public SalesAmounts amounts(Instant from, Instant to) {
        return jdbc.queryForObject("""
                SELECT %s FROM (%s) lines
                """.formatted(AMOUNT_COLUMNS, LINES), (rs, row) -> amounts(rs), bounds(from, to));
    }

    @Override
    public SellerSalesHistory sellerHistory(long sellerId, SellerSalesHistory.Unit unit, int offset, int limit) {
        var total = jdbc.queryForObject("SELECT " + AMOUNT_COLUMNS + " FROM (" + SELLER_LINES + ") lines",
                (rs, row) -> amounts(rs), sellerId, sellerId);
        var periods = jdbc.query("""
                SELECT date_trunc(?, sale_date::timestamp)::date AS period_start, %s
                  FROM (%s) lines GROUP BY period_start ORDER BY period_start DESC LIMIT ? OFFSET ?
                """.formatted(AMOUNT_COLUMNS, SELLER_LINES), (rs, row) -> {
            LocalDate from = rs.getObject("period_start", LocalDate.class);
            LocalDate to = switch (unit) {
                case DAY -> from;
                case WEEK -> from.plusDays(6);
                case MONTH -> from.withDayOfMonth(from.lengthOfMonth());
            };
            return new SellerSalesHistory.Period(from, to, amounts(rs));
        }, unit.name().toLowerCase(java.util.Locale.ROOT), sellerId, sellerId, limit, offset);
        return new SellerSalesHistory(periods, total);
    }

    @Override
    public List<DailySales> daily(Instant from, Instant to) {
        LocalDate first = LocalDate.ofInstant(from, KOREA);
        LocalDate last = LocalDate.ofInstant(to, KOREA).minusDays(1);
        return jdbc.query("""
                SELECT d.day::date AS sale_date, %s
                  FROM generate_series(CAST(? AS date), CAST(? AS date), INTERVAL '1 day') AS d(day)
                  LEFT JOIN (%s) lines ON lines.sale_date = d.day::date
                 GROUP BY d.day
                 ORDER BY d.day
                """.formatted(AMOUNT_COLUMNS, LINES), (rs, row) -> new DailySales(rs.getDate("sale_date").toLocalDate(), amounts(rs)),
                args(new Object[] {date(first), date(last)}, bounds(from, to)));
    }

    @Override
    public SalesSlice<CollectionSalesRow> collections(Instant from, Instant to, int limit, int offset) {
        Long total = jdbc.queryForObject("""
                SELECT count(*) FROM (
                    SELECT collection_public_id, seller_public_id FROM (%s) lines
                     GROUP BY collection_public_id, seller_public_id
                ) groups
                """.formatted(LINES), Long.class, bounds(from, to));
        List<CollectionSalesRow> items = jdbc.query("""
                SELECT collection_public_id, max(title) AS title, max(seller_username) AS seller_username, %s
                  FROM (%s) lines
                 GROUP BY collection_public_id, seller_public_id
                 ORDER BY net DESC, collection_public_id
                 LIMIT ? OFFSET ?
                """.formatted(AMOUNT_COLUMNS, LINES), (rs, row) -> new CollectionSalesRow(
                rs.getString("collection_public_id"), rs.getString("title"), rs.getString("seller_username"), amounts(rs)),
                args(bounds(from, to), limit, offset));
        return new SalesSlice<>(items, total == null ? 0 : total);
    }

    @Override
    public SalesSlice<SellerSalesRow> sellers(Instant from, Instant to, int limit, int offset) {
        Long total = jdbc.queryForObject("""
                SELECT count(*) FROM (
                    SELECT seller_public_id FROM (%s) lines
                     GROUP BY seller_public_id
                ) groups
                """.formatted(LINES), Long.class, bounds(from, to));
        List<SellerSalesRow> items = jdbc.query("""
                SELECT seller_public_id, max(seller_username) AS seller_username, %s
                  FROM (%s) lines
                 GROUP BY seller_public_id
                 ORDER BY net DESC, seller_public_id
                 LIMIT ? OFFSET ?
                """.formatted(AMOUNT_COLUMNS, LINES), (rs, row) -> new SellerSalesRow(
                rs.getString("seller_public_id"), rs.getString("seller_username"), amounts(rs)),
                args(bounds(from, to), limit, offset));
        return new SalesSlice<>(items, total == null ? 0 : total);
    }

    @Override
    public SalesSlice<SalesLedgerLine> ledger(Instant from, Instant to, String type, int limit, int offset) {
        Long total = jdbc.queryForObject("""
                SELECT count(*) FROM (%s) lines
                 WHERE (? = '' OR line_type = ?)
                """.formatted(LINES), Long.class, args(bounds(from, to), type, type));
        List<SalesLedgerLine> items = jdbc.query("""
                SELECT * FROM (%s) lines
                 WHERE (? = '' OR line_type = ?)
                 ORDER BY occurred_at DESC, purchase_id DESC, line_type DESC
                 LIMIT ? OFFSET ?
                """.formatted(LINES), (rs, row) -> line(rs), args(bounds(from, to), type, type, limit, offset));
        return new SalesSlice<>(items, total == null ? 0 : total);
    }

    @Override
    public List<SalesAmounts> months(Instant from, Instant to, int lastMonth) {
        List<SalesAmounts> months = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            months.add(SalesAmounts.zero());
        }
        jdbc.query("""
                SELECT EXTRACT(MONTH FROM sale_date)::int AS month, %s
                  FROM (%s) lines
                 GROUP BY EXTRACT(MONTH FROM sale_date)
                """.formatted(AMOUNT_COLUMNS, LINES), (org.springframework.jdbc.core.RowCallbackHandler) rs ->
                months.set(rs.getInt("month") - 1, amounts(rs)), bounds(from, to));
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
     * APPROVING이면서 불일치 코드가 없으면 STUCK_APPROVING임.
     * CANCEL_NOT_FULL과 PG_RESPONSE_MISMATCH는 PG_MISMATCH, 조회 식별 불일치와 금액 차이는 AMOUNT_MISMATCH,
     * 승인됐는데 구매 행이 없으면 MISSING_PURCHASE임.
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

    /** 판매 구간과 환불 구간에 같은 시작, 끝을 넣음 */
    private static Object[] bounds(Instant from, Instant to) {
        OffsetDateTime start = OffsetDateTime.ofInstant(from, ZoneOffset.UTC);
        OffsetDateTime end = OffsetDateTime.ofInstant(to, ZoneOffset.UTC);
        return new Object[] {start, end, start, end};
    }

    private static Object[] args(Object[] head, Object... tail) {
        Object[] all = Arrays.copyOf(head, head.length + tail.length);
        System.arraycopy(tail, 0, all, head.length, tail.length);
        return all;
    }
}
