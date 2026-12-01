package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * V26이 그동안 갱신되지 않은 users.feed_count를 삭제되지 않은 게시물 수로 맞추는지 확인함 (#184)
 * V25까지 적용한 DB에 틀어진 값을 넣고 V26을 적용함. 이 클래스 전용 컨테이너만 씀
 */
@Testcontainers
class FeedCountRecountMigrationTest {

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
    @DisplayName("삭제되지 않은 게시물만 공개 범위 · 숨김 상관없이 세고, 게시물이 없거나 이미 맞는 회원은 그대로")
    void recountsFeedCount() {
        flyway("25").migrate();
        long writer = user("v26writer", 0);
        long overCounted = user("v26over", 5);
        long none = user("v26none", 0);
        feed(writer, "PUBLIC", false, false);
        feed(writer, "PRIVATE", false, false);
        feed(writer, "FOLLOWERS", true, false);
        feed(writer, "PUBLIC", false, true);
        feed(overCounted, "PUBLIC", false, false);

        // V26의 규칙만 봄 (나만 보기를 빼는 V39는 아래 테스트)
        flyway("26").migrate();

        assertThat(feedCount(writer)).isEqualTo(3);
        assertThat(feedCount(overCounted)).isEqualTo(1);
        assertThat(feedCount(none)).isZero();
        flyway("26").validate();
    }

    @Test
    @DisplayName("V39: 나만 보기 게시물은 빼고 다시 셈 (전체 공개 · 팔로워 공개 · 숨김은 셈, 삭제는 안 셈) (#233)")
    void recountsWithoutPrivate() {
        flyway("38").migrate();
        long writer = user("v39writer", 4);
        long onlyPrivate = user("v39private", 1);
        feed(writer, "PUBLIC", false, false);
        feed(writer, "FOLLOWERS", true, false);
        feed(writer, "PRIVATE", false, false);
        feed(writer, "PUBLIC", false, true);
        feed(onlyPrivate, "PRIVATE", false, false);

        flyway("39").migrate();

        assertThat(feedCount(writer)).isEqualTo(2);
        assertThat(feedCount(onlyPrivate)).isZero();
        flyway("39").validate();
    }

    private long user(String username, long feedCount) {
        return jdbc.queryForObject("INSERT INTO users (username, email, feed_count) VALUES (?, ?, ?) RETURNING id",
                Long.class, username, username + "@example.com", feedCount);
    }

    private void feed(long userId, String visibility, boolean hidden, boolean deleted) {
        jdbc.update("""
                INSERT INTO feeds (user_id, content, visibility, hidden_at, deleted_at)
                VALUES (?, 'f', ?, CASE WHEN ? THEN now() END, CASE WHEN ? THEN now() END)
                """, userId, visibility, hidden, deleted);
    }

    private long feedCount(long userId) {
        return jdbc.queryForObject("SELECT feed_count FROM users WHERE id = ?", Long.class, userId);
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
