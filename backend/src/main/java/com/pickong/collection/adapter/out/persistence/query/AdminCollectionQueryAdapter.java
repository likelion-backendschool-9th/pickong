package com.pickong.collection.adapter.out.persistence.query;

import com.pickong.collection.application.dto.AdminCollectionView;
import com.pickong.collection.application.dto.AdminCollectionView.Action;
import com.pickong.collection.application.dto.AdminCollectionView.Detail;
import com.pickong.collection.application.dto.AdminCollectionView.Filter;
import com.pickong.collection.application.dto.AdminCollectionView.Place;
import com.pickong.collection.application.dto.AdminCollectionView.Report;
import com.pickong.collection.application.port.out.AdminCollectionPort;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class AdminCollectionQueryAdapter implements AdminCollectionPort {
    private static final String SUMMARY_COLUMNS = """
            c.public_id, c.title, c.visibility, c.price, c.sale_enabled, c.sale_blocked_at, c.hidden_at,
            c.place_count, c.created_at, CASE WHEN u.status NOT IN ('WITHDRAWN', 'WITHDRAWN_PENDING')
                THEN u.username END AS owner, sales.purchase_count, sales.sales_count,
                ratings.rating_count, ratings.rating_average
            """;
    private static final String SUMMARY_JOINS = """
            JOIN users u ON u.id = c.owner_id
            CROSS JOIN LATERAL (
                SELECT COUNT(*) AS purchase_count,
                       COUNT(*) FILTER (WHERE p.status = 'ACTIVE') AS sales_count
                  FROM collection_purchases p WHERE p.collection_id = c.id
            ) sales
            CROSS JOIN LATERAL (
                SELECT COUNT(*) AS rating_count,
                       ROUND(AVG(r.score)::numeric, 1) AS rating_average
                  FROM collection_ratings r WHERE r.collection_id = c.id
            ) ratings
            """;

    private final JdbcTemplate jdbc;

    AdminCollectionQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AdminCollectionView> list(Filter filter, String query, int limit, int offset) {
        String where = switch (filter) {
            case ALL -> "";
            case PAID -> " AND c.price IS NOT NULL";
            case FREE -> " AND c.price IS NULL";
            case HIDDEN -> " AND c.hidden_at IS NOT NULL";
            case SALE_STOPPED -> " AND (c.sale_blocked_at IS NOT NULL OR (c.price IS NOT NULL AND NOT c.sale_enabled))";
        };
        return jdbc.query("""
                WITH selected AS (
                    SELECT c.* FROM collections c JOIN users u ON u.id = c.owner_id
                    WHERE c.deleted_at IS NULL AND (? = '' OR strpos(lower(c.title), lower(?)) > 0
                       OR (u.status NOT IN ('WITHDRAWN', 'WITHDRAWN_PENDING')
                           AND strpos(lower(u.username), lower(?)) > 0))
                """ + where + """
                    ORDER BY c.created_at DESC, c.id DESC
                    LIMIT ? OFFSET ?
                )
                SELECT
                """ + SUMMARY_COLUMNS + """
                FROM selected c
                """ + SUMMARY_JOINS + """
                ORDER BY c.created_at DESC, c.id DESC
                """, (rs, row) -> summary(rs), query, query, query, limit, offset);
    }

    @Override
    public Optional<Detail> detail(UUID collectionId, boolean includeSales) {
        return jdbc.query("SELECT c.id, c.description, " + SUMMARY_COLUMNS + " FROM collections c "
                + SUMMARY_JOINS + " WHERE c.public_id = ? AND c.deleted_at IS NULL",
                (rs, row) -> new DetailRow(rs.getLong("id"), summary(rs), rs.getString("description")), collectionId)
                .stream().findFirst().map(row -> {
                    long id = row.id();
                    Long netSales = includeSales ? jdbc.queryForObject("""
                            SELECT COALESCE(SUM(amount), 0) FROM collection_purchases
                            WHERE collection_id = ? AND status = 'ACTIVE'
                            """, Long.class, id) : null;
                    Long pendingRefunds = jdbc.queryForObject("""
                            SELECT COUNT(*) FROM collection_purchases p JOIN refunds r ON r.payment_id = p.payment_id
                            WHERE p.collection_id = ? AND r.status IN ('REQUESTED', 'PROCESSING', 'CANCEL_UNKNOWN')
                            """, Long.class, id);
                    return new Detail(row.summary(), row.description(), places(id), reports(id), pendingRefunds, netSales);
                });
    }

    @Override
    public Optional<State> lock(UUID collectionId) {
        return jdbc.query("""
                SELECT id, hidden_at IS NOT NULL AS hidden, price IS NOT NULL AS paid,
                    sale_blocked_at IS NOT NULL AS sale_blocked
                FROM collections WHERE public_id = ? AND deleted_at IS NULL FOR UPDATE
                """, (rs, row) -> new State(rs.getLong("id"), rs.getBoolean("hidden"), rs.getBoolean("paid"),
                rs.getBoolean("sale_blocked")), collectionId).stream().findFirst();
    }

    @Override
    public void change(long id, Action action, OffsetDateTime at) {
        switch (action) {
            case HIDE -> jdbc.update("""
                    UPDATE collections SET hidden_at = ?, sale_enabled = FALSE, updated_at = ? WHERE id = ?
                    """, at, at, id);
            case RESTORE -> jdbc.update("UPDATE collections SET hidden_at = NULL, updated_at = ? WHERE id = ?", at, id);
            case BLOCK_SALE -> jdbc.update("""
                    UPDATE collections SET sale_blocked_at = ?, sale_enabled = FALSE, updated_at = ? WHERE id = ?
                    """, at, at, id);
            case UNBLOCK_SALE -> jdbc.update("""
                    UPDATE collections SET sale_blocked_at = NULL, updated_at = ? WHERE id = ?
                    """, at, id);
        }
    }

    private List<Place> places(long id) {
        return jdbc.query("""
                SELECT p.public_id, p.name FROM collection_places cp JOIN places p ON p.id = cp.place_id
                WHERE cp.collection_id = ? ORDER BY cp.sort_order, cp.id
                """, (rs, row) -> new Place(rs.getObject("public_id", UUID.class), rs.getString("name")), id);
    }

    private List<Report> reports(long id) {
        return jdbc.query("""
                SELECT id, reason, status, created_at FROM reports
                WHERE target_type = 'COLLECTION' AND target_id = ?
                ORDER BY created_at DESC, id DESC LIMIT 20
                """, (rs, row) -> new Report(rs.getString("id"), rs.getString("reason"), rs.getString("status"),
                rs.getObject("created_at", OffsetDateTime.class)), id);
    }

    private static AdminCollectionView summary(ResultSet rs) throws SQLException {
        return new AdminCollectionView(rs.getObject("public_id", UUID.class), rs.getString("title"),
                rs.getString("owner"), rs.getString("visibility"), rs.getObject("price", Integer.class),
                rs.getBoolean("sale_enabled"), rs.getObject("sale_blocked_at") != null,
                rs.getObject("hidden_at") != null, rs.getInt("place_count"), rs.getLong("purchase_count"),
                rs.getLong("sales_count"), ratingAverage(rs), rs.getInt("rating_count"),
                rs.getObject("created_at", OffsetDateTime.class));
    }

    private static BigDecimal ratingAverage(ResultSet rs) throws SQLException {
        return rs.getInt("rating_count") == 0 ? null : rs.getBigDecimal("rating_average");
    }

    private record DetailRow(long id, AdminCollectionView summary, String description) {}
}
