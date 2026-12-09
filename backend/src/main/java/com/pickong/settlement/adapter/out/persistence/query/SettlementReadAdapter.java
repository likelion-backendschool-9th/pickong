package com.pickong.settlement.adapter.out.persistence.query;

import com.pickong.settlement.application.dto.SettlementRead;
import com.pickong.settlement.application.dto.SettlementRead.*;
import com.pickong.settlement.application.port.out.SettlementReadPort;
import com.pickong.settlement.domain.vo.SettlementStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SettlementReadAdapter implements SettlementReadPort {
    private static final String ADJUSTED = """
            EXISTS (SELECT 1 FROM settlement_cancellation_adjustments a
                WHERE a.settlement_id = s.id AND a.disposition = 'PAYOUT_HELD')
            """;
    private static final String ENTRY = """
            SELECT s.*, u.public_id AS user_public_id, u.username, u.display_name, u.profile_image_url,
                   u.deleted_at AS user_deleted, u.status AS user_status, c.status AS creator_status,
                   sale_counts.sale_count, pending.refund_count, hold.reason AS manual_hold,
                   %s AS adjusted
              FROM creator_settlements s
              JOIN users u ON u.id = s.creator_id
              LEFT JOIN creators c ON c.user_id = s.creator_id
              LEFT JOIN LATERAL (SELECT count(*) AS sale_count FROM collection_purchases p
                                   WHERE p.settlement_id = s.id) sale_counts ON true
              LEFT JOIN LATERAL (SELECT count(*) AS refund_count FROM collection_purchases p
                                   JOIN refunds r ON r.payment_id = p.payment_id
                                  WHERE p.seller_id = s.creator_id AND p.status = 'ACTIVE'
                                    AND r.status IN ('REQUESTED', 'PROCESSING', 'CANCEL_UNKNOWN')) pending ON true
              LEFT JOIN LATERAL (SELECT reason FROM settlement_events e
                                  WHERE e.settlement_id = s.id AND e.action = 'HOLD'
                                  ORDER BY e.id DESC LIMIT 1) hold ON true
            """.formatted(ADJUSTED);

    private final JdbcTemplate jdbc;

    public SettlementReadAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long countAwaitingPayout() {
        return jdbc.queryForObject(
                "SELECT count(*) FROM creator_settlements WHERE status IN ('PENDING', 'CONFIRMED')", Long.class);
    }

    @Override
    public List<Entry> list(List<String> statuses, String keyword, int offset) {
        var placeholders = String.join(",", java.util.Collections.nCopies(statuses.size(), "?"));
        var args = new ArrayList<Object>(statuses);
        String query = ENTRY + " WHERE s.status IN (" + placeholders + ")";
        if (!keyword.isEmpty()) {
            String term = keyword.toLowerCase(Locale.ROOT);
            query += """
                     AND u.deleted_at IS NULL AND u.status <> 'WITHDRAWN'
                     AND (strpos(lower(u.username), ?) > 0 OR strpos(lower(u.display_name), ?) > 0)
                    """;
            args.add(term);
            args.add(term);
        }
        args.add(SettlementRead.PAGE_SIZE + 1);
        args.add(offset);
        return jdbc.query(query + """
                 ORDER BY s.period_year DESC, s.period_month DESC, s.id DESC LIMIT ? OFFSET ?
                """, (rs, row) -> entry(rs), args.toArray());
    }

    @Override
    public Optional<DetailRow> detail(long id) {
        return jdbc.query(ENTRY + " WHERE s.id = ?", (rs, row) -> new DetailRow(rs.getLong("creator_id"), entry(rs)), id)
                .stream().findFirst();
    }

    @Override
    public List<Event> events(long id, int offset) {
        return jdbc.query("""
                SELECT * FROM (
                    SELECT 'event-' || e.id AS event_id, e.occurred_at AS at,
                           CASE WHEN e.admin_id IS NULL THEN 'system' ELSE a.username END AS actor,
                           e.action, e.from_status, e.to_status, e.reason AS note
                      FROM settlement_events e LEFT JOIN admins a ON a.id = e.admin_id
                     WHERE e.settlement_id = ?
                    UNION ALL
                    SELECT 'admin-' || l.id, l.created_at, a.username, 'CLOSE', NULL, 'PENDING', l.reason
                      FROM admin_action_logs l JOIN admins a ON a.id = l.admin_id
                     WHERE l.target_type = 'SETTLEMENT' AND l.target_id = ? AND l.action_type = 'CLOSE_SETTLEMENT'
                       AND NOT EXISTS (SELECT 1 FROM settlement_events e WHERE e.settlement_id = l.target_id AND e.action = 'CLOSE')
                    UNION ALL
                    SELECT 'adjustment-' || a.purchase_id, a.recorded_at, 'system', 'EXTERNAL_CANCELLATION', NULL,
                           CASE WHEN a.disposition = 'PAYOUT_HELD' THEN 'HELD' ELSE 'PAID' END, a.disposition
                      FROM settlement_cancellation_adjustments a WHERE a.settlement_id = ?
                       AND NOT EXISTS (SELECT 1 FROM settlement_events e WHERE e.settlement_id = a.settlement_id
                              AND e.action = 'EXTERNAL_CANCELLATION' AND e.reason = a.disposition || ' #' || a.purchase_id)
                ) events ORDER BY at, event_id LIMIT ? OFFSET ?
                """, (rs, row) -> new Event(rs.getString(1), rs.getObject(2, OffsetDateTime.class),
                rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7)),
                id, id, id, SettlementRead.PAGE_SIZE + 1, offset);
    }

    @Override
    public List<Sale> sales(Long sellerId, Long settlementId, int offset) {
        String filter = settlementId == null ? "p.seller_id = ?" : "p.settlement_id = ?";
        return jdbc.query("""
                SELECT p.id, c.public_id, v.title, p.created_at, p.amount, p.fee_amount, p.status, r.status,
                       p.settlement_id, s.status
                  FROM collection_purchases p
                  JOIN collections c ON c.id = p.collection_id
                  JOIN collection_versions v ON v.id = p.collection_version_id
                  LEFT JOIN refunds r ON r.payment_id = p.payment_id
                  LEFT JOIN creator_settlements s ON s.id = p.settlement_id
                 WHERE %s ORDER BY p.created_at DESC, p.id DESC LIMIT ? OFFSET ?
                """.formatted(filter), (rs, row) -> new Sale(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getObject(4, OffsetDateTime.class), rs.getInt(5), rs.getInt(6), rs.getInt(5) - rs.getInt(6),
                "REFUNDED".equals(rs.getString(7)) || "COMPLETED".equals(rs.getString(8)), rs.getString(8),
                rs.getString(9), rs.getString(10)), settlementId == null ? sellerId : settlementId,
                SettlementRead.PAGE_SIZE + 1, offset);
    }

    @Override
    public List<Accrual> accruals(Long sellerId, OffsetDateTime cutoff, int offset) {
        String filter = sellerId == null ? "" : " AND p.seller_id = ?";
        var args = new ArrayList<Object>();
        args.add(cutoff.minusHours(com.pickong.collection.domain.policy.RefundWindowPolicy.WINDOW_HOURS));
        if (sellerId != null) args.add(sellerId);
        args.add(SettlementRead.PAGE_SIZE + 1);
        args.add(offset);
        return jdbc.query("""
                WITH sales AS (
                    SELECT p.seller_id, p.amount, p.fee_amount,
                           (p.created_at <= ? AND (r.status IS NULL OR r.status = 'REJECTED')) AS ready
                      FROM collection_purchases p
                      JOIN payments pay ON pay.id = p.payment_id AND pay.purpose = 'COLLECTION'
                       AND pay.status = 'APPROVED' AND pay.user_id = p.user_id
                      LEFT JOIN refunds r ON r.payment_id = p.payment_id
                     WHERE p.settlement_id IS NULL AND p.status = 'ACTIVE'
                       AND (r.status IS NULL OR r.status IN ('REJECTED','REQUESTED','PROCESSING','CANCEL_UNKNOWN')) %s
                ), totals AS (
                    SELECT seller_id, count(*) FILTER (WHERE ready) AS sales_count,
                           coalesce(sum(amount) FILTER (WHERE ready),0) AS total_sales,
                           coalesce(sum(fee_amount) FILTER (WHERE ready),0) AS total_fee,
                           coalesce(sum(amount - fee_amount) FILTER (WHERE ready),0) AS share,
                           coalesce(sum(amount - fee_amount) FILTER (WHERE NOT ready),0) AS pending_share
                      FROM sales GROUP BY seller_id
                )
                SELECT t.*, u.public_id AS user_public_id, u.username, u.display_name, u.profile_image_url,
                       u.status AS user_status, u.deleted_at AS user_deleted
                  FROM totals t JOIN users u ON u.id = t.seller_id
                 ORDER BY share DESC, seller_id DESC LIMIT ? OFFSET ?
                """.formatted(filter), (rs, row) -> {
            long share = rs.getLong("share");
            return new Accrual(creator(rs), 100_000, rs.getLong("sales_count"), rs.getLong("total_sales"),
                    rs.getLong("total_fee"), share, rs.getLong("pending_share"), share >= 100_000);
        }, args.toArray());
    }

    @Override
    public Optional<Long> sellerId(UUID publicId) {
        return jdbc.query("""
                SELECT u.id FROM users u WHERE u.public_id = ?
                 AND (EXISTS (SELECT 1 FROM creators c WHERE c.user_id = u.id)
                   OR EXISTS (SELECT 1 FROM collection_purchases p WHERE p.seller_id = u.id)
                   OR EXISTS (SELECT 1 FROM creator_settlements s WHERE s.creator_id = u.id))
                """, (rs, row) -> rs.getLong(1), publicId).stream().findFirst();
    }

    @Override
    public MemberSummary memberTotals(long sellerId, long unsettled, java.math.BigDecimal feeRate) {
        return jdbc.queryForObject("""
                SELECT coalesce(sum(s.net_amount) FILTER (WHERE s.status <> 'PAID'), 0),
                       coalesce(sum(s.net_amount) FILTER (WHERE s.status = 'PAID'), 0),
                       (SELECT coalesce(sum(p.amount),0) FROM collection_purchases p WHERE p.seller_id = ? AND p.status = 'ACTIVE')
                  FROM creator_settlements s WHERE s.creator_id = ?
                """, (rs, row) -> new MemberSummary(rs.getLong(3), unsettled, rs.getLong(1), rs.getLong(2), feeRate),
                sellerId, sellerId);
    }

    @Override
    public List<Entry> memberSettlements(long sellerId, int offset) {
        return jdbc.query(ENTRY + """
                 WHERE s.creator_id = ? ORDER BY s.period_year DESC, s.period_month DESC, s.id DESC LIMIT ? OFFSET ?
                """, (rs, row) -> entry(rs), sellerId, SettlementRead.PAGE_SIZE + 1, offset);
    }

    private Entry entry(ResultSet rs) throws SQLException {
        YearMonth month = YearMonth.of(rs.getInt("period_year"), rs.getInt("period_month"));
        var status = SettlementStatus.valueOf(rs.getString("status"));
        boolean adjusted = rs.getBoolean("adjusted");
        String manual = rs.getString("manual_hold");
        String reason = status != SettlementStatus.HELD ? null
                : (adjusted ? "외부 취소 조정 확인 필요" : manual);
        boolean suspended = !"ACTIVE".equals(rs.getString("user_status")) || "SUSPENDED".equals(rs.getString("creator_status"));
        return new Entry(rs.getString("id"), rs.getObject("created_at", OffsetDateTime.class), month.atDay(1),
                month.atEndOfMonth(), rs.getLong("sale_count"), rs.getLong("total_sales"), rs.getLong("total_fee"),
                rs.getLong("net_amount"), status, rs.getObject("paid_at", OffsetDateTime.class), reason,
                status == SettlementStatus.HELD && !adjusted && manual != null, creator(rs),
                new Warnings(suspended, null, rs.getInt("refund_count")));
    }

    private Creator creator(ResultSet rs) throws SQLException {
        if ("WITHDRAWN".equals(rs.getString("user_status")) || rs.getObject("user_deleted") != null) return null;
        String username = rs.getString("username");
        String nickname = rs.getString("display_name");
        return new Creator(rs.getString("user_public_id"), username, nickname == null ? username : nickname, rs.getString("profile_image_url"));
    }
}
