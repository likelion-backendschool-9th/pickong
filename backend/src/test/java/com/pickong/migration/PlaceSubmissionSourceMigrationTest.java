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

/** V49부터 V52(dev)를 거쳐 V54으로 업그레이드하면서 기존 데이터를 보존합니다. */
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

        Flyway devSchema = Flyway.configure().dataSource(dataSource).target("52").load();
        devSchema.migrate();
        assertThat(devSchema.info().current().getVersion().getVersion()).isEqualTo("52");

        long creatorApplicationId = jdbc.queryForObject("""
                INSERT INTO creator_applications (user_id, category, intro, plan)
                VALUES (?, 'CAFE', '소개', '계획') RETURNING id
                """, Long.class, userId);
        long collectionId = jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility)
                VALUES (?, '이전 컬렉션', 'PRIVATE') RETURNING id
                """, Long.class, userId);
        long privatePlaceId = jdbc.queryForObject("""
                INSERT INTO places (owner_id, name, source_type, visibility, location)
                VALUES (?, '이전 개인 장소', 'CUSTOM', 'PRIVATE', %s) RETURNING id
                """.formatted(POINT), Long.class, userId);
        long savedPlaceId = jdbc.queryForObject("""
                INSERT INTO saved_places (user_id, place_id, visit_status, memo, source_type)
                VALUES (?, ?, 'VISITED', '이전 메모', 'CUSTOM') RETURNING id
                """, Long.class, userId, privatePlaceId);

        Flyway withSourceTracking = Flyway.configure().dataSource(dataSource).target("54").load();
        withSourceTracking.migrate();
        assertThat(withSourceTracking.info().current().getVersion().getVersion()).isEqualTo("54");
        withSourceTracking.validate();
        assertThat(jdbc.queryForMap("SELECT user_id, status, intro FROM creator_applications WHERE id = ?", creatorApplicationId))
                .containsEntry("user_id", userId).containsEntry("status", "PENDING").containsEntry("intro", "소개");
        assertThat(jdbc.queryForMap("SELECT owner_id, title, visibility FROM collections WHERE id = ?", collectionId))
                .containsEntry("owner_id", userId).containsEntry("title", "이전 컬렉션").containsEntry("visibility", "PRIVATE");
        assertThat(jdbc.queryForMap("SELECT owner_id, source_type, visibility FROM places WHERE id = ?", privatePlaceId))
                .containsEntry("owner_id", userId).containsEntry("source_type", "CUSTOM").containsEntry("visibility", "PRIVATE");
        assertThat(jdbc.queryForMap("SELECT place_id, visit_status, memo FROM saved_places WHERE id = ?", savedPlaceId))
                .containsEntry("place_id", privatePlaceId).containsEntry("visit_status", "VISITED").containsEntry("memo", "이전 메모");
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
