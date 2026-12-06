package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class CollectionPurchaseSchemaMigrationTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    private static JdbcTemplate jdbc;

    @BeforeAll
    static void migrate() {
        var source = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(source);
        org.flywaydb.core.Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
    }

    @Test
    void settlementMigrationEnforcesSellerMonthAndPurchaseOwnership() {
        long seller = user("settlement-seller");
        long buyer = user("settlement-buyer");
        long other = user("settlement-other");
        long collection = collection(seller);
        long payment = payment(buyer, "settlement-purchase");
        insert(collection, seller, buyer, payment, version(collection), "ACTIVE");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM flyway_schema_history WHERE version = '202612071300' AND success
                """, Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT settlement_id FROM collection_purchases WHERE payment_id = ?", Long.class, payment))
                .isNull();

        long settlement = insertSettlement(seller, 450);
        long wrongSeller = insertSettlement(other, 450);
        assertThatThrownBy(() -> insertSettlement(seller, 450)).isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("ux_creator_settlements_month");
        assertThatThrownBy(() -> insertSettlement(buyer, 451)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE collection_purchases SET settlement_id = ? WHERE payment_id = ?",
                wrongSeller, payment)).isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("fk_collection_purchases_settlement_seller");
        jdbc.update("UPDATE collection_purchases SET settlement_id = ? WHERE payment_id = ?", settlement, payment);
        assertThat(jdbc.queryForObject("SELECT settlement_id FROM collection_purchases WHERE payment_id = ?", Long.class, payment))
                .isEqualTo(settlement);
    }

    private long insertSettlement(long seller, long net) {
        return jdbc.queryForObject("""
                INSERT INTO creator_settlements (creator_id, period_year, period_month, total_sales, total_fee, net_amount,
                    status, created_at, updated_at)
                VALUES (?, 2026, 11, 500, 50, ?, 'PENDING', now(), now()) RETURNING id
                """, Long.class, seller, net);
    }

    @Test
    void refundMigrationEnforcesPaymentUniquenessAndStateIntegrity() {
        long buyer = user("refund-buyer");
        long paymentId = payment(buyer, "order-refund-migration");
        long otherPayment = payment(buyer, "order-refund-state");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM flyway_schema_history
                WHERE version = '202612071200' AND success
                """, Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM pg_indexes WHERE indexname = 'ix_refunds_recovery'
                """, Integer.class)).isEqualTo(1);
        insertRefund(paymentId, buyer, "REQUESTED");
        assertThatThrownBy(() -> insertRefund(paymentId, buyer, "REQUESTED"))
                .isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("ux_refunds_payment");
        assertThatThrownBy(() -> insertRefund(Long.MAX_VALUE, buyer, "REQUESTED"))
                .isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("refunds_payment_id_fkey");
        assertThatThrownBy(() -> insertRefund(otherPayment, buyer, "FAILED"))
                .isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("ck_refunds_");
        assertThatThrownBy(() -> insertRefund(otherPayment, buyer, "COMPLETED"))
                .isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("ck_refunds_completion");
    }

    private void insertRefund(long paymentId, long buyer, String status) {
        jdbc.update("""
                INSERT INTO refunds (payment_id, requested_by, reason, detail, status, created_at, updated_at, processed_at)
                VALUES (?, ?, 'DUPLICATE', '', ?, now(), now(), CASE WHEN ? = 'COMPLETED' THEN now() END)
                """, paymentId, buyer, status, status);
    }

    @Test
    void storesOnePurchasePerPaymentAndOneActivePurchasePerBuyer() throws Exception {
        long seller = user("seller");
        long buyer = user("buyer");
        long collection = collection(seller);
        long version = version(collection);
        long payment = payment(buyer, "order-purchase-1");
        insert(collection, seller, buyer, payment, version, "ACTIVE");

        assertThatThrownBy(() -> insert(collection, seller, buyer, payment, version, "ACTIVE"))
                .isInstanceOf(DataIntegrityViolationException.class);
        long secondPayment = payment(buyer, "order-purchase-2");
        assertThatThrownBy(() -> insert(collection, seller, buyer, secondPayment, version, "ACTIVE"))
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbc.update("UPDATE collection_purchases SET status = 'REFUNDED', updated_at = now() WHERE payment_id = ?",
                payment);
        insert(collection, seller, buyer, secondPayment, version, "ACTIVE");
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM collection_purchases WHERE user_id = ? AND collection_id = ?",
                Integer.class, buyer, collection)).isEqualTo(2);
    }

    @Test
    void rejectsAVersionFromAnotherCollectionAndAnOutOfRangeFee() {
        long seller = user("seller-range");
        long buyer = user("buyer-range");
        long collection = collection(seller);
        long other = collection(seller);
        long version = version(other);
        long payment = payment(buyer, "order-range");

        assertThatThrownBy(() -> insert(collection, seller, buyer, payment, version, "ACTIVE"))
                .isInstanceOf(DataIntegrityViolationException.class);
        long ownVersion = version(collection);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO collection_purchases (
                    collection_id, user_id, seller_id, payment_id, collection_version_id, amount, fee_rate, fee_amount,
                    status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, 499, 0.10, 50, 'ACTIVE', now(), now())
                """, collection, buyer, seller, payment, ownVersion)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO collection_purchases (
                    collection_id, user_id, seller_id, payment_id, collection_version_id, amount, fee_rate, fee_amount,
                    status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, 1900, 1.01, 0, 'ACTIVE', now(), now())
                """, collection, buyer, seller, payment, ownVersion)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void keepsASingleRowWhenTwoActiveInsertsRace() throws Exception {
        long seller = user("seller-race");
        long buyer = user("buyer-race");
        long collection = collection(seller);
        long version = version(collection);
        long first = payment(buyer, "order-race-1");
        long second = payment(buyer, "order-race-2");
        AtomicInteger successes = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> left = pool.submit(() -> race(collection, buyer, seller, first, version, ready, start, successes));
            Future<?> right = pool.submit(() -> race(collection, buyer, seller, second, version, ready, start, successes));
            ready.await();
            start.countDown();
            left.get();
            right.get();
        } finally {
            pool.shutdownNow();
        }
        assertThat(successes).hasValue(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM collection_purchases
                 WHERE user_id = ? AND collection_id = ? AND status = 'ACTIVE'
                """, Integer.class, buyer, collection)).isEqualTo(1);
    }

    @Test
    void keepsASingleRowWhenTheSamePaymentIsInsertedTwice() throws Exception {
        long seller = user("seller-same");
        long buyer = user("buyer-same");
        long collection = collection(seller);
        long version = version(collection);
        long payment = payment(buyer, "order-same");
        AtomicInteger successes = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> left = pool.submit(() -> race(collection, buyer, seller, payment, version, ready, start, successes));
            Future<?> right = pool.submit(() -> race(collection, buyer, seller, payment, version, ready, start, successes));
            ready.await();
            start.countDown();
            left.get();
            right.get();
        } finally {
            pool.shutdownNow();
        }
        assertThat(successes).hasValue(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_purchases WHERE payment_id = ?",
                Integer.class, payment)).isEqualTo(1);
    }

    private static void race(long collection, long buyer, long seller, long payment, long version, CountDownLatch ready,
            CountDownLatch start, AtomicInteger successes) {
        var source = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var local = new JdbcTemplate(source);
        ready.countDown();
        try {
            start.await();
            local.update("""
                    INSERT INTO collection_purchases (
                    collection_id, user_id, seller_id, payment_id, collection_version_id, amount, fee_rate, fee_amount,
                    status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, 1900, 0.33, 627, 'ACTIVE', now(), now())
                    """, collection, buyer, seller, payment, version);
            successes.incrementAndGet();
        } catch (DataIntegrityViolationException exception) {
            // 한 쪽만 성공해야 합니다.
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static long user(String username) {
        return jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class, username);
    }

    private static long collection(long ownerId) {
        return jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, price)
                VALUES (?, '구매 컬렉션', 'PUBLIC', 1900) RETURNING id
                """, Long.class, ownerId);
    }

    private static long version(long collectionId) {
        return jdbc.queryForObject("""
                INSERT INTO collection_versions (
                    collection_id, version_no, title, place_count, pin_color, fingerprint_version, content_fingerprint
                ) VALUES (?, 1, '구매 버전', 0, 'GREEN', 1, decode(repeat('ab', 32), 'hex')) RETURNING id
                """, Long.class, collectionId);
    }

    private static long payment(long userId, String orderId) {
        return jdbc.queryForObject("""
                INSERT INTO payments (
                    order_id, user_id, purpose, target_id, amount, status, created_at, updated_at
                ) VALUES (?, ?, 'COLLECTION', 1, 1900, 'APPROVED', now(), now()) RETURNING id
                """, Long.class, orderId, userId);
    }

    private static void insert(long collectionId, long sellerId, long userId, long paymentId, long versionId,
            String status) {
        jdbc.update("""
                INSERT INTO collection_purchases (
                    collection_id, user_id, seller_id, payment_id, collection_version_id, amount, fee_rate, fee_amount,
                    status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, 1900, 0.33, 627, ?, now(), now())
                """, collectionId, userId, sellerId, paymentId, versionId, status);
    }
}
