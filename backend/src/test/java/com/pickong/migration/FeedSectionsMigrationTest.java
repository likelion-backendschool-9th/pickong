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
 * V44(장소 카드, #308)가 기존 게시물을 카드로 옮기는지 확인함
 * V42까지 적용한 DB에 게시물 · 사진 · 장소를 넣고 V44까지 적용함. 이 클래스 전용 컨테이너만 씀
 */
@Testcontainers
class FeedSectionsMigrationTest {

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
    @DisplayName("사진이 있는 게시물: 앞 사진과 장소가 다르면 새 카드 (장소 없음 · 카페 2장 · 식당 · 다시 카페 → 카드 4개)")
    void splitsPhotosIntoCards() {
        flyway("42").migrate();
        long writer = user("v44writer");
        long cafe = place();
        long restaurant = place();
        long feed = feed(writer);
        long p0 = photo(feed, 0, null);
        long p1 = photo(feed, 1, cafe);
        long p2 = photo(feed, 2, cafe);
        long p3 = photo(feed, 3, restaurant);
        long p4 = photo(feed, 4, cafe);

        flyway("44").migrate();

        assertThat(cardPlaces(feed)).containsExactly(null, cafe, restaurant, cafe);
        assertThat(List.of(p0, p1, p2, p3, p4)).extracting(this::cardOf).containsExactly(0, 1, 1, 2, 3);
        // 사진의 장소는 그대로 (카드의 장소와 같음), 본문 나누기는 꺼짐, 카드 본문은 비어 있음
        assertThat(jdbc.queryForObject("SELECT place_id FROM feed_photos WHERE id = ?", Long.class, p3)).isEqualTo(restaurant);
        assertThat(jdbc.queryForObject("SELECT split_content FROM feeds WHERE id = ?", Boolean.class, feed)).isFalse();
        assertThat(jdbc.queryForList("SELECT content FROM feed_sections WHERE feed_id = ?", String.class, feed)).containsOnlyNulls();
    }

    @Test
    @DisplayName("사진이 없는 게시물: 카드 하나. 게시물 장소가 있으면 처음 것을 카드 장소로, 없으면 장소 없는 카드")
    void textOnlyFeedsGetOneCard() {
        flyway("42").migrate();
        long writer = user("v44text");
        long cafe = place();
        long park = place();
        long withPlaces = feed(writer);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?), (?, ?)", withPlaces, cafe, withPlaces, park);
        long plain = feed(writer);

        flyway("44").migrate();

        assertThat(cardPlaces(withPlaces)).containsExactly(cafe);
        assertThat(cardPlaces(plain)).containsExactly((Long) null);
    }

    @Test
    @DisplayName("V44 뒤에는 카드 없는 사진 · 같은 게시물의 같은 카드 순서 · 음수 순서를 DB가 막음")
    void constraints() {
        flyway("44").migrate();
        long writer = user("v44rules");
        long feed = feed(writer);
        long media = jdbc.queryForObject("INSERT INTO media_files (user_id, status, storage_key) VALUES (?, 'UPLOADED', 'feeds/x.jpg') RETURNING id",
                Long.class, writer);
        jdbc.update("INSERT INTO feed_sections (feed_id, sort_order) VALUES (?, 0)", feed);

        assertThatThrownBy(() -> jdbc.update("INSERT INTO feed_photos (feed_id, media_file_id, sort_order) VALUES (?, ?, 0)", feed, media))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO feed_sections (feed_id, sort_order) VALUES (?, 0)", feed))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO feed_sections (feed_id, sort_order) VALUES (?, -1)", feed))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("게시물을 지우면 카드와 사진 연결도 함께 지워짐 (ON DELETE CASCADE)")
    void cascadesWithFeed() {
        flyway("42").migrate();
        long writer = user("v44cascade");
        long feed = feed(writer);
        photo(feed, 0, null);
        flyway("44").migrate();

        jdbc.update("DELETE FROM feeds WHERE id = ?", feed);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM feed_sections WHERE feed_id = ?", Long.class, feed)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feed_photos WHERE feed_id = ?", Long.class, feed)).isZero();
    }

    // 카드 순서대로 카드의 장소 (장소 없는 카드는 null)
    private List<Long> cardPlaces(long feedId) {
        return jdbc.query("SELECT place_id FROM feed_sections WHERE feed_id = ? ORDER BY sort_order",
                (rs, i) -> rs.getObject("place_id", Long.class), feedId);
    }

    // 사진이 속한 카드의 순서
    private int cardOf(long photoId) {
        return jdbc.queryForObject("""
                SELECT s.sort_order FROM feed_photos ph JOIN feed_sections s ON s.id = ph.section_id WHERE ph.id = ?
                """, Integer.class, photoId);
    }

    private long photo(long feedId, int sortOrder, Long placeId) {
        long writer = jdbc.queryForObject("SELECT user_id FROM feeds WHERE id = ?", Long.class, feedId);
        long media = jdbc.queryForObject("INSERT INTO media_files (user_id, status, storage_key) VALUES (?, 'UPLOADED', ?) RETURNING id",
                Long.class, writer, "feeds/" + feedId + "-" + sortOrder + ".jpg");
        return jdbc.queryForObject("INSERT INTO feed_photos (feed_id, media_file_id, sort_order, place_id) VALUES (?, ?, ?, ?) RETURNING id",
                Long.class, feedId, media, sortOrder, placeId);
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
