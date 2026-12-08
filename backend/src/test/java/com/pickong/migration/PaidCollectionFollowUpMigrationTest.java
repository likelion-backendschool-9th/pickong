package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 유료 컬렉션 후속 마이그레이션 (#352): 빈 좌표 차단(V202612080020)과 판매 버전 사진 열(V202612080010).
 * 빈 좌표가 이미 있는 DB에서는 배포를 멈추지 않고 제약을 NOT VALID로 두며, 공개 적격 장소 수에서 그 행을 뺍니다.
 */
@Testcontainers
class PaidCollectionFollowUpMigrationTest {
    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    private static final Set<String> FOLLOW_UPS = Set.of(
            "V202612080010__add_collection_version_place_images.sql",
            "V202612080020__reject_empty_place_locations.sql");

    @Test
    void legacyEmptyPointKeepsTheDeployGoingAndIsNotCountedForSale(@TempDir Path baseline) throws Exception {
        var source = source("test");
        var jdbc = new JdbcTemplate(source);
        copyMigrationsExceptFollowUps(baseline);
        flyway(source).locations("filesystem:" + baseline.toAbsolutePath()).load().migrate();

        long user = jdbc.queryForObject("INSERT INTO users (username) VALUES ('legacyempty') RETURNING id", Long.class);
        long collection = jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility) VALUES (?, 'legacy', 'PUBLIC') RETURNING id
                """, Long.class, user);
        long empty = 0;
        for (int i = 0; i < 3; i++) {
            String location = i == 2 ? "ST_GeogFromText('POINT EMPTY')"
                    : "ST_SetSRID(ST_MakePoint(127, 37.5), 4326)::geography";
            long place = jdbc.queryForObject("""
                    INSERT INTO places (source_type, name, location, category, visibility)
                    VALUES ('SYSTEM', 'p', %s, 'CAFE', 'PUBLIC') RETURNING id
                    """.formatted(location), Long.class);
            long saved = jdbc.queryForObject("""
                    INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id
                    """, Long.class, user, place);
            jdbc.update("""
                    INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order) VALUES (?, ?, ?, ?)
                    """, collection, saved, place, i);
            empty = place;
        }
        assertThat(publicPlaceCount(jdbc, collection)).isEqualTo(3);

        var updated = flyway(source).load();
        updated.migrate();
        updated.validate();

        assertThat(validated(jdbc)).isFalse();
        assertThat(publicPlaceCount(jdbc, collection)).isEqualTo(2);
        long legacy = empty;
        // 옛 행이 남아 있어도 새로 쓰는 빈 좌표는 거절
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', 'new', ST_GeogFromText('POINT EMPTY'), 'CAFE', 'PUBLIC')
                """)).isInstanceOf(DataIntegrityViolationException.class);
        // 옛 빈 좌표 행을 정상 좌표로 고치면 다시 셈
        jdbc.update("UPDATE places SET location = ST_SetSRID(ST_MakePoint(127, 37.6), 4326)::geography WHERE id = ?", legacy);
        assertThat(publicPlaceCount(jdbc, collection)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM places WHERE ST_IsEmpty(location::geometry)", Integer.class))
                .isZero();
    }

    @Test
    void cleanDatabaseValidatesTheConstraintAndVersionPhotosProtectTheirMedia() throws Exception {
        new JdbcTemplate(source("test")).execute("CREATE DATABASE clean_follow_up");
        var source = source("clean_follow_up");
        var jdbc = new JdbcTemplate(source);
        flyway(source).load().migrate();

        assertThat(validated(jdbc)).isTrue();
        assertThat(jdbc.queryForList("""
                SELECT column_name FROM information_schema.columns
                 WHERE table_name = 'collection_version_places' AND column_name IN ('image_url', 'image_media_id')
                 ORDER BY column_name
                """, String.class)).containsExactly("image_media_id", "image_url");
        assertThat(jdbc.queryForObject("""
                SELECT confdeltype FROM pg_constraint WHERE conname = 'fk_collection_version_places_image_media'
                """, String.class)).isEqualTo("r");
    }

    private static int publicPlaceCount(JdbcTemplate jdbc, long collection) {
        return jdbc.queryForObject("SELECT collection_public_place_count(?)", Integer.class, collection);
    }

    private static boolean validated(JdbcTemplate jdbc) {
        return jdbc.queryForObject("""
                SELECT convalidated FROM pg_constraint WHERE conname = 'ck_places_location_not_empty'
                """, Boolean.class);
    }

    private void copyMigrationsExceptFollowUps(Path baseline) throws IOException, URISyntaxException {
        Path migrations = Path.of(getClass().getResource("/db/migration").toURI());
        try (Stream<Path> files = Files.list(migrations)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".sql")).toList()) {
                if (!FOLLOW_UPS.contains(file.getFileName().toString())) {
                    Files.copy(file, baseline.resolve(file.getFileName().toString()));
                }
            }
        }
    }

    private static DriverManagerDataSource source(String database) {
        String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + database + "$1");
        return new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static FluentConfiguration flyway(DriverManagerDataSource source) {
        return Flyway.configure().dataSource(source).locations("classpath:db/migration").outOfOrder(true);
    }
}
