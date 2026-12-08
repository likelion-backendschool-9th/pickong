package com.pickong.savedplace.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.error.BusinessException;
import com.pickong.place.application.dto.UpdateCustomPlaceCommand;
import com.pickong.place.application.port.in.CustomPlaceUseCase;
import com.pickong.savedplace.application.port.in.MyPlaceUseCase;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 직접 등록한 장소의 수정(#507)과 삭제(#508)가 같은 장소에 동시에 와도 장소 행 잠금(FOR UPDATE)으로 차례로 처리되는지 확인합니다.
 * <p>두 요청이 실제로 커밋돼야 경쟁이 생겨서 테스트 전체를 트랜잭션으로 감싸지 않고, 만든 데이터는 끝나고 지웁니다.
 * 한쪽 트랜잭션을 열어 둔 채 다른 쪽이 잠금에서 기다리는지 보고 순서를 고정합니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MyPlaceUpdateDeleteConcurrencyIntegrationTest {

    @Autowired
    CustomPlaceUseCase customPlaces;

    @Autowired
    MyPlaceUseCase myPlaces;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    JdbcTemplate jdbc;

    private ExecutorService pool;
    private long user;
    private long place;
    private UUID publicId;

    @BeforeEach
    void setUp() {
        pool = Executors.newFixedThreadPool(2);
        String username = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        user = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id", Long.class,
                username, username + "@example.com");
        place = jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id)
                VALUES ('CUSTOM', '노을 벤치', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PRIVATE', ?)
                RETURNING id
                """, Long.class, user);
        publicId = jdbc.queryForObject("SELECT public_id FROM places WHERE id = ?", UUID.class, place);
        jdbc.update("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'CUSTOM')", user, place);
    }

    @AfterEach
    void cleanUp() {
        pool.shutdownNow();
        jdbc.update("DELETE FROM saved_places WHERE user_id = ?", user);
        jdbc.update("DELETE FROM places WHERE id = ?", place);
        jdbc.update("DELETE FROM users WHERE id = ?", user);
    }

    @Test
    @DisplayName("수정 두 개: 뒤 수정은 앞 수정이 커밋될 때까지 기다렸다가 바뀐 값 위에 자기 값만 바꾼다 (앞 수정이 사라지지 않음)")
    void secondUpdateWaitsAndKeepsFirst() throws Exception {
        CountDownLatch updated = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        Future<?> first = pool.submit(() -> transactions.executeWithoutResult(status -> {
            customPlaces.update(update("강변 벤치", null));
            updated.countDown();
            await(release);
        }));
        assertThat(updated.await(10, TimeUnit.SECONDS)).isTrue();
        Future<?> second = pool.submit(() -> customPlaces.update(update(null, "PARK")));

        awaitLockWait();
        assertThat(second.isDone()).as("뒤 수정은 장소 행 잠금에서 기다림").isFalse();
        release.countDown();
        first.get(10, TimeUnit.SECONDS);
        second.get(10, TimeUnit.SECONDS);

        assertThat(row()).containsEntry("name", "강변 벤치").containsEntry("category", "PARK").containsEntry("deleted", false);
    }

    @Test
    @DisplayName("삭제가 먼저: 수정은 삭제가 커밋될 때까지 기다렸다가 404 PLACE_NOT_FOUND, 이름은 바뀌지 않는다")
    void deleteFirstThenUpdate() throws Exception {
        CountDownLatch deleted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        Future<?> delete = pool.submit(() -> transactions.executeWithoutResult(status -> {
            myPlaces.delete(user, publicId);
            deleted.countDown();
            await(release);
        }));
        assertThat(deleted.await(10, TimeUnit.SECONDS)).isTrue();
        Future<?> update = pool.submit(() -> customPlaces.update(update("강변 벤치", null)));

        awaitLockWait();
        assertThat(update.isDone()).as("수정은 삭제의 잠금에서 기다림").isFalse();
        release.countDown();
        delete.get(10, TimeUnit.SECONDS);

        assertThatThrownBy(() -> update.get(10, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .cause().isInstanceOf(BusinessException.class)
                .extracting("errorCode.code").isEqualTo("PLACE_NOT_FOUND");
        assertThat(row()).containsEntry("name", "노을 벤치").containsEntry("deleted", true);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM saved_places WHERE place_id = ?", Long.class, place)).isZero();
    }

    @Test
    @DisplayName("수정이 먼저: 삭제는 수정이 커밋될 때까지 기다렸다가 지우고, 내 저장 장소도 지운다")
    void updateFirstThenDelete() throws Exception {
        CountDownLatch updated = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        Future<?> update = pool.submit(() -> transactions.executeWithoutResult(status -> {
            customPlaces.update(update("강변 벤치", null));
            updated.countDown();
            await(release);
        }));
        assertThat(updated.await(10, TimeUnit.SECONDS)).isTrue();
        Future<?> delete = pool.submit(() -> myPlaces.delete(user, publicId));

        awaitLockWait();
        assertThat(delete.isDone()).as("삭제는 수정의 잠금에서 기다림").isFalse();
        release.countDown();
        update.get(10, TimeUnit.SECONDS);
        delete.get(10, TimeUnit.SECONDS);

        assertThat(row()).containsEntry("name", "강변 벤치").containsEntry("deleted", true);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM saved_places WHERE place_id = ?", Long.class, place)).isZero();
    }

    private UpdateCustomPlaceCommand update(String name, String category) {
        return new UpdateCustomPlaceCommand(user, publicId, name, category, null);
    }

    private Map<String, Object> row() {
        return jdbc.queryForMap("SELECT name, category, deleted_at IS NOT NULL AS deleted FROM places WHERE id = ?", place);
    }

    /** 다른 연결이 장소 행 잠금을 기다리기 시작할 때까지 기다립니다. */
    private void awaitLockWait() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            // 이 테스트의 두 트랜잭션만 셈: 확인 쿼리 자신(pid)을 빼고, places 잠금 조회에서 기다리는 연결만
            Long waiting = jdbc.queryForObject("""
                    SELECT count(*) FROM pg_stat_activity
                     WHERE datname = current_database()
                       AND pid <> pg_backend_pid()
                       AND wait_event_type = 'Lock'
                       AND query LIKE '%FROM places%FOR UPDATE%'
                    """, Long.class);
            if (waiting != null && waiting > 0) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("10초 안에 잠금 대기가 생기지 않았습니다");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("트랜잭션을 너무 오래 열어 두었습니다");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
