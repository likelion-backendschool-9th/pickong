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
 * V38(사진별 장소, feed_places FK)이 기존 데이터를 맞게 바꾸는지 확인함 (#214)
 * V36까지 적용한 DB에 검증 없이 저장되던 장소 연결을 넣고 V38까지만 적용함. 이 클래스 전용 컨테이너만 씀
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
    @DisplayName("없는 장소 연결은 지우고, 장소가 1개뿐인 게시물만 모든 사진에 그 장소를 채운다 (2개 이상 · 장소 없음은 비워 둠)")
    void cleansAndBackfills() {
        flyway("36").migrate();
        long writer = user("v36writer");
        long cafe = place();
        long park = place();
        long single = feed(writer);
        long many = feed(writer);
        long none = feed(writer);
        long onlyMissing = feed(writer);

        long singleA = photo(single, 0);
        long singleB = photo(single, 1);
        long manyA = photo(many, 0);
        long noneA = photo(none, 0);
        long onlyMissingA = photo(onlyMissing, 0);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", single, cafe);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?), (?, ?)", many, cafe, many, park);
        // 검증이 없던 시절 저장된 없는 장소 id (V4에는 FK가 없었음)
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", onlyMissing, 999_999L);

        // 실행 수는 사이에 들어오는 다른 마이그레이션(V37 등) 때문에 달라져서, V38까지 올라갔는지만 봄
        Flyway upTo38 = flyway("38");
        upTo38.migrate();
        assertThat(upTo38.info().current().getVersion().getVersion()).isEqualTo("38");

        assertThat(placesOf(single)).containsExactly(cafe);
        assertThat(placesOf(many)).containsExactlyInAnyOrder(cafe, park);
        assertThat(placesOf(onlyMissing)).isEmpty();
        assertThat(photoPlace(singleA)).isEqualTo(cafe);
        assertThat(photoPlace(singleB)).isEqualTo(cafe);
        assertThat(photoPlace(manyA)).isNull();
        assertThat(photoPlace(noneA)).isNull();
        assertThat(photoPlace(onlyMissingA)).isNull();
        flyway("38").validate();
    }

    @Test
    @DisplayName("V38 뒤에는 없는 장소를 게시물 장소 · 사진 장소에 넣을 수 없다 (FK)")
    void constraintsAfterMigration() {
        flyway("38").migrate();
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

    private List<Long> placesOf(long feedId) {
        return jdbc.queryForList("SELECT place_id FROM feed_places WHERE feed_id = ?", Long.class, feedId);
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
