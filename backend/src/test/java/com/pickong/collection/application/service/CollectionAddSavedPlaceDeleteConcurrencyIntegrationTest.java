package com.pickong.collection.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.TestcontainersConfiguration;
import com.pickong.collection.application.dto.AddCollectionPlacesCommand;
import com.pickong.collection.application.port.in.CollectionCommandUseCase;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.common.error.BusinessException;
import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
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
 * 컬렉션 장소 담기와 저장 장소 삭제가 동시에 와도 FK 위반(500) · 교착 없이 끝나는지 확인합니다 (#348).
 * <p>두 요청이 실제로 커밋돼야 경쟁이 생겨서 테스트 전체를 트랜잭션으로 감싸지 않고, 만든 데이터는 끝나고 지웁니다.
 * 앞의 두 테스트는 한쪽 트랜잭션을 열어 둔 채 다른 쪽이 잠금에서 기다리는지 보고 순서를 고정합니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CollectionAddSavedPlaceDeleteConcurrencyIntegrationTest {

    private static final int ROUNDS = 30;

    @Autowired
    CollectionCommandUseCase collections;

    @Autowired
    SavedPlaceCommandUseCase savedPlaces;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    JdbcTemplate jdbc;

    private final List<Long> createdPlaces = new ArrayList<>();
    private ExecutorService pool;
    private long user;

    @BeforeEach
    void setUp() {
        pool = Executors.newFixedThreadPool(2);
        String username = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        user = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id", Long.class,
                username, username + "@example.com");
    }

    @AfterEach
    void cleanUp() {
        pool.shutdownNow();
        jdbc.update("DELETE FROM collection_places WHERE collection_id IN (SELECT id FROM collections WHERE owner_id = ?)", user);
        jdbc.update("DELETE FROM collections WHERE owner_id = ?", user);
        jdbc.update("DELETE FROM saved_places WHERE user_id = ?", user);
        createdPlaces.forEach(id -> jdbc.update("DELETE FROM places WHERE id = ?", id));
        jdbc.update("DELETE FROM users WHERE id = ?", user);
    }

    @Test
    @DisplayName("담기가 먼저: 삭제는 담기가 커밋될 때까지 기다렸다가 방금 담긴 구성 행까지 지운다")
    void addFirstThenDelete() throws Exception {
        long place = insertPlace();
        long saved = insertSavedPlace(place);
        Ref collection = insertCollection();
        CountDownLatch added = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        Future<?> add = pool.submit(() -> transactions.executeWithoutResult(status -> {
            collections.addPlaces(add(collection, place));
            added.countDown();
            await(release);
        }));
        assertThat(added.await(10, TimeUnit.SECONDS)).isTrue();
        Future<?> delete = pool.submit(() -> savedPlaces.delete(user, List.of(saved)));

        awaitLockWait();
        assertThat(delete.isDone()).as("삭제는 담기의 공유 잠금에서 기다림").isFalse();
        release.countDown();
        add.get(10, TimeUnit.SECONDS);
        delete.get(10, TimeUnit.SECONDS);

        assertThat(count("SELECT count(*) FROM saved_places WHERE id = ?", saved)).isZero();
        assertThat(count("SELECT count(*) FROM collection_places WHERE collection_id = ?", collection.id())).isZero();
        assertThat(count("SELECT place_count FROM collections WHERE id = ?", collection.id())).isZero();
    }

    @Test
    @DisplayName("삭제가 먼저: 담기는 삭제가 커밋될 때까지 기다렸다가 400 PLACE_NOT_SAVED, 아무것도 담지 않는다")
    void deleteFirstThenAdd() throws Exception {
        long place = insertPlace();
        long saved = insertSavedPlace(place);
        Ref collection = insertCollection();
        CountDownLatch deleted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        Future<?> delete = pool.submit(() -> transactions.executeWithoutResult(status -> {
            savedPlaces.delete(user, List.of(saved));
            deleted.countDown();
            await(release);
        }));
        assertThat(deleted.await(10, TimeUnit.SECONDS)).isTrue();
        Future<?> add = pool.submit(() -> collections.addPlaces(add(collection, place)));

        awaitLockWait();
        assertThat(add.isDone()).as("담기는 삭제의 배타 잠금에서 기다림").isFalse();
        release.countDown();
        delete.get(10, TimeUnit.SECONDS);

        assertThatThrownBy(() -> add.get(10, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .cause().isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(CollectionErrorCode.PLACE_NOT_SAVED);
        assertThat(count("SELECT count(*) FROM saved_places WHERE id = ?", saved)).isZero();
        assertThat(count("SELECT count(*) FROM collection_places WHERE collection_id = ?", collection.id())).isZero();
        assertThat(count("SELECT place_count FROM collections WHERE id = ?", collection.id())).isZero();
    }

    /**
     * 컬렉션에 이미 S1이 있는데 S1 · S2를 지우는 동안 같은 컬렉션에 S2를 담는 경우.
     * 담기가 컬렉션 → 저장 장소 순서로 잠그면 삭제(저장 장소 → 컬렉션 place_count)와 엇갈려 교착이 납니다.
     */
    @Test
    @DisplayName("이미 담긴 장소와 새로 담는 장소를 함께 지워도 교착 없이 끝나고, 구성 행 · 장소 수가 맞는다 (30번)")
    void noDeadlockWhenCollectionAlreadyHasDeletedPlace() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            long place1 = insertPlace();
            long place2 = insertPlace();
            long saved1 = insertSavedPlace(place1);
            long saved2 = insertSavedPlace(place2);
            Ref collection = insertCollection();
            jdbc.update("INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order) VALUES (?, ?, ?, 0)",
                    collection.id(), saved1, place1);
            jdbc.update("UPDATE collections SET place_count = 1 WHERE id = ?", collection.id());
            CyclicBarrier start = new CyclicBarrier(2);

            // 어느 쪽이 먼저든 업무 오류(PLACE_NOT_SAVED)는 정상 결과. 교착 · FK 위반은 예외로 올라와 실패함
            Future<?> add = pool.submit(() -> runQuietly(start, () -> collections.addPlaces(add(collection, place2))));
            Future<?> delete = pool.submit(() -> runQuietly(start, () -> savedPlaces.delete(user, List.of(saved1, saved2))));
            add.get(20, TimeUnit.SECONDS);
            delete.get(20, TimeUnit.SECONDS);

            assertThat(count("SELECT count(*) FROM saved_places WHERE id IN (?, ?)", saved1, saved2))
                    .as("%d번째: 저장 장소는 항상 지워짐", round).isZero();
            assertThat(count("SELECT count(*) FROM collection_places WHERE collection_id = ?", collection.id()))
                    .as("%d번째: 구성 행이 남지 않음", round).isZero();
            assertThat(count("SELECT place_count FROM collections WHERE id = ?", collection.id()))
                    .as("%d번째: 장소 수가 구성 행 수와 같음", round).isZero();
        }
    }

    private AddCollectionPlacesCommand add(Ref collection, long placeId) {
        String placePublicId = jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM places WHERE id = ?", String.class, placeId);
        return new AddCollectionPlacesCommand(user, collection.publicId(), List.of(placePublicId));
    }

    /** 다른 연결이 행 잠금을 기다리기 시작할 때까지 기다립니다. */
    private void awaitLockWait() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            // 이 테스트의 두 트랜잭션만 셈: 확인 쿼리 자신(pid)을 빼고, saved_places 잠금에서 기다리는 연결만
            if (count("""
                    SELECT count(*) FROM pg_stat_activity
                     WHERE datname = current_database()
                       AND pid <> pg_backend_pid()
                       AND wait_event_type = 'Lock'
                       AND query LIKE '%saved_places%'
                    """) > 0) {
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

    private static Object runQuietly(CyclicBarrier start, Runnable action) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        try {
            action.run();
        } catch (BusinessException expected) {
            // 삭제가 먼저면 담기는 PLACE_NOT_SAVED. 정상
        }
        return null;
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long insertPlace() {
        long id = jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', 'concurrency', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC')
                RETURNING id
                """, Long.class);
        createdPlaces.add(id);
        return id;
    }

    private long insertSavedPlace(long placeId) {
        return jdbc.queryForObject("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id",
                Long.class, user, placeId);
    }

    private Ref insertCollection() {
        return jdbc.queryForObject("INSERT INTO collections (owner_id, title) VALUES (?, 'concurrency') RETURNING id, CAST(public_id AS TEXT)",
                (rs, n) -> new Ref(rs.getLong(1), rs.getString(2)), user);
    }

    private record Ref(long id, String publicId) {
    }
}
