package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 게시물 장소 · 사진별 장소 FK를 DB가 지키는지 확인함 (#214). 이 클래스 전용 컨테이너만 씀
 */
@Testcontainers
class FeedPhotoPlacesMigrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyDatabase() {
        jdbc = new JdbcTemplate(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        jdbc.execute("DROP SCHEMA public CASCADE");
        jdbc.execute("CREATE SCHEMA public");
    }

    @Test
    @DisplayName("없는 장소를 게시물 장소 · 사진 장소에 넣을 수 없다 (FK)")
    void constraintsAfterMigration() {
        flyway().migrate();
        long feed = feed(user("v38after"));
        long photo = photo(feed, 0);

        assertThatThrownBy(() -> jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", feed, 999_999L))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE feed_photos SET place_id = ? WHERE id = ?", 999_999L, photo))
                .isInstanceOf(DataIntegrityViolationException.class);
        long real = place();
        jdbc.update("UPDATE feed_photos SET place_id = ? WHERE id = ?", real, photo);
        assertThat(photoPlace(photo)).isEqualTo(real);
    }

    private Long photoPlace(long photoId) {
        return jdbc.queryForObject("SELECT place_id FROM feed_photos WHERE id = ?", Long.class, photoId);
    }

    private long photo(long feedId, int sortOrder) {
        long writer = jdbc.queryForObject("SELECT user_id FROM feeds WHERE id = ?", Long.class, feedId);
        long media = jdbc.queryForObject("INSERT INTO media_files (user_id, status, storage_key, url) VALUES (?, 'UPLOADED', ?, 'u') RETURNING id",
                Long.class, writer, "feeds/" + feedId + "-" + sortOrder + ".jpg");
        return jdbc.queryForObject("INSERT INTO feed_photos (feed_id, media_file_id, sort_order) VALUES (?, ?, ?) RETURNING id",
                Long.class, feedId, media, sortOrder);
    }

    private long place() {
        return jdbc.queryForObject("""
                INSERT INTO places (name, location, source_type, visibility)
                VALUES ('장소', ST_SetSRID(ST_MakePoint(126.97, 37.56), 4326)::geography, 'SYSTEM', 'PUBLIC') RETURNING id
                """, Long.class);
    }

    private long feed(long userId) {
        return jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', 'PUBLIC') RETURNING id",
                Long.class, userId);
    }

    private long user(String username) {
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }

    private Flyway flyway() {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load();
    }
}
