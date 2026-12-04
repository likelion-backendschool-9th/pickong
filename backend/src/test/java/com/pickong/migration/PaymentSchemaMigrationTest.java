package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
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
class PaymentSchemaMigrationTest {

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
    void createsPaymentsWithNullabilityAndOrderIdUnique() {
        var columns = jdbc.queryForList("""
                SELECT column_name, is_nullable, character_maximum_length
                  FROM information_schema.columns
                 WHERE table_schema = 'public' AND table_name = 'payments'
                 ORDER BY ordinal_position
                """);
        assertThat(columns).extracting(row -> row.get("column_name")).containsExactly(
                "id", "order_id", "user_id", "purpose", "target_id", "amount", "status",
                "payment_key", "method", "failed_code", "failed_message", "approved_at",
                "pg_raw_response", "created_at", "updated_at");
        assertThat(nullable("order_id")).isEqualTo("NO");
        assertThat(nullable("user_id")).isEqualTo("NO");
        assertThat(nullable("purpose")).isEqualTo("NO");
        assertThat(nullable("target_id")).isEqualTo("NO");
        assertThat(nullable("amount")).isEqualTo("NO");
        assertThat(nullable("status")).isEqualTo("NO");
        assertThat(nullable("created_at")).isEqualTo("NO");
        assertThat(nullable("updated_at")).isEqualTo("NO");
        assertThat(nullable("payment_key")).isEqualTo("YES");
        assertThat(nullable("method")).isEqualTo("YES");
        assertThat(nullable("failed_code")).isEqualTo("YES");
        assertThat(nullable("failed_message")).isEqualTo("YES");
        assertThat(nullable("approved_at")).isEqualTo("YES");
        assertThat(nullable("pg_raw_response")).isEqualTo("YES");
        assertThat(length("order_id")).isEqualTo(64);
        assertThat(length("purpose")).isEqualTo(30);
        assertThat(length("status")).isEqualTo(20);
        assertThat(length("payment_key")).isEqualTo(255);
        assertThat(jdbc.queryForList("""
                SELECT confrelid::regclass::text
                  FROM pg_constraint
                 WHERE conrelid = 'payments'::regclass AND contype = 'f'
                """, String.class)).containsExactly("users");

        long user = user("payer");
        insert(user, "order-1", "READY", null);
        assertThatThrownBy(() -> insert(user, "order-1", "READY", null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsUnknownStatusAndMissingUserButAllowsNullPaymentKey() {
        long user = user("payer-status");
        assertThatThrownBy(() -> insert(user, "order-bad-status", "PAID", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insert(0L, "order-missing-user", "READY", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        insert(user, "order-no-key", "APPROVED", null);
        assertThat(jdbc.queryForObject("SELECT target_id FROM payments WHERE order_id = 'order-no-key'", Long.class))
                .isEqualTo(999_999L);
    }

    private static String nullable(String column) {
        return jdbc.queryForObject("""
                SELECT is_nullable FROM information_schema.columns
                 WHERE table_schema = 'public' AND table_name = 'payments' AND column_name = ?
                """, String.class, column);
    }

    private static Integer length(String column) {
        return jdbc.queryForObject("""
                SELECT character_maximum_length FROM information_schema.columns
                 WHERE table_schema = 'public' AND table_name = 'payments' AND column_name = ?
                """, Integer.class, column);
    }

    private static long user(String username) {
        return jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class, username);
    }

    private static void insert(long userId, String orderId, String status, String paymentKey) {
        jdbc.update("""
                INSERT INTO payments (
                    order_id, user_id, purpose, target_id, amount, status, payment_key, created_at, updated_at
                ) VALUES (?, ?, 'COLLECTION', 999999, 1900, ?, ?, now(), now())
                """, orderId, userId, status, paymentKey);
    }
}
