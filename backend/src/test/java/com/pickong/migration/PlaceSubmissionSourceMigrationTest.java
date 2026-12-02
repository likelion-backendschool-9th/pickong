package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** V49에 접수된 제보를 유지하면서 원본별 중복 제약을 추가합니다. */
@Testcontainers
class PlaceSubmissionSourceMigrationTest {

    private static final String POINT = "ST_GeogFromText('SRID=4326;POINT(126.9254 37.5628)')";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    @Test
    void upgradesLegacyRowsAndBlocksOnlyActiveSourceDuplicates() {
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var jdbc = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).target("49").load().migrate();

        long userId = jdbc.queryForObject("INSERT INTO users (username) VALUES ('migrationtester') RETURNING id", Long.class);
        long legacy = jdbc.queryForObject("""
                INSERT INTO place_submissions (submitter_user_id, name, category, image_url, location)
                VALUES (?, '이전 제보', 'SHOP', '/legacy.jpg', %s) RETURNING id
                """.formatted(POINT), Long.class, userId);

        Flyway withSourceTracking = Flyway.configure().dataSource(dataSource).target("51").load();
        withSourceTracking.migrate();
        assertThat(withSourceTracking.info().current().getVersion().getVersion()).isEqualTo("51");
        withSourceTracking.validate();
        assertThat(jdbc.queryForMap("SELECT name, image_url, source_place_public_id FROM place_submissions WHERE id = ?", legacy))
                .containsEntry("name", "이전 제보").containsEntry("image_url", "/legacy.jpg")
                .containsEntry("source_place_public_id", null);

        insertPending(jdbc, userId, null);
        UUID source = UUID.randomUUID();
        long first = insertPending(jdbc, userId, source);
        assertThatThrownBy(() -> insertPending(jdbc, userId, source)).isInstanceOf(DuplicateKeyException.class);

        jdbc.update("""
                UPDATE place_submissions SET status = 'REJECTED', reviewed_at = now(),
                    reviewer_admin_id = 7, reject_reason = '반려' WHERE id = ?
                """, first);
        long next = insertPending(jdbc, userId, source);
        long published = jdbc.queryForObject("""
                INSERT INTO places (name, source_type, location)
                VALUES ('공개 장소', 'SYSTEM', %s) RETURNING id
                """.formatted(POINT), Long.class);
        jdbc.update("""
                UPDATE place_submissions SET status = 'APPROVED', reviewed_at = now(),
                    reviewer_admin_id = 7, place_id = ? WHERE id = ?
                """, published, next);
        assertThatThrownBy(() -> insertPending(jdbc, userId, source)).isInstanceOf(DuplicateKeyException.class);
        assertThat(jdbc.queryForList("SELECT status FROM place_submissions WHERE source_place_public_id = ? ORDER BY id",
                String.class, source)).containsExactly("REJECTED", "APPROVED");
    }

    private static long insertPending(JdbcTemplate jdbc, long userId, UUID source) {
        return jdbc.queryForObject("""
                INSERT INTO place_submissions (submitter_user_id, source_place_public_id, name, category, location)
                VALUES (?, ?, '원본 제보', 'SHOP', %s) RETURNING id
                """.formatted(POINT), Long.class, userId, source);
    }
}
