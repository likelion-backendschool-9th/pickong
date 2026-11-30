package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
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
class PlaceHoursSchemaMigrationTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    private static final LocalDate EXCEPTION_DATE = LocalDate.of(2026, 12, 25);
    private static final long MISSING_PLACE = Long.MAX_VALUE;
    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void createIsolatedDatabase() {
        var containerDataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        String database = "place_hours_" + UUID.randomUUID().toString().replace("-", "");
        new JdbcTemplate(containerDataSource).execute("CREATE DATABASE " + database + " TEMPLATE template0");
        String jdbcUrl = POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/" + database);
        dataSource = new DriverManagerDataSource(jdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void migratesAnEmptyPostgisDatabaseAndKeepsThePlaceIndexes() {
        var flyway = flyway().load();
        flyway.migrate();
        flyway.validate();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success AND version IS NOT NULL",
                String.class)).contains("1", "28", "29", "30", "31");
        assertThat(jdbc.queryForObject("SELECT postgis_lib_version()", String.class)).isNotBlank();
        assertThat(jdbc.queryForList("SELECT indexname FROM pg_indexes WHERE tablename = 'places'", String.class))
                .contains("uk_places_public_id", "ix_places_location_geom");
        assertThat(jdbc.queryForList("""
                SELECT indexdef FROM pg_indexes
                WHERE tablename IN ('place_business_hours', 'place_hours_exceptions')
                AND indexname LIKE 'uk_%'
                """, String.class)).anyMatch(index -> index.contains("(place_id, day_of_week)"))
                .anyMatch(index -> index.contains("(place_id, exception_date)"));
        assertThat(jdbc.queryForObject("""
                SELECT indexdef FROM pg_indexes WHERE schemaname = 'public'
                  AND tablename = 'places' AND indexname = 'ix_places_image_media_id'
                """, String.class)).contains("(image_media_id)", "WHERE (image_media_id IS NOT NULL)")
                .doesNotContain("UNIQUE");
        assertHoursTablesEmpty();
    }

    @Test
    void upgradesV21WithoutChangingExistingPlacesOrReferences() {
        flyway().target("21").load().migrate();
        assertThat(jdbc.queryForObject("SELECT to_regclass('public.place_business_hours')::text", String.class)).isNull();
        assertThat(jdbc.queryForObject("SELECT to_regclass('public.place_hours_exceptions')::text", String.class)).isNull();

        long user = insertId("INSERT INTO users (username) VALUES ('hours_member') RETURNING id");
        long place = insertPlace("Existing place");
        long media = insertId("""
                INSERT INTO media_files (user_id, status, storage_key, url)
                VALUES (?, 'UPLOADED', 'fixture.jpg', 'https://example.invalid/fixture.jpg') RETURNING id
                """, user);
        jdbc.update("""
                UPDATE places SET source_type = 'CUSTOM', visibility = 'PRIVATE', owner_id = ?,
                    image_media_id = ?, image_url = 'https://example.invalid/fixture.jpg'
                WHERE id = ?
                """, user, media, place);
        long saved = insertId("INSERT INTO saved_places (user_id, place_id) VALUES (?, ?) RETURNING id", user, place);
        long feed = insertId("INSERT INTO feeds (user_id) VALUES (?) RETURNING id", user);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", feed, place);
        long collection = insertId("INSERT INTO collections (user_id, title) VALUES (?, 'Fixture') RETURNING id", user);
        jdbc.update("""
                INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order)
                VALUES (?, ?, ?, 0)
                """, collection, saved, place);
        jdbc.update("""
                INSERT INTO place_submissions (submitter_user_id, name, category, location, status,
                    reviewed_at, reviewer_admin_id, place_id)
                SELECT ?, name, category, location, 'APPROVED', now(), 1, id FROM places WHERE id = ?
                """, user, place);

        var before = jdbc.queryForMap("SELECT *, ST_AsEWKT(location::geometry) AS coordinates FROM places WHERE id = ?", place);
        var flyway = flyway().load();
        flyway.migrate();
        flyway.validate();

        assertThat(jdbc.queryForMap("SELECT *, ST_AsEWKT(location::geometry) AS coordinates FROM places WHERE id = ?", place))
                .isEqualTo(before);
        for (String table : List.of("saved_places", "feed_places", "collection_places", "place_submissions")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE place_id = ?", Long.class, place))
                    .isEqualTo(1L);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_files WHERE id = ?", Long.class, media)).isEqualTo(1L);
        assertHoursTablesEmpty();
    }

    @Test
    void weeklyHoursAcceptValidBoundariesAndRejectInvalidRows() {
        flyway().load().migrate();
        long place = insertPlace("First place");
        long other = insertPlace("Second place");
        weekly(place, 0, 540, 1020, false);
        weekly(place, 1, 0, 0, true);
        weekly(place, 2, 0, 1440, false);
        weekly(place, 3, 1320, 1560, false);
        weekly(place, 4, 0, 1, false);
        weekly(place, 5, 60, 1500, false);
        weekly(place, 6, 1439, 2879, false);
        weekly(other, 0, 0, 1440, false);

        rejects("23505", "uk_place_business_hours_place_day", () -> weekly(place, 0, 0, 1, false));
        rejects("23503", "fk_place_business_hours_place", () -> weekly(MISSING_PLACE, 1, 0, 1, false));
        rejects("23514", "ck_place_business_hours_day", () -> weekly(other, -1, 0, 1, false));
        rejects("23514", "ck_place_business_hours_day", () -> weekly(other, 7, 0, 1, false));
        rejects("23502", null, () -> weekly(null, 1, 0, 1, false));
        rejects("23502", null, () -> weekly(other, null, 0, 1, false));
        rejects("23502", null, () -> weekly(other, 1, null, 1, false));
        rejects("23502", null, () -> weekly(other, 1, 0, null, false));
        rejects("23502", null, () -> weekly(other, 1, 0, 1, null));
        for (int[] times : new int[][] {{-1, 60}, {1440, 1441}, {60, 60}, {60, 59}, {0, 1441}, {1439, 2880},
                {Integer.MIN_VALUE, Integer.MAX_VALUE}}) {
            rejects("23514", "ck_place_business_hours_time", () -> weekly(other, 1, times[0], times[1], false));
        }
        rejects("23514", "ck_place_business_hours_time", () -> weekly(other, 1, 0, 1, true));
        rejects("23514", "ck_place_business_hours_time", () -> weekly(other, 1, 1, 0, true));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place_business_hours", Long.class)).isEqualTo(8L);
    }

    @Test
    void exceptionHoursAcceptValidRowsAndRejectNullOrInvalidTimes() {
        flyway().load().migrate();
        long place = insertPlace("First place");
        long other = insertPlace("Second place");
        exception(place, EXCEPTION_DATE, false, 540, 1020, "Special hours");
        exception(place, EXCEPTION_DATE.plusDays(1), true, null, null, "Closed");
        exception(place, EXCEPTION_DATE.plusDays(2), false, 0, 1440, null);
        exception(place, EXCEPTION_DATE.plusDays(3), false, 1439, 2879, null);
        exception(other, EXCEPTION_DATE, true, null, null, null);

        LocalDate next = EXCEPTION_DATE.plusDays(1);
        rejects("23505", "uk_place_hours_exceptions_place_date",
                () -> exception(place, EXCEPTION_DATE, true, null, null, null));
        rejects("23503", "fk_place_hours_exceptions_place",
                () -> exception(MISSING_PLACE, next, true, null, null, null));
        rejects("23502", null, () -> exception(other, null, true, null, null, null));
        rejects("23502", null, () -> exception(other, next, null, null, null, null));
        rejects("23514", "ck_place_hours_exceptions_time", () -> exception(other, next, true, 0, null, null));
        rejects("23514", "ck_place_hours_exceptions_time", () -> exception(other, next, true, null, 60, null));
        rejects("23514", "ck_place_hours_exceptions_time", () -> exception(other, next, false, null, 60, null));
        rejects("23514", "ck_place_hours_exceptions_time", () -> exception(other, next, false, 0, null, null));
        rejects("23514", "ck_place_hours_exceptions_time", () -> exception(other, next, false, null, null, null));
        for (int[] times : new int[][] {{-1, 60}, {1440, 1441}, {60, 60}, {60, 59}, {0, 1441}, {1439, 2880}}) {
            rejects("23514", "ck_place_hours_exceptions_time",
                    () -> exception(other, next, false, times[0], times[1], null));
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place_hours_exceptions", Long.class)).isEqualTo(5L);
    }

    @Test
    void softDeletePreservesBothKindsOfHoursAndForeignKeysRestrictPhysicalDeletion() {
        flyway().load().migrate();
        long place = insertPlace("Place with both schedules");
        long weeklyOnly = insertPlace("Place with only weekly hours");
        long exceptionOnly = insertPlace("Place with only an exception");
        weekly(place, 1, 0, 1440, false);
        weekly(weeklyOnly, 1, 0, 1440, false);
        exception(place, EXCEPTION_DATE, true, null, null, null);
        exception(exceptionOnly, EXCEPTION_DATE, false, 0, 1440, null);
        var weeklyRows = jdbc.queryForList("SELECT * FROM place_business_hours WHERE place_id = ?", place);
        var exceptionRows = jdbc.queryForList("SELECT * FROM place_hours_exceptions WHERE place_id = ?", place);

        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", place);
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM places WHERE id = ?", Boolean.class, place))
                .isTrue();
        assertThat(jdbc.queryForList("SELECT * FROM place_business_hours WHERE place_id = ?", place)).isEqualTo(weeklyRows);
        assertThat(jdbc.queryForList("SELECT * FROM place_hours_exceptions WHERE place_id = ?", place)).isEqualTo(exceptionRows);

        rejects("23503", "fk_place_business_hours_place",
                () -> jdbc.update("DELETE FROM places WHERE id = ?", weeklyOnly));
        rejects("23503", "fk_place_hours_exceptions_place",
                () -> jdbc.update("DELETE FROM places WHERE id = ?", exceptionOnly));
        rejects("23505", "place_business_hours_pkey", () -> jdbc.update("""
                INSERT INTO place_business_hours (id, place_id, day_of_week, open_time, close_time, is_closed)
                SELECT id, ?, 2, 0, 1440, false FROM place_business_hours WHERE place_id = ?
                """, exceptionOnly, place));
        rejects("23505", "place_hours_exceptions_pkey", () -> jdbc.update("""
                INSERT INTO place_hours_exceptions (id, place_id, exception_date, is_closed)
                SELECT id, ?, ?, true FROM place_hours_exceptions WHERE place_id = ?
                """, weeklyOnly, EXCEPTION_DATE, exceptionOnly));
    }

    private void assertHoursTablesEmpty() {
        for (String table : List.of("place_business_hours", "place_hours_exceptions")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class)).isZero();
        }
    }

    private long insertPlace(String name) {
        return insertId("""
                INSERT INTO places (name, address, category, source_type, location)
                VALUES (?, 'Fixture address', 'CAFE', 'SYSTEM', ST_SetSRID(ST_MakePoint(126.978, 37.5665), 4326)::geography)
                RETURNING id
                """, name);
    }

    private long insertId(String sql, Object... arguments) {
        return jdbc.queryForObject(sql, Long.class, arguments);
    }

    private void weekly(Long place, Integer day, Integer open, Integer close, Boolean closed) {
        jdbc.update("""
                INSERT INTO place_business_hours (place_id, day_of_week, open_time, close_time, is_closed)
                VALUES (?, ?, ?, ?, ?)
                """, place, day, open, close, closed);
    }

    private void exception(long place, LocalDate date, Boolean closed, Integer open, Integer close, String note) {
        jdbc.update("""
                INSERT INTO place_hours_exceptions (place_id, exception_date, is_closed, open_time, close_time, note)
                VALUES (?, ?, ?, ?, ?, ?)
                """, place, date, closed, open, close, note);
    }

    // JdbcTemplate opens an autocommit connection per statement so failed inserts do not abort later checks.
    private static void rejects(String sqlState, String constraint, Runnable statement) {
        assertThatThrownBy(statement::run).isInstanceOfSatisfying(DataIntegrityViolationException.class,
                failure -> assertThat(failure.getMostSpecificCause()).isInstanceOfSatisfying(SQLException.class, sql -> {
                    assertThat(sql.getSQLState()).isEqualTo(sqlState);
                    if (constraint != null) {
                        assertThat(sql.getMessage()).contains(constraint);
                    }
                }));
    }

    private FluentConfiguration flyway() {
        return Flyway.configure().dataSource(dataSource).locations("classpath:db/migration");
    }
}
