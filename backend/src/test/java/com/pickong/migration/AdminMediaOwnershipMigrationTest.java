package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class AdminMediaOwnershipMigrationTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void freshDatabase() {
        var control = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        String database = "media_" + UUID.randomUUID().toString().replace("-", "");
        control.execute("CREATE DATABASE " + database + " TEMPLATE template0");
        dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(),
                "/" + database), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void freshDatabaseEnforcesOwnerPurposeAndExistingConstraints() {
        var flyway = flyway().load();
        flyway.migrate();
        flyway.validate();
        long member = member();
        long admin = admin();
        jdbc.update("INSERT INTO media_files(user_id, storage_key) VALUES (?, 'member.jpg')", member);
        jdbc.update("INSERT INTO media_files(admin_id, purpose) VALUES (?, 'ADMIN_PLACE_IMAGE')", admin);
        rejected("23514", () -> jdbc.update("INSERT INTO media_files DEFAULT VALUES"));
        rejected("23514", () -> jdbc.update("""
                INSERT INTO media_files(user_id, admin_id, purpose) VALUES (?, ?, 'ADMIN_PLACE_IMAGE')
                """, member, admin));
        rejected("23514", () -> jdbc.update("INSERT INTO media_files(admin_id) VALUES (?)", admin));
        rejected("23514", () -> jdbc.update("INSERT INTO media_files(admin_id, purpose) VALUES (?, 'OTHER')", admin));
        rejected("23514", () -> jdbc.update("""
                INSERT INTO media_files(user_id, purpose) VALUES (?, 'ADMIN_PLACE_IMAGE')
                """, member));
        rejected("23503", () -> jdbc.update("""
                INSERT INTO media_files(admin_id, purpose) VALUES (?, 'ADMIN_PLACE_IMAGE')
                """, Long.MAX_VALUE));
        rejected("23503", () -> jdbc.update("INSERT INTO media_files(user_id) VALUES (?)", Long.MAX_VALUE));
        rejected("23503", () -> jdbc.update("DELETE FROM admins WHERE id = ?", admin));
        rejected("23505", () -> jdbc.update("INSERT INTO media_files(user_id, storage_key) VALUES (?, 'member.jpg')", member));
        rejected("23514", () -> jdbc.update("INSERT INTO media_files(user_id, status) VALUES (?, 'INVALID')", member));
    }

    private long member() {
        return jdbc.queryForObject("INSERT INTO users(username) VALUES ('mediafixture') RETURNING id", Long.class);
    }

    private long admin() {
        return jdbc.queryForObject("""
                INSERT INTO admins(username,password_hash,role,status)
                VALUES ('mediafixture','test-only','OPERATOR','ACTIVE') RETURNING id
                """, Long.class);
    }

    private FluentConfiguration flyway() {
        return Flyway.configure().dataSource(dataSource).locations("classpath:db/migration");
    }

    private static void rejected(String state, Runnable insert) {
        assertThatThrownBy(insert::run).isInstanceOfSatisfying(DataIntegrityViolationException.class,
                error -> assertThat(error.getMostSpecificCause()).isInstanceOfSatisfying(SQLException.class,
                        sql -> assertThat(sql.getSQLState()).isEqualTo(state)));
    }
}
