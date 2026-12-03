package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

/** 장소 카테고리 마스터(초기 데이터 10개)와 places.category FK를 확인합니다. */
@Testcontainers
class PlaceCategoriesMigrationTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void freshDatabase() {
        var control = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        String database = "categories_" + UUID.randomUUID().toString().replace("-", "");
        control.execute("CREATE DATABASE " + database + " TEMPLATE template0");
        dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(),
                "/" + database), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void foreignKeyRejectsUnknownCategoryAfterMigration() {
        flyway().load().migrate();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place_categories", Integer.class)).isEqualTo(10);
        insertPlace("정상", "PARK");
        assertThat(categoryOf("정상")).isEqualTo("PARK");
        assertThatThrownBy(() -> insertPlace("모름", "FOOD")).isInstanceOf(DataIntegrityViolationException.class);
        // 기본값 ETC는 마스터에 있어 카테고리 없이 넣어도 됩니다.
        jdbc.update("""
                INSERT INTO places (name, source_type, location)
                VALUES ('기본값', 'SYSTEM', 'SRID=4326;POINT(126.978 37.5665)'::geography)
                """);
        assertThat(categoryOf("기본값")).isEqualTo("ETC");
    }

    private void insertPlace(String name, String category) {
        jdbc.update("""
                INSERT INTO places (name, category, source_type, location)
                VALUES (?, ?, 'SYSTEM', 'SRID=4326;POINT(126.978 37.5665)'::geography)
                """, name, category);
    }

    private String categoryOf(String name) {
        return jdbc.queryForObject("SELECT category FROM places WHERE name = ?", String.class, name);
    }

    private FluentConfiguration flyway() {
        return Flyway.configure().dataSource(dataSource).locations("classpath:db/migration");
    }
}
