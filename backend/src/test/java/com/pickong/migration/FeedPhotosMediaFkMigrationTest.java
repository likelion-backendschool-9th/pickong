package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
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
 * V25(feed_photos → media_files FK · UNIQUE)가 예전 코드로 들어갈 수 있었던 잘못된 연결만 지우고 정상 연결은 남기는지 확인함 (#212, PR #213 리뷰 2번)
 * V24까지 적용한 DB에 검사 없이 저장되던 연결을 넣고 V25를 적용함. 이 클래스 전용 컨테이너만 씀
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
    @DisplayName("없는 사진 · 남의 사진 · 확인 전 · 실패 사진의 연결을 지우고, 중복은 정상 연결 중 먼저 연결한 것만 남긴다")
    void removesOnlyInvalidLinks() {
        flyway("24").migrate();
        long writer = user("v25writer");
        long other = user("v25other");
        long feedA = feed(writer);
        long feedB = feed(writer);
        long othersFeed = feed(other);

        long ok = link(feedA, media(writer, "UPLOADED"));
        long processed = link(feedB, media(writer, "PROCESSED"));
        long othersPhoto = link(feedA, media(other, "UPLOADED"));
        long pending = link(feedA, media(writer, "PENDING"));
        long failed = link(feedB, media(writer, "FAILED"));
        long shared = media(writer, "UPLOADED");
        long sharedFirst = link(feedA, shared);
        long sharedLater = link(feedB, shared);
        long missing = link(feedB, Long.MAX_VALUE);
        // 같은 사진이 남의 게시물에 먼저, 주인 게시물에 나중에 연결된 경우: 정상인 나중 연결이 남아야 됨
        long othersMedia = media(other, "UPLOADED");
        long wrongFirst = link(feedA, othersMedia);
        long rightLater = link(othersFeed, othersMedia);

        assertThat(flyway(null).migrate().migrationsExecuted).isPositive();

        assertThat(remainingLinks()).containsExactlyInAnyOrder(ok, processed, sharedFirst, rightLater)
                .doesNotContain(othersPhoto, pending, failed, sharedLater, missing, wrongFirst);
        // 사진 기록은 지우지 않음 (연결만 정리). 만든 사진 7개가 그대로 ('없는 사진'은 기록이 없음)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_files", Integer.class)).isEqualTo(7);
        flyway(null).validate();
    }

    @Test
    @DisplayName("V25 뒤에는 없는 사진 연결(FK)과 한 사진을 두 게시물에 연결하는 것(UNIQUE)을 DB가 막는다")
    void constraintsAfterMigration() {
        // V25의 제약만 봄. 최신까지 올리면 V44의 "사진은 카드에 속함(section_id NOT NULL)"이 먼저 걸려서 V25까지만 (#308)
        flyway("25").migrate();
        long writer = user("v25after");
        long photo = media(writer, "UPLOADED");
        link(feed(writer), photo);
        long another = feed(writer);

        assertThatThrownBy(() -> link(another, photo)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> link(another, Long.MAX_VALUE)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private List<Long> remainingLinks() {
        return jdbc.queryForList("SELECT id FROM feed_photos", Long.class);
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

    private Flyway flyway(String target) {
        var configuration = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration");
        if (target != null) {
            configuration.target(target);
        }
        return configuration.load();
    }
}
