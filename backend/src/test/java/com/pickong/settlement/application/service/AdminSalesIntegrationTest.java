package com.pickong.settlement.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.TestcontainersConfiguration;
import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesLedgerLine;
import com.pickong.collection.application.dto.SellerSalesRow;
import com.pickong.common.error.BusinessException;
import com.pickong.settlement.application.dto.AdminSalesStatement;
import com.pickong.settlement.application.port.in.AdminSalesUseCase;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import({TestcontainersConfiguration.class, AdminSalesIntegrationTest.FixedClock.class})
@Transactional
class AdminSalesIntegrationTest {
    private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 3);

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {
        @Bean
        @Primary
        Clock salesClock() {
            return Clock.fixed(Instant.parse("2026-12-07T03:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired AdminSalesUseCase sales;
    @Autowired JdbcTemplate jdbc;

    private long superAdmin;
    private long operator;
    private String hiddenSellerId;
    private String visibleTitle;

    @BeforeEach
    void setUp() {
        superAdmin = admin("SUPER_ADMIN");
        operator = admin("OPERATOR");
        long buyer = user("buyer");
        long visibleSeller = user("seller");
        long hiddenSeller = user("hidden");
        hiddenSellerId = jdbc.queryForObject("SELECT public_id::text FROM users WHERE id = ?", String.class, hiddenSeller);
        jdbc.update("UPDATE users SET status = 'WITHDRAWN', deleted_at = now(), username = left('deleted_' || id::text, 20) WHERE id = ?",
                hiddenSeller);
        long visibleCollection = collection(visibleSeller, "보이는 지도");
        visibleTitle = "보이는 지도";
        long hiddenCollection = collection(hiddenSeller, "숨긴 지도");
        jdbc.update("UPDATE collections SET deleted_at = now(), hidden_at = now() WHERE id = ?", hiddenCollection);

        long visibleVersion = version(visibleCollection);
        long hiddenVersion = version(hiddenCollection);
        purchase(visibleCollection, buyer, visibleSeller, visibleVersion, 1000, 100, "ACTIVE",
                "2026-11-30T15:30:00Z", "2026-12-03T01:00:00Z", "order-sale-a");
        jdbc.update("""
                UPDATE collection_purchases SET status = 'REFUNDED', updated_at = '2026-12-20T00:00:00Z'
                 WHERE payment_id = (SELECT id FROM payments WHERE order_id = 'order-sale-a')
                """);
        refund("order-sale-a", buyer, "2026-12-03T01:00:00Z");
        purchase(hiddenCollection, buyer, hiddenSeller, hiddenVersion, 2000, 500, "ACTIVE",
                "2026-12-01T15:30:00Z", "2026-12-01T15:30:00Z", "order-sale-b");
        purchase(visibleCollection, buyer, visibleSeller, visibleVersion, 500, 50, "ACTIVE",
                "2026-11-15T03:00:00Z", "2026-11-15T03:00:00Z", "order-november");
        paymentOnly("order-stuck", "APPROVING", "INQUIRY_UNRESOLVED", 4900, visibleCollection);
        paymentOnly("order-missing", "APPROVED", null, 9900, visibleCollection);
    }

    @Test
    void ledgerCollectionsSellersAndMonthsMatchThePeriodTotal() {
        var report = sales.report(superAdmin, FROM, TO);
        SalesAmounts summary = report.summary();
        assertThat(summary).isEqualTo(new SalesAmounts(2, 3000, 1, 1000, 2000, 600, 100, 500, 1500));
        assertThat(summary.net()).isEqualTo(summary.gross() - summary.refund());
        assertThat(summary.netFee()).isEqualTo(summary.fee() - summary.refundedFee());
        assertThat(summary.creatorShare()).isEqualTo(summary.net() - summary.netFee());
        assertThat(SalesAmounts.sum(report.daily().stream().map(day -> day.amounts()).toList())).isEqualTo(summary);
        assertThat(report.daily()).extracting(day -> day.date()).containsExactly(FROM, FROM.plusDays(1), TO);
        assertThat(report.previous()).isEqualTo(SalesAmounts.zero());

        var collections = sales.collections(superAdmin, FROM, TO, 0);
        var sellers = sales.sellers(superAdmin, FROM, TO, 0);
        assertThat(collections.totals()).isEqualTo(summary);
        assertThat(sellers.totals()).isEqualTo(summary);
        assertThat(SalesAmounts.sum(collections.page().items().stream().map(CollectionSalesRow::amounts).toList())).isEqualTo(summary);
        assertThat(SalesAmounts.sum(sellers.page().items().stream().map(SellerSalesRow::amounts).toList())).isEqualTo(summary);
        assertThat(collections.page().items()).extracting(CollectionSalesRow::title).containsExactly("숨긴 지도", visibleTitle);
        assertThat(sellers.page().items()).filteredOn(row -> hiddenSellerId.equals(row.sellerId()))
                .singleElement().extracting(SellerSalesRow::sellerUsername).isNull();

        var ledger = sales.ledger(superAdmin, FROM, TO, "", 0);
        assertThat(ledger.total()).isEqualTo(3);
        assertThat(ledger.items().stream().mapToLong(SalesLedgerLine::amount).sum()).isEqualTo(summary.net());
        assertThat(ledger.items().stream().mapToLong(SalesLedgerLine::fee).sum()).isEqualTo(summary.netFee());
        assertThat(ledger.items()).filteredOn(line -> "order-sale-a".equals(line.orderId()) && "SALE".equals(line.type()))
                .singleElement().satisfies(line -> {
                    assertThat(line.fee()).isEqualTo(100);
                    assertThat(line.feeRate()).isEqualByComparingTo("0.30");
                });

        AdminSalesStatement statement = sales.statement(superAdmin, 2026);
        assertThat(statement.months()).hasSize(12);
        assertThat(statement.months().get(10).closed()).isTrue();
        assertThat(statement.months().get(11).closed()).isFalse();
        assertThat(statement.months().get(10).amounts()).isEqualTo(new SalesAmounts(1, 500, 0, 0, 500, 50, 0, 50, 450));
        assertThat(statement.months().get(11).amounts()).isEqualTo(summary);
        assertThat(SalesAmounts.sum(statement.months().stream().map(AdminSalesStatement.Month::amounts).toList()))
                .isEqualTo(statement.total());
        assertThat(report.issues()).extracting(issue -> issue.type() + ":" + issue.orderId())
                .contains("STUCK_APPROVING:order-stuck", "MISSING_PURCHASE:order-missing");
    }

    @Test
    void csvDownloadRecordsTheSuperAdminAndThePeriod() {
        assertThatThrownBy(() -> sales.ledgerCsv(operator, FROM, TO)).isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode().getCode()).isEqualTo("FORBIDDEN");
        assertThat(auditCount("DOWNLOAD_SALES_LEDGER")).isZero();

        String csv = sales.ledgerCsv(superAdmin, FROM, TO);
        assertThat(csv).startsWith("\uFEFF").contains("탈퇴한 사용자").contains("숨긴 지도");
        assertThat(jdbc.queryForObject(
                "SELECT detail FROM admin_action_logs WHERE admin_id = ? AND action_type = 'DOWNLOAD_SALES_LEDGER'",
                String.class, superAdmin)).isEqualTo("from=2026-12-01&to=2026-12-03");

        sales.statementCsv(superAdmin, 2026);
        assertThat(jdbc.queryForObject(
                "SELECT detail FROM admin_action_logs WHERE admin_id = ? AND action_type = 'DOWNLOAD_SALES_MONTHLY'",
                String.class, superAdmin)).isEqualTo("year=2026");
        assertThatThrownBy(() -> sales.report(superAdmin, TO, FROM)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> sales.statement(operator, 2026)).isInstanceOf(BusinessException.class);
    }

    private long auditCount(String action) {
        return jdbc.queryForObject("SELECT count(*) FROM admin_action_logs WHERE action_type = ?", Long.class, action);
    }

    private long admin(String role) {
        return jdbc.queryForObject(
                "INSERT INTO admins (username, password_hash, role, status) VALUES (?, 'x', ?, 'ACTIVE') RETURNING id",
                Long.class, role.toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8), role);
    }

    private long user(String name) {
        String username = name + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id", Long.class, username,
                username + "@example.com");
    }

    private long collection(long owner, String title) {
        return jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, price, sale_enabled)
                VALUES (?, ?, 'PUBLIC', 1000, TRUE) RETURNING id
                """, Long.class, owner, title);
    }

    private long version(long collectionId) {
        return jdbc.queryForObject("""
                INSERT INTO collection_versions (
                    collection_id, version_no, title, place_count, pin_color, fingerprint_version, content_fingerprint
                ) VALUES (?, 1, '구매 당시', 0, 'GREEN', 1, decode(repeat('ab', 32), 'hex')) RETURNING id
                """, Long.class, collectionId);
    }

    private void purchase(long collectionId, long buyer, long seller, long versionId, int amount, int fee, String status,
            String createdAt, String updatedAt, String orderId) {
        long paymentId = jdbc.queryForObject("""
                INSERT INTO payments (order_id, user_id, purpose, target_id, amount, status, method, created_at, updated_at)
                VALUES (?, ?, 'COLLECTION', ?, ?, 'APPROVED', '카드', ?::timestamptz, ?::timestamptz) RETURNING id
                """, Long.class, orderId, buyer, collectionId, amount, OffsetDateTime.parse(createdAt), OffsetDateTime.parse(updatedAt));
        jdbc.update("""
                INSERT INTO collection_purchases (
                    collection_id, user_id, seller_id, payment_id, collection_version_id, amount, fee_rate, fee_amount,
                    status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, 0.30, ?, ?, ?::timestamptz, ?::timestamptz)
                """, collectionId, buyer, seller, paymentId, versionId, amount, fee, status, createdAt, updatedAt);
    }

    private void refund(String orderId, long buyer, String completedAt) {
        jdbc.update("""
                INSERT INTO refunds (
                    payment_id, requested_by, reason, detail, status, processed_at, completed_at, created_at, updated_at
                )
                SELECT id, ?, 'ETC', '환불', 'COMPLETED', ?::timestamptz, ?::timestamptz, ?::timestamptz, ?::timestamptz
                  FROM payments WHERE order_id = ?
                """, buyer, completedAt, completedAt, completedAt, completedAt, orderId);
    }

    private void paymentOnly(String orderId, String status, String code, int amount, long collectionId) {
        long buyer = user("issue");
        jdbc.update("""
                INSERT INTO payments (order_id, user_id, purpose, target_id, amount, status, failed_code, created_at, updated_at)
                VALUES (?, ?, 'COLLECTION', ?, ?, ?, ?, now(), now())
                """, orderId, buyer, collectionId, amount, status, code);
    }
}
