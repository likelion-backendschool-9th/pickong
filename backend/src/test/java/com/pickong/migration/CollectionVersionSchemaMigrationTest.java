package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class CollectionVersionSchemaMigrationTest {
    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    @Test
    void upgradesStepThreeAndPreservesExistingFreeAndPaidRows(@TempDir Path baseline) throws IOException {
        var source = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var jdbc = new JdbcTemplate(source);
        for (String file : List.of("V1__init_schema.sql", "V2__init_seed_data.sql",
                "V202612032300__add_media_files_owner_deleted_at.sql",
                "V202612040033__recount_feed_count_without_hidden.sql",
                "V202612040933__add_collection_sale_enabled.sql")) {
            try (var resource = getClass().getResourceAsStream("/db/migration/" + file)) {
                Files.copy(resource, baseline.resolve(file));
            }
        }
        Flyway.configure().dataSource(source).locations("filesystem:" + baseline.toAbsolutePath())
                .outOfOrder(true).load().migrate();
        long user = jdbc.queryForObject("INSERT INTO users (username) VALUES ('snapshotfixture') RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO collections(owner_id,title,visibility,is_listed,price,sale_enabled)
                VALUES (?, 'free', 'PRIVATE', FALSE, NULL, FALSE), (?, 'paid', 'PUBLIC', TRUE, 3500, TRUE)
                """, user, user);
        var flyway = Flyway.configure().dataSource(source).locations("classpath:db/migration").outOfOrder(true).load();
        flyway.migrate();
        flyway.validate();

        assertThat(jdbc.queryForMap("SELECT price, visibility, sale_enabled, is_listed FROM collections WHERE title = 'free'"))
                .containsEntry("price", null).containsEntry("visibility", "PRIVATE")
                .containsEntry("sale_enabled", false).containsEntry("is_listed", false);
        assertThat(jdbc.queryForMap("SELECT price, visibility, sale_enabled, is_listed FROM collections WHERE title = 'paid'"))
                .containsEntry("price", 3500).containsEntry("visibility", "PUBLIC")
                .containsEntry("sale_enabled", true).containsEntry("is_listed", true);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_versions", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_version_places", Integer.class)).isZero();
        assertThatThrownBy(() -> jdbc.update("UPDATE collections SET price = 555 WHERE title = 'paid'"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO collection_versions(collection_id,version_no,title,place_count,pin_color,
                                                fingerprint_version,content_fingerprint)
                SELECT id,1,'invalid hash',0,'GREEN',1,? FROM collections WHERE title = 'paid'
                """, new byte[31])).isInstanceOf(DataIntegrityViolationException.class);
    }
}
