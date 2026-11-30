package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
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

/** V35: 장소 카테고리 마스터와 places.category FK. 기존 데이터를 맞춘 뒤 FK를 거는지 확인합니다. */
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
    void upgradeNormalizesExistingCategoriesBeforeAddingForeignKey() {
        flyway().target("34").load().migrate();
        Map<String, String> before = Map.of(
                "그대로", "CAFE",
                "소문자", "restaurant",
                "공백", " shop ",
                "모름", "FOOD",
                "빈칸", "");
        before.forEach(this::insertPlace);

        // 검증 대상인 V35까지만 올립니다. 뒤에 마이그레이션이 늘어나도 개수가 바뀌지 않습니다.
        var flyway = flyway().target("35").load();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(1);
        flyway.validate();

        assertThat(categoryOf("그대로")).isEqualTo("CAFE");
        assertThat(categoryOf("소문자")).isEqualTo("RESTAURANT");
        assertThat(categoryOf("공백")).isEqualTo("SHOP");
        assertThat(categoryOf("모름")).isEqualTo("ETC");
        assertThat(categoryOf("빈칸")).isEqualTo("ETC");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM places", Integer.class)).isEqualTo(before.size());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place_categories", Integer.class)).isEqualTo(10);
    }

    @Test
    void foreignKeyRejectsUnknownCategoryAfterMigration() {
        flyway().load().migrate();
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
