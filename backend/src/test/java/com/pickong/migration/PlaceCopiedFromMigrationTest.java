package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 남의 내 장소 복제(#509) 마이그레이션을, 이 변경 전 데이터가 있는 DB에 적용했을 때를 확인합니다. 이 클래스 전용 컨테이너만 씀.
 * <p>
 * 변경 전에는 게시물에 올라온 남의 내 장소를 저장하면 원본 장소를 그대로 가리켰습니다. 그대로 두면 원래 게시물이 사라질 때 같이 사라지고,
 * 새 코드로 다시 저장하면 복제본이 생겨 같은 장소가 두 번 저장됩니다. 그래서 그런 행을 회원별 복제본으로 옮깁니다.
 */
@Testcontainers
class PlaceCopiedFromMigrationTest {

    /** 이 변경 바로 전 버전 */
    private static final String BEFORE = "202612071900";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    private JdbcTemplate jdbc;

    private long author;
    private long saver;
    private long another;
    private long shared;
    private long deletedShared;
    private long system;

    @BeforeEach
    void emptyDatabase() {
        jdbc = new JdbcTemplate(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        jdbc.execute("DROP SCHEMA public CASCADE");
        jdbc.execute("CREATE SCHEMA public");
    }

    @Test
    @DisplayName("원본을 그대로 저장한 행은 회원별 복제본으로 옮기고, 저장 기록 · 컬렉션 구성 장소도 함께 맞춘다")
    void movesLegacyRowsToCopies() {
        flyway().target(BEFORE).load().migrate();
        seedBeforeChange();
        long feed = jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', 'PUBLIC') RETURNING id",
                Long.class, author);
        long saverRow = jdbc.queryForObject("""
                INSERT INTO saved_places (user_id, place_id, source_type, source_feed_id, memo, visit_status, visited_at)
                VALUES (?, ?, 'FEED', ?, '다음에 가 볼 곳', 'VISITED', now()) RETURNING id
                """, Long.class, saver, shared, feed);
        long anotherRow = saved(another, shared);
        long collection = jdbc.queryForObject(
                "INSERT INTO collections (owner_id, title, visibility, place_count) VALUES (?, '산책', 'PUBLIC', 1) RETURNING id",
                Long.class, saver);
        long member = jdbc.queryForObject("""
                INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order) VALUES (?, ?, ?, 0) RETURNING id
                """, Long.class, collection, saverRow, shared);

        flyway().load().migrate();

        Map<String, Object> copy = copyOf(saver, shared);
        assertThat(copy).containsEntry("source_type", "CUSTOM").containsEntry("visibility", "PRIVATE")
                .containsEntry("name", "노을 벤치").containsEntry("category", "PARK").containsEntry("description", "산책길 끝")
                .containsEntry("address", "성수동").containsEntry("deleted_at", null);
        long copyId = (long) copy.get("id");
        assertThat(jdbc.queryForObject("""
                SELECT ST_Equals(c.location::geometry, o.location::geometry) AND c.region IS NOT DISTINCT FROM o.region
                  FROM places c JOIN places o ON o.id = c.copied_from_place_id WHERE c.id = ?
                """, Boolean.class, copyId)).isTrue();

        // 저장 장소는 복제본을 가리키고, 출처 · 메모 · 방문 기록은 그대로
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT place_id, source_type, source_feed_id, memo, visit_status FROM saved_places WHERE id = ?", saverRow);
        assertThat(row).containsEntry("place_id", copyId).containsEntry("source_type", "FEED")
                .containsEntry("source_feed_id", feed).containsEntry("memo", "다음에 가 볼 곳").containsEntry("visit_status", "VISITED");
        assertThat(jdbc.queryForObject("SELECT place_id FROM collection_places WHERE id = ?", Long.class, member)).isEqualTo(copyId);

        // 다른 회원은 자기 복제본
        long anotherCopy = (long) copyOf(another, shared).get("id");
        assertThat(anotherCopy).isNotEqualTo(copyId);
        assertThat(placeOf(anotherRow)).isEqualTo(anotherCopy);
        // 원본은 그대로 작성자 것
        assertThat(jdbc.queryForObject("SELECT owner_id FROM places WHERE id = ?", Long.class, shared)).isEqualTo(author);
    }

    @Test
    @DisplayName("작성자 본인 저장 · SYSTEM 장소 · 지워진 원본은 옮기지 않는다")
    void leavesOtherRowsAsIs() {
        flyway().target(BEFORE).load().migrate();
        seedBeforeChange();
        long authorRow = saved(author, shared);
        long systemRow = saved(saver, system);
        long deletedRow = saved(saver, deletedShared);

        flyway().load().migrate();

        assertThat(placeOf(authorRow)).isEqualTo(shared);
        assertThat(placeOf(systemRow)).isEqualTo(system);
        assertThat(placeOf(deletedRow)).isEqualTo(deletedShared);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM places WHERE copied_from_place_id IS NOT NULL", Integer.class)).isZero();
    }

    @Test
    @DisplayName("옮긴 뒤에는 같은 회원 · 같은 원본의 살아 있는 복제본을 하나만 둘 수 있다. 지운 복제본은 다시 만들 수 있다")
    void oneLiveCopyPerMember() {
        flyway().target(BEFORE).load().migrate();
        seedBeforeChange();
        saved(saver, shared);
        flyway().load().migrate();
        long copyId = (long) copyOf(saver, shared).get("id");

        assertThatThrownBy(() -> insertCopy(saver, shared)).isInstanceOf(DuplicateKeyException.class);
        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", copyId);
        insertCopy(saver, shared);
    }

    /** 변경 전 데이터: 작성자의 내 장소(게시물에 공유됨), 지워진 내 장소, SYSTEM 장소, 저장한 회원 둘 */
    private void seedBeforeChange() {
        author = user("author");
        saver = user("saver");
        another = user("another");
        shared = jdbc.queryForObject("""
                INSERT INTO places (source_type, visibility, owner_id, name, address, location, category, description)
                VALUES ('CUSTOM', 'PRIVATE', ?, '노을 벤치', '성수동', ST_SetSRID(ST_MakePoint(127.0525, 37.5446), 4326)::geography,
                        'PARK', '산책길 끝')
                RETURNING id
                """, Long.class, author);
        deletedShared = jdbc.queryForObject("""
                INSERT INTO places (source_type, visibility, owner_id, name, location, category, deleted_at)
                VALUES ('CUSTOM', 'PRIVATE', ?, '지운 장소', ST_SetSRID(ST_MakePoint(127.05, 37.54), 4326)::geography, 'ETC', now())
                RETURNING id
                """, Long.class, author);
        system = jdbc.queryForObject("""
                INSERT INTO places (source_type, visibility, name, location, category)
                VALUES ('SYSTEM', 'PUBLIC', '카페', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE')
                RETURNING id
                """, Long.class);
    }

    private void insertCopy(long ownerId, long sourceId) {
        jdbc.update("""
                INSERT INTO places (source_type, visibility, owner_id, copied_from_place_id, name, location, category)
                SELECT 'CUSTOM', 'PRIVATE', ?, id, name, location, category FROM places WHERE id = ?
                """, ownerId, sourceId);
    }

    private Map<String, Object> copyOf(long ownerId, long sourceId) {
        return jdbc.queryForMap("""
                SELECT id, source_type, visibility, name, category, description, address, deleted_at
                  FROM places WHERE owner_id = ? AND copied_from_place_id = ?
                """, ownerId, sourceId);
    }

    private long saved(long userId, long placeId) {
        return jdbc.queryForObject("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id",
                Long.class, userId, placeId);
    }

    private long placeOf(long savedPlaceId) {
        return jdbc.queryForObject("SELECT place_id FROM saved_places WHERE id = ?", Long.class, savedPlaceId);
    }

    private long user(String username) {
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }

    private org.flywaydb.core.api.configuration.FluentConfiguration flyway() {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration");
    }
}
