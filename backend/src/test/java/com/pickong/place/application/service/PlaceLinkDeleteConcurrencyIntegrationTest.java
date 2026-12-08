package com.pickong.place.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.feed.application.dto.CreateFeedCommand;
import com.pickong.feed.application.dto.FeedItemInput;
import com.pickong.feed.application.port.in.FeedUseCase;
import com.pickong.feed.domain.model.FeedItemType;
import com.pickong.plan.application.dto.CreatePlanCommand;
import com.pickong.plan.application.dto.PlanItemInput;
import com.pickong.plan.application.port.in.PlanCommandUseCase;
import com.pickong.savedplace.application.port.in.MyPlaceUseCase;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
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
 * 직접 등록한 장소의 삭제(#508)와 게시물 · 일정 연결이 동시에 와도 지운 장소가 연결되지 않는지 확인합니다(#538).
 * <p>연결 확인(PlaceLinkService)이 장소 행을 공유 잠금(FOR SHARE)으로 읽어, 삭제의 FOR UPDATE와 차례로 처리됩니다.
 * 두 요청이 실제로 커밋돼야 경쟁이 생겨서 테스트 전체를 트랜잭션으로 감싸지 않고, 만든 데이터는 끝나고 지웁니다.
 * 한쪽 트랜잭션을 열어 둔 채 다른 쪽이 잠금에서 기다리는지 보고 순서를 고정합니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PlaceLinkDeleteConcurrencyIntegrationTest {

    @Autowired
    MyPlaceUseCase myPlaces;

    @Autowired
    FeedUseCase feeds;

    @Autowired
    PlanCommandUseCase plans;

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
        String username = "l" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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
        jdbc.update("DELETE FROM feeds WHERE user_id = ?", user);
        jdbc.update("DELETE FROM plans WHERE user_id = ?", user);
        jdbc.update("DELETE FROM saved_places WHERE user_id = ?", user);
        jdbc.update("DELETE FROM places WHERE id = ?", place);
        jdbc.update("DELETE FROM users WHERE id = ?", user);
    }

    @Test
    @DisplayName("삭제가 먼저: 게시물 작성은 삭제가 커밋될 때까지 기다렸다가 404 PLACE_NOT_FOUND, 지운 장소를 가리키는 행이 생기지 않는다")
    void deleteFirstThenFeed() throws Exception {
        Future<?> create = whileDeleteHoldsLock(() -> feeds.createFeed(feedWithPlace()));

        assertPlaceNotFound(create);
        assertThat(count("SELECT count(*) FROM feeds WHERE user_id = ?", user)).isZero();
        assertNoFeedLink();
    }

    @Test
    @DisplayName("삭제가 먼저: 일정 저장은 삭제가 커밋될 때까지 기다렸다가 404 PLACE_NOT_FOUND, 지운 장소를 가리키는 항목이 생기지 않는다")
    void deleteFirstThenPlan() throws Exception {
        Future<?> create = whileDeleteHoldsLock(() -> plans.create(planWithPlace()));

        assertPlaceNotFound(create);
        assertThat(count("SELECT count(*) FROM plans WHERE user_id = ?", user)).isZero();
        assertThat(count("SELECT count(*) FROM plan_items WHERE place_id = ?", place)).isZero();
    }

    @Test
    @DisplayName("게시물 작성이 먼저: 삭제는 작성이 커밋될 때까지 기다렸다가 장소를 지우고, 커밋된 연결도 정리한다")
    void feedFirstThenDelete() throws Exception {
        Future<?> delete = deleteWhileLinkHoldsLock(() -> feeds.createFeed(feedWithPlace()));

        delete.get(10, TimeUnit.SECONDS);
        assertThat(placeDeleted()).isTrue();
        assertThat(count("SELECT count(*) FROM feeds WHERE user_id = ?", user)).isOne();
        assertNoFeedLink();
    }

    @Test
    @DisplayName("일정 저장이 먼저: 삭제는 저장이 커밋될 때까지 기다렸다가 장소를 지우고, 일정에서 그 장소를 뺀다 (교착 없음)")
    void planFirstThenDelete() throws Exception {
        Future<?> delete = deleteWhileLinkHoldsLock(() -> plans.create(planWithPlace()));

        delete.get(10, TimeUnit.SECONDS);
        assertThat(placeDeleted()).isTrue();
        assertThat(count("SELECT count(*) FROM plans WHERE user_id = ?", user)).isOne();
        assertThat(count("SELECT count(*) FROM plan_items WHERE place_id = ?", place)).isZero();
    }

    /** 삭제 트랜잭션을 커밋하지 않고 열어 둔 채 연결을 보내고, 연결이 장소 잠금에서 기다리는지 본 뒤 삭제를 커밋합니다. */
    private Future<?> whileDeleteHoldsLock(Callable<?> link) throws Exception {
        CountDownLatch deleted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<?> delete = pool.submit(() -> transactions.executeWithoutResult(status -> {
            myPlaces.delete(user, publicId);
            deleted.countDown();
            await(release);
        }));
        assertThat(deleted.await(10, TimeUnit.SECONDS)).isTrue();
        Future<?> linking = pool.submit(link);

        awaitLockWait("%FROM places%FOR SHARE%");
        assertThat(linking.isDone()).as("연결은 삭제의 장소 잠금에서 기다림").isFalse();
        release.countDown();
        delete.get(10, TimeUnit.SECONDS);
        return linking;
    }

    /** 연결 트랜잭션을 커밋하지 않고 열어 둔 채 삭제를 보내고, 삭제가 장소 잠금에서 기다리는지 본 뒤 연결을 커밋합니다. */
    private Future<?> deleteWhileLinkHoldsLock(Callable<?> link) throws Exception {
        CountDownLatch linked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<?> linking = pool.submit(() -> transactions.executeWithoutResult(status -> {
            try {
                link.call();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            linked.countDown();
            await(release);
        }));
        assertThat(linked.await(10, TimeUnit.SECONDS)).isTrue();
        Future<?> delete = pool.submit(() -> myPlaces.delete(user, publicId));

        awaitLockWait("%FROM places%FOR UPDATE%");
        assertThat(delete.isDone()).as("삭제는 연결의 장소 잠금에서 기다림").isFalse();
        release.countDown();
        linking.get(10, TimeUnit.SECONDS);
        return delete;
    }

    private CreateFeedCommand feedWithPlace() {
        return new CreateFeedCommand(user, "본문", Visibility.PRIVATE, false,
                List.of(new FeedItemInput(FeedItemType.NOTE, null, publicId, "벤치에서 본 노을")));
    }

    private CreatePlanCommand planWithPlace() {
        return new CreatePlanCommand(user, "산책", "2026-12-20", null, null,
                List.of(new PlanItemInput(null, publicId.toString(), null)));
    }

    private static void assertPlaceNotFound(Future<?> future) {
        assertThatThrownBy(() -> future.get(10, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .cause().isInstanceOf(BusinessException.class)
                .extracting("errorCode.code").isEqualTo("PLACE_NOT_FOUND");
    }

    private void assertNoFeedLink() {
        assertThat(count("SELECT count(*) FROM feed_places WHERE place_id = ?", place)).isZero();
        assertThat(count("SELECT count(*) FROM feed_notes WHERE place_id = ?", place)).isZero();
    }

    private boolean placeDeleted() {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM places WHERE id = ?",
                Boolean.class, place));
    }

    private long count(String sql, long id) {
        return jdbc.queryForObject(sql, Long.class, id);
    }

    /** 다른 연결이 장소 행 잠금을 기다리기 시작할 때까지 기다립니다. */
    private void awaitLockWait(String queryPattern) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            // 이 테스트의 두 트랜잭션만 셈: 확인 쿼리 자신(pid)을 빼고, places 잠금 조회에서 기다리는 연결만
            Long waiting = jdbc.queryForObject("""
                    SELECT count(*) FROM pg_stat_activity
                     WHERE datname = current_database()
                       AND pid <> pg_backend_pid()
                       AND wait_event_type = 'Lock'
                       AND query LIKE ?
                    """, Long.class, queryPattern);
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
