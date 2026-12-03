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
 * 게시물 사진 → 사진 기록 FK · UNIQUE를 DB가 지키는지 확인함 (#212). 이 클래스 전용 컨테이너만 씀
 */
@Testcontainers
class FeedPhotosMediaFkMigrationTest {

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
    @DisplayName("없는 사진 연결(FK)과 한 사진을 두 게시물에 연결하는 것(UNIQUE)을 DB가 막는다")
    void constraintsAfterMigration() {
        flyway().migrate();
        long writer = user("v25after");
        long photo = media(writer, "UPLOADED");
        link(feed(writer), photo);
        long another = feed(writer);

        assertThatThrownBy(() -> link(another, photo)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> link(another, Long.MAX_VALUE)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private long user(String username) {
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }

    private long feed(long userId) {
        return jdbc.queryForObject("INSERT INTO feeds (user_id, content) VALUES (?, 'f') RETURNING id", Long.class, userId);
    }

    private long media(long userId, String status) {
        return jdbc.queryForObject("INSERT INTO media_files (user_id, status) VALUES (?, ?) RETURNING id",
                Long.class, userId, status);
    }

    private long link(long feedId, long mediaId) {
        return jdbc.queryForObject("INSERT INTO feed_photos (feed_id, media_file_id) VALUES (?, ?) RETURNING id",
                Long.class, feedId, mediaId);
    }

    private Flyway flyway() {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load();
    }
}
