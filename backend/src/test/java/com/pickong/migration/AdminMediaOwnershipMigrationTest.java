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
        assertThat(jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success", String.class))
                .contains("1", "28", "29", "30", "31");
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

    @Test
    void upgradeKeepsMemberPhotosAndReferencesIncludingExistingOrphans() {
        flyway().target("28").load().migrate();
        long member = member();
        long photo = jdbc.queryForObject("""
                INSERT INTO media_files(user_id, status, storage_key, url, mime_type, size_bytes)
                VALUES (?, 'UPLOADED', 'legacy.jpg', 'https://example.invalid/legacy.jpg', 'image/jpeg', 42) RETURNING id
                """, Long.class, member);
        jdbc.update("INSERT INTO media_files(user_id, status, storage_key) VALUES (?, 'FAILED', 'failed.jpg')", member);
        jdbc.update("""
                INSERT INTO media_files(user_id, status, purpose, storage_key)
                VALUES (?, 'UPLOADED', 'MESSAGE', 'messages/fixture.jpg')
                """, member);
        long feed = jdbc.queryForObject("INSERT INTO feeds(user_id) VALUES (?) RETURNING id", Long.class, member);
        jdbc.update("INSERT INTO feed_photos(feed_id, media_file_id) VALUES (?, ?)", feed, photo);
        for (long reference : new long[] {photo, Long.MAX_VALUE}) {
            jdbc.update("""
                    INSERT INTO places (name, category, source_type, location, image_media_id)
                    VALUES ('Existing', 'CAFE', 'CUSTOM', 'SRID=4326;POINT(126.978 37.5665)'::geography, ?)
                    """, reference);
        }
        String existingColumns = """
                SELECT id, user_id, status, storage_key, url, mime_type, size_bytes, purpose, created_at, updated_at
                FROM media_files ORDER BY id
                """;
        String previousHistory = "SELECT version, checksum FROM flyway_schema_history WHERE version NOT IN ('29', '30', '31') ORDER BY installed_rank";
        var mediaBefore = jdbc.queryForList(existingColumns);
        var historyBefore = jdbc.queryForList(previousHistory);
        var placesBefore = jdbc.queryForList("SELECT id, image_media_id FROM places ORDER BY id");
        var photosBefore = jdbc.queryForList("SELECT * FROM feed_photos");

        // V28 → 관리자 지도 마이그레이션(V29~V31)까지만 올림. 최신까지 올리면 뒤에 추가된 마이그레이션(V33 등) 수만큼 결과가 달라짐
        var flyway = flyway().target("31").load();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(3);
        flyway.validate();
        assertThat(jdbc.queryForList(existingColumns)).isEqualTo(mediaBefore);
        assertThat(jdbc.queryForList(previousHistory)).isEqualTo(historyBefore);
        assertThat(jdbc.queryForList("SELECT id, image_media_id FROM places ORDER BY id")).isEqualTo(placesBefore);
        assertThat(jdbc.queryForList("SELECT * FROM feed_photos")).isEqualTo(photosBefore);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_files WHERE admin_id IS NOT NULL",
                Long.class)).isZero();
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
