package com.pickong.savedplace.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import com.pickong.user.application.port.in.UserWithdrawalUseCase;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 탈퇴 익명화(UserWithdrawalUseCase.anonymize) → UserWithdrawnEvent → SavedPlaceWithdrawalListener 흐름을 실제로 확인합니다 (#357).
 * 다른 모듈의 탈퇴 리스너(컬렉션 소프트 삭제 포함)와 한 트랜잭션에서 함께 돌아 FK 오류 없이 끝나는지도 봅니다.
 * <p>
 * anonymize가 자기 트랜잭션에서 커밋하므로 롤백 방식이 아닙니다. 끝나면 넣은 행만 지웁니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SavedPlaceWithdrawalIntegrationTest {

    @Autowired
    UserWithdrawalUseCase withdrawals;

    @Autowired
    SavedPlaceCommandUseCase savedPlaces;

    @Autowired
    JdbcTemplate jdbc;

    /** 나눠 지우기 테스트에서 넣은 장소 이름 (뒤에 회원 id를 붙여 이 테스트 것만 지움) */
    private static final String BULK_PLACE = "탈퇴 정리 대량 장소 ";

    private long me;
    private long other;
    private long cafe;
    private long park;
    private long myCollection;
    private long othersCollection;
    private long othersSaved;

    @BeforeEach
    void setUp() {
        me = user();
        other = user();
        // 탈퇴 신청 후 30일이 지나 익명화할 때가 된 회원
        jdbc.update("UPDATE users SET status = 'WITHDRAWN_PENDING', withdrawal_requested_at = now() - interval '31 days' WHERE id = ?", me);
        cafe = place("카페", "CAFE");
        park = place("공원", "PARK");

        // 내 저장 장소 두 곳. 한 곳에는 사진을 붙이고 내 컬렉션에 담음
        long mySavedCafe = saved(me, cafe);
        saved(me, park);
        long media = jdbc.queryForObject("""
                INSERT INTO media_files (user_id, status, storage_key, url, purpose)
                VALUES (?, 'UPLOADED', ?, 'u', 'SAVED_PLACE') RETURNING id
                """, Long.class, me, "saved-places/" + UUID.randomUUID() + ".webp");
        jdbc.update("INSERT INTO saved_place_photos (saved_place_id, media_id, position) VALUES (?, ?, 0)", mySavedCafe, media);
        myCollection = collection(me);
        put(myCollection, mySavedCafe, cafe);

        // 다른 회원이 내 컬렉션에서 가져간 저장 장소와 그 회원의 컬렉션
        othersSaved = jdbc.queryForObject("""
                INSERT INTO saved_places (user_id, place_id, source_type, source_collection_id)
                VALUES (?, ?, 'COLLECTION', ?) RETURNING id
                """, Long.class, other, cafe, myCollection);
        othersCollection = collection(other);
        put(othersCollection, othersSaved, cafe);
    }

    @AfterEach
    void tearDown() {
        for (long id : new long[] {me, other}) {
            jdbc.update("DELETE FROM collection_places cp USING collections c WHERE c.id = cp.collection_id AND c.owner_id = ?", id);
            jdbc.update("DELETE FROM saved_places WHERE user_id = ?", id);
        }
        for (long id : new long[] {me, other}) {
            jdbc.update("DELETE FROM collections WHERE owner_id = ?", id);
            jdbc.update("DELETE FROM media_files WHERE user_id = ?", id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
        jdbc.update("DELETE FROM places WHERE id IN (?, ?)", cafe, park);
        jdbc.update("DELETE FROM places WHERE name = ?", BULK_PLACE + me);
    }

    @Test
    @DisplayName("익명화하면 그 회원의 저장 장소 · 사진 연결 · 컬렉션 구성 장소가 지워지고, 다른 회원 것은 그대로다")
    void deletesOnlyWithdrawnUsersSavedPlaces() {
        assertThat(withdrawals.anonymize(me)).isTrue();

        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, me)).isEqualTo("WITHDRAWN");
        assertThat(count("SELECT count(*) FROM saved_places WHERE user_id = ?", me)).isZero();
        assertThat(count("""
                SELECT count(*) FROM saved_place_photos p JOIN media_files m ON m.id = p.media_id WHERE m.user_id = ?
                """, me)).isZero();
        assertThat(count("SELECT count(*) FROM collection_places WHERE collection_id = ?", myCollection)).isZero();

        // 남이 내 컬렉션에서 가져간 저장 장소는 그 회원의 것: 출처 컬렉션까지 그대로 (컬렉션은 소프트 삭제라 SET NULL도 일어나지 않음)
        assertThat(jdbc.queryForObject("SELECT source_collection_id FROM saved_places WHERE id = ?", Long.class, othersSaved))
                .isEqualTo(myCollection);
        assertThat(count("SELECT count(*) FROM collection_places WHERE collection_id = ?", othersCollection)).isOne();
    }

    @Test
    @DisplayName("다시 불러도 결과가 같다 (이미 지웠으면 아무것도 하지 않음)")
    void idempotent() {
        assertThat(withdrawals.anonymize(me)).isTrue();

        savedPlaces.deleteAllOf(me);

        assertThat(count("SELECT count(*) FROM saved_places WHERE user_id = ?", me)).isZero();
        assertThat(count("SELECT count(*) FROM saved_places WHERE user_id = ?", other)).isOne();
    }

    @Test
    @DisplayName("저장 장소가 없는 회원도 익명화된다")
    void nothingToDelete() {
        jdbc.update("DELETE FROM collection_places WHERE collection_id = ?", myCollection);
        jdbc.update("DELETE FROM saved_places WHERE user_id = ?", me);

        assertThat(withdrawals.anonymize(me)).isTrue();
        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, me)).isEqualTo("WITHDRAWN");
    }

    @Test
    @DisplayName("저장 장소가 1,000곳을 넘어도 나눠서 모두 지운다 (컬렉션 구성 장소 포함)")
    void deletesInChunks() {
        jdbc.update("""
                INSERT INTO places (source_type, name, location, category, visibility)
                SELECT 'SYSTEM', ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC'
                  FROM generate_series(1, 1500)
                """, BULK_PLACE + me);
        jdbc.update("""
                INSERT INTO saved_places (user_id, place_id, source_type)
                SELECT ?, id, 'SEARCH' FROM places WHERE name = ?
                """, me, BULK_PLACE + me);
        // 마지막 묶음에 들어가는 저장 장소도 컬렉션에 담아 둠
        long last = jdbc.queryForObject("SELECT max(id) FROM saved_places WHERE user_id = ?", Long.class, me);
        long lastPlace = jdbc.queryForObject("SELECT place_id FROM saved_places WHERE id = ?", Long.class, last);
        jdbc.update("INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order) VALUES (?, ?, ?, 1)",
                myCollection, last, lastPlace);

        assertThat(withdrawals.anonymize(me)).isTrue();

        assertThat(count("SELECT count(*) FROM saved_places WHERE user_id = ?", me)).isZero();
        assertThat(count("SELECT count(*) FROM collection_places WHERE collection_id = ?", myCollection)).isZero();
    }

    private int count(String sql, long id) {
        return jdbc.queryForObject(sql, Integer.class, id);
    }

    private long saved(long userId, long placeId) {
        return jdbc.queryForObject("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id",
                Long.class, userId, placeId);
    }

    private long collection(long ownerId) {
        return jdbc.queryForObject("INSERT INTO collections (owner_id, title, visibility) VALUES (?, '컬렉션', 'PUBLIC') RETURNING id",
                Long.class, ownerId);
    }

    private void put(long collectionId, long savedPlaceId, long placeId) {
        jdbc.update("INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order) VALUES (?, ?, ?, 0)",
                collectionId, savedPlaceId, placeId);
        jdbc.update("UPDATE collections SET place_count = place_count + 1 WHERE id = ?", collectionId);
    }

    private long place(String name, String category) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, ?, 'PUBLIC')
                RETURNING id
                """, Long.class, name, category);
    }

    private long user() {
        String name = "w" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, name, name + "@example.com");
    }
}
