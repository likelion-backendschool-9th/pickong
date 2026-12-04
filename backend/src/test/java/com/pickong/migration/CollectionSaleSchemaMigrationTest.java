package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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

@Testcontainers
class CollectionSaleSchemaMigrationTest {
    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    @Test
    void migratesExistingFreeRowsAndEnforcesSaleChecks(@TempDir Path baseline) throws IOException {
        var source = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var jdbc = new JdbcTemplate(source);
        for (String migration : List.of("V1__init_schema.sql", "V2__init_seed_data.sql",
                "V202612032300__add_media_files_owner_deleted_at.sql",
                "V202612040033__recount_feed_count_without_hidden.sql")) {
            try (var resource = getClass().getResourceAsStream("/db/migration/" + migration)) {
                Files.copy(resource, baseline.resolve(migration));
            }
        }
        flyway(source).locations("filesystem:" + baseline.toAbsolutePath()).load().migrate();
        long user = jdbc.queryForObject("INSERT INTO users (username) VALUES ('saletest') RETURNING id", Long.class);
        long collection = jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, is_listed)
                VALUES (?, 'legacy free', 'PRIVATE', FALSE) RETURNING id
                """, Long.class, user);
        var updated = flyway(source).load();
        updated.migrate();
        updated.validate();
        assertThat(jdbc.queryForMap("""
                SELECT title, price, visibility, is_listed, sale_enabled FROM collections WHERE id = ?
                """, collection))
                .containsEntry("title", "legacy free").containsEntry("visibility", "PRIVATE")
                .containsEntry("price", null).containsEntry("is_listed", false).containsEntry("sale_enabled", false);
        assertThatThrownBy(() -> jdbc.update("UPDATE collections SET sale_enabled = TRUE WHERE id = ?", collection))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE collections SET price = 500 WHERE id = ?", collection))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                UPDATE collections SET visibility = 'PUBLIC', price = 550 WHERE id = ?
                """, collection)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private static FluentConfiguration flyway(DriverManagerDataSource source) {
        return Flyway.configure().dataSource(source).locations("classpath:db/migration").outOfOrder(true);
    }
}
