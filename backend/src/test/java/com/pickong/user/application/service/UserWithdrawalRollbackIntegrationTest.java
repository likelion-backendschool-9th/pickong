package com.pickong.user.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import com.pickong.TestcontainersConfiguration;
import com.pickong.collection.application.port.in.CollectionCommandUseCase;
import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import com.pickong.user.application.port.in.UserWithdrawalUseCase;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 탈퇴 익명화의 원자성 (#357): 한 모듈의 탈퇴 정리(UserWithdrawnEvent 리스너)가 실패하면
 * 익명화와 다른 모듈의 정리까지 모두 되돌아가 회원이 탈퇴 중으로 남고, 다시 돌리면 끝까지 정리되는지 봅니다.
 * <p>
 * 리스너가 동기 @EventListener이고 정리 서비스가 익명화 트랜잭션에 참여하기 때문에 성립합니다.
 * 리스너를 @TransactionalEventListener · @Async로 바꾸거나 정리를 REQUIRES_NEW로 돌리면 이 테스트가 실패합니다.
 * <p>
 * anonymize가 자기 트랜잭션에서 커밋하므로 롤백 방식이 아닙니다. 끝나면 넣은 행만 지웁니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class UserWithdrawalRollbackIntegrationTest {

    @Autowired
    UserWithdrawalUseCase withdrawals;

    /** 진짜 동작을 그대로 쓰되, 실패 테스트에서만 정리한 뒤 예외를 던지게 바꿉니다 */
    @MockitoSpyBean
    SavedPlaceCommandUseCase savedPlaces;

    @MockitoSpyBean
    CollectionCommandUseCase collections;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long place;
    private long saved;
    private long collection;

    @BeforeEach
    void setUp() {
        me = user();
        // 탈퇴 신청 후 30일이 지나 익명화할 때가 된 회원
        jdbc.update("UPDATE users SET status = 'WITHDRAWN_PENDING', withdrawal_requested_at = now() - interval '31 days' WHERE id = ?", me);
        place = jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', '카페', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC')
                RETURNING id
                """, Long.class);
        saved = jdbc.queryForObject("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id",
                Long.class, me, place);
        collection = jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, place_count) VALUES (?, '컬렉션', 'PUBLIC', 1) RETURNING id
                """, Long.class, me);
        jdbc.update("INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order) VALUES (?, ?, ?, 0)",
                collection, saved, place);
    }

    @AfterEach
    void tearDown() {
        reset(savedPlaces, collections);
        jdbc.update("DELETE FROM collection_places WHERE collection_id = ?", collection);
        jdbc.update("DELETE FROM saved_places WHERE user_id = ?", me);
        jdbc.update("DELETE FROM collections WHERE owner_id = ?", me);
        jdbc.update("DELETE FROM users WHERE id = ?", me);
        jdbc.update("DELETE FROM places WHERE id = ?", place);
    }

    @Test
    @DisplayName("한 모듈의 정리가 실패하면 익명화와 앞서 한 다른 모듈의 정리까지 모두 되돌아가고, 다시 돌리면 끝까지 정리된다")
    void rollsBackEverythingWhenOneCleanupFails() {
        // 두 리스너 모두 실제로 정리하게 두고, 두 번째로 불린 쪽만 정리한 뒤 실패시킴 (리스너 순서와 관계없이 둘 다 되돌아가는지 봄)
        AtomicInteger calls = new AtomicInteger();
        Answer<Void> cleanThenFailSecond = invocation -> {
            invocation.callRealMethod();
            if (calls.incrementAndGet() == 2) {
                throw new IllegalStateException("탈퇴 정리 실패 (테스트)");
            }
            return null;
        };
        doAnswer(cleanThenFailSecond).when(savedPlaces).deleteAllOf(anyLong());
        doAnswer(cleanThenFailSecond).when(collections).deleteAllOf(anyLong());

        assertThatThrownBy(() -> withdrawals.anonymize(me)).isInstanceOf(RuntimeException.class);
        assertThat(calls).hasValue(2);

        // 회원은 탈퇴 중 그대로, 두 모듈의 정리도 모두 되돌아감
        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, me)).isEqualTo("WITHDRAWN_PENDING");
        assertThat(count("SELECT count(*) FROM saved_places WHERE user_id = ?", me)).isOne();
        assertThat(count("SELECT count(*) FROM collection_places WHERE collection_id = ?", collection)).isOne();
        assertThat(deletedAt(collection)).isNull();

        // 다음 실행(예약 작업의 재시도)에서는 끝까지 정리됨
        reset(savedPlaces, collections);
        assertThat(withdrawals.anonymize(me)).isTrue();

        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, me)).isEqualTo("WITHDRAWN");
        assertThat(count("SELECT count(*) FROM saved_places WHERE user_id = ?", me)).isZero();
        assertThat(count("SELECT count(*) FROM collection_places WHERE collection_id = ?", collection)).isZero();
        assertThat(deletedAt(collection)).isNotNull();
    }

    private int count(String sql, long id) {
        return jdbc.queryForObject(sql, Integer.class, id);
    }

    private OffsetDateTime deletedAt(long collectionId) {
        return jdbc.queryForObject("SELECT deleted_at FROM collections WHERE id = ?", OffsetDateTime.class, collectionId);
    }

    private long user() {
        String name = "w" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, name, name + "@example.com");
    }
}
